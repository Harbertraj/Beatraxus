package com.beatraxus.app.features

import android.content.Context
import com.beatraxus.app.utils.RemoteNativeLib
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

/**
 * Peer-to-peer song transfer for Play Together (free: no Firebase Storage, no Blaze plan).
 *
 * Firebase Realtime Database only carries the small signaling messages (offer / answer / ICE).
 * The audio file itself goes straight from the controller phone to the phone that is missing
 * the song over a WebRTC data channel.
 *
 * Wire format on the data channel:
 *   1. text   {"size":<bytes>,"ext":"mp3"}            (+ "art":<bytes> when a cover follows)
 *   2. binary the cover in 16 KB chunks, exactly "art" bytes (only if the header has "art")
 *   3. binary the song in 16 KB chunks
 *   4. text   "EOF"
 * The cover is only sent to a phone that asked with "v":2, so older apps get the old format.
 */
class PtFileTransfer(
    context: Context,
    private val scope: CoroutineScope,
    /** Sends a signaling message (kind = offer | answer | ice) for session [sid]. */
    private val sendSignal: suspend (sid: String, kind: String, json: String) -> Unit
) {
    private val app = context.applicationContext

    interface Listener {
        fun onProgress(sid: String, percent: Int)
        fun onReceived(sid: String, file: File)
        fun onFailed(sid: String, reason: String)
        /** Receiver: more of the song arrived. It may be started now if [PtStreamPlan] says so (default: ignore). */
        fun onPartial(sid: String, entry: PtPartialFiles.Entry) {}
    }

    @Volatile var listener: Listener? = null

    private class Session(val sid: String, val pc: PeerConnection, val isSender: Boolean) {
        var channel: DataChannel? = null
        var job: Job? = null
        val appliedIce = HashSet<String>()
        var remoteSet = false
        val pendingIce = ArrayList<IceCandidate>()
        @Volatile var done = false
        var out: FileOutputStream? = null
        /** Receiver: one reusable read buffer instead of a new 16 KB array per message (GC churn that competes with playback). */
        var rx = ByteArray(CHUNK)
        var outFile: File? = null
        var partial: PtPartialFiles.Entry? = null
        var lastPartialAt = 0L
        var expected = 0L
        var got = 0L
        var ext = "mp3"
        /** Receiver: where the cover is saved, and how much of it has come in. */
        var artFile: File? = null
        var artExpected = 0L
        var artGot = 0L
        var artBuf: java.io.ByteArrayOutputStream? = null
    }

    private val sessions = ConcurrentHashMap<String, Session>()

    /** Requests waiting for the WebRTC library to finish downloading. */
    private val pendingSends: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val pendingReceives: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private val factory: PeerConnectionFactory by lazy {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(app)
                .setNativeLibraryLoader { RemoteNativeLib.WEBRTC.load(app) }
                .createInitializationOptions()
        )
        PeerConnectionFactory.builder().createPeerConnectionFactory()
    }

    private val rtcConfig by lazy {
        PeerConnection.RTCConfiguration(
            listOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        ).apply { sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN }
    }

    fun hasSession(sid: String) = sessions.containsKey(sid)
    fun activeSenders() = sessions.values.count { it.isSender && !it.done } + pendingSends.size

    // ---- sender (controller) -------------------------------------------------------------

    /** Controller side: open a connection to the phone behind [sid] and push the file. */
    fun startSending(
        sid: String, ext: String, size: Long, cover: File? = null,
        /** > 0 = a song loaded ahead of time: sent at most this many bytes per second, so playback elsewhere is not disturbed. */
        maxBytesPerSec: Long = 0L, open: () -> InputStream?
    ) {
        if (sessions.containsKey(sid)) return
        if (!RemoteNativeLib.WEBRTC.isReady(app)) {
            if (!pendingSends.add(sid)) return
            scope.launch {
                val ok = RemoteNativeLib.WEBRTC.ensure(app)
                if (!pendingSends.remove(sid)) return@launch // closed while downloading
                if (ok) startSending(sid, ext, size, cover, maxBytesPerSec, open)
                else listener?.onFailed(sid, "could not download the transfer component")
            }
            return
        }
        val s = newSession(sid, true) ?: return
        val dc = s.pc.createDataChannel("song", DataChannel.Init().apply { ordered = true })
        s.channel = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(p: Long) {}
            override fun onMessage(b: DataChannel.Buffer) {}
            override fun onStateChange() {
                if (dc.state() == DataChannel.State.OPEN && s.job == null) {
                    s.job = scope.launch(Dispatchers.IO) { pump(s, dc, ext, size, cover, maxBytesPerSec, open) }
                }
            }
        })
        s.pc.createOffer(object : SimpleSdp() {
            override fun onCreateSuccess(d: SessionDescription) {
                s.pc.setLocalDescription(SimpleSdp(), d)
                emit(sid, "offer", sdpJson(d))
            }
            override fun onCreateFailure(e: String?) = fail(s, "offer: $e")
        }, MediaConstraints())
        timeout(s, 180_000)
    }

    private suspend fun pump(
        s: Session, dc: DataChannel, ext: String, size: Long, cover: File?, maxBytesPerSec: Long, open: () -> InputStream?
    ) {
        try {
            val input = open() ?: throw IllegalStateException("cannot read file")
            val coverBytes = try { cover?.readBytes()?.takeIf { it.isNotEmpty() } } catch (_: Exception) { null }
            val header = JSONObject().put("size", size).put("ext", ext)
            if (coverBytes != null) header.put("art", coverBytes.size)
            dc.send(text(header.toString()))
            if (coverBytes != null) {
                var o = 0
                while (o < coverBytes.size) {
                    val n = minOf(CHUNK, coverBytes.size - o)
                    while (dc.bufferedAmount() > MAX_BUFFERED) delay(15)
                    if (s.done) return
                    dc.send(DataChannel.Buffer(ByteBuffer.wrap(coverBytes.copyOfRange(o, o + n)), true))
                    o += n
                }
            }
            input.use {
                val buf = ByteArray(CHUNK)
                var sent = 0L
                var lastPct = -1
                val t0 = System.nanoTime()
                while (true) {
                    val n = it.read(buf)
                    if (n <= 0) break
                    while (dc.bufferedAmount() > MAX_BUFFERED) delay(15)
                    if (s.done) return
                    // DataChannel.send copies the bytes itself, so the same array can be reused
                    dc.send(DataChannel.Buffer(ByteBuffer.wrap(buf, 0, n), true))
                    sent += n
                    if (maxBytesPerSec > 0) {
                        val ahead = sent * 1000L / maxBytesPerSec - (System.nanoTime() - t0) / 1_000_000L
                        if (ahead > 5) delay(ahead)
                    }
                    val pct = if (size > 0) (sent * 100 / size).toInt() else 0
                    if (pct != lastPct) { lastPct = pct; listener?.onProgress(s.sid, pct) }
                }
            }
            dc.send(text("EOF"))
            while (dc.bufferedAmount() > 0 && !s.done) delay(50)
            delay(500) // let the last bytes leave before tearing down
            close(s.sid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(s, e.message ?: "send failed")
        }
    }

    // ---- receiver (phone without the song) -----------------------------------------------

    /** Receiver side: the controller's offer arrived, answer it and save the incoming file. */
    fun acceptOffer(sid: String, offerJson: String, artFile: File?, targetFile: (ext: String) -> File) {
        if (sessions.containsKey(sid)) return
        if (!RemoteNativeLib.WEBRTC.isReady(app)) {
            // No session yet, so the manager offers this again on its next poll.
            if (!pendingReceives.add(sid)) return
            scope.launch {
                val ok = RemoteNativeLib.WEBRTC.ensure(app)
                if (pendingReceives.remove(sid) && !ok) listener?.onFailed(sid, "could not download the transfer component")
            }
            return
        }
        val s = newSession(sid, false) ?: return
        s.artFile = artFile
        timeout(s, 180_000)
        val o = JSONObject(offerJson)
        s.pc.setRemoteDescription(object : SimpleSdp() {
            override fun onSetSuccess() {
                markRemoteSet(s)
                s.pc.createAnswer(object : SimpleSdp() {
                    override fun onCreateSuccess(d: SessionDescription) {
                        s.pc.setLocalDescription(SimpleSdp(), d)
                        emit(sid, "answer", sdpJson(d))
                    }
                    override fun onCreateFailure(e: String?) = fail(s, "answer: $e")
                }, MediaConstraints())
            }
            override fun onSetFailure(e: String?) = fail(s, "offer rejected: $e")
        }, SessionDescription(SessionDescription.Type.OFFER, o.optString("sdp")))
        this.targetFile = targetFile
    }

    @Volatile private var targetFile: ((String) -> File)? = null

    private fun attachReceiver(s: Session, dc: DataChannel) {
        s.channel = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(p: Long) {}
            override fun onStateChange() {}
            override fun onMessage(b: DataChannel.Buffer) {
                try {
                    val n = b.data.remaining()
                    if (s.rx.size < n) s.rx = ByteArray(n)
                    val bytes = s.rx
                    b.data.get(bytes, 0, n)
                    if (!b.binary) {
                        val t = String(bytes, 0, n)
                        if (t == "EOF") {
                            s.out?.close()
                            val f = s.outFile
                            s.done = true
                            if (f != null && (s.expected <= 0 || f.length() == s.expected)) {
                                PtPartialFiles.complete(f)
                                listener?.onReceived(s.sid, f)
                            } else {
                                f?.let { PtPartialFiles.fail(it) }
                                f?.delete()
                                listener?.onFailed(s.sid, "incomplete file")
                            }
                            close(s.sid)
                        } else {
                            val h = JSONObject(t)
                            s.expected = h.optLong("size")
                            s.ext = ptSafeExt(h.optString("ext", "mp3"))
                            s.artExpected = h.optLong("art", 0L)
                            s.artGot = 0L
                            s.artBuf = if (s.artExpected > 0) java.io.ByteArrayOutputStream() else null
                            val f = (targetFile ?: return).invoke(s.ext)
                            f.parentFile?.mkdirs()
                            s.outFile = f
                            s.out = FileOutputStream(f)
                            // the song can start playing while it is still arriving (see PtStreamPlan)
                            s.got = 0L
                            s.partial = if (s.expected > 0) PtPartialFiles.begin(f, s.expected) else null
                        }
                    } else if (s.artGot < s.artExpected) {
                        // the cover comes first and in its own messages, before any song data
                        s.artBuf?.write(bytes, 0, n)
                        s.artGot += n
                        if (s.artGot >= s.artExpected) saveCover(s)
                    } else {
                        s.out?.write(bytes, 0, n)
                        s.got += n
                        s.partial?.let { p ->
                            p.advance(n)
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - s.lastPartialAt >= PARTIAL_EVERY_MS) {
                                s.lastPartialAt = now
                                listener?.onPartial(s.sid, p)
                            }
                        }
                        if (s.expected > 0) listener?.onProgress(s.sid, (s.got * 100 / s.expected).toInt())
                    }
                } catch (e: Exception) {
                    fail(s, e.message ?: "receive failed")
                }
            }
        })
    }

    private fun saveCover(s: Session) {
        val f = s.artFile ?: return
        val buf = s.artBuf ?: return
        try {
            f.parentFile?.mkdirs()
            f.writeBytes(buf.toByteArray())
        } catch (_: Exception) {
            f.delete()
        }
        s.artBuf = null
    }

    // ---- signaling input -----------------------------------------------------------------

    /** Controller: the receiver's answer arrived. */
    fun onAnswer(sid: String, answerJson: String) {
        val s = sessions[sid] ?: return
        if (s.remoteSet) return
        s.pc.setRemoteDescription(object : SimpleSdp() {
            override fun onSetSuccess() = markRemoteSet(s)
            override fun onSetFailure(e: String?) = fail(s, "answer rejected: $e")
        }, SessionDescription(SessionDescription.Type.ANSWER, JSONObject(answerJson).optString("sdp")))
    }

    /** Both sides: a remote ICE candidate arrived ([key] de-duplicates re-reads of the same one). */
    fun onRemoteIce(sid: String, key: String, json: String) {
        val s = sessions[sid] ?: return
        if (!s.appliedIce.add(key)) return
        val o = JSONObject(json)
        val c = IceCandidate(o.optString("mid"), o.optInt("idx"), o.optString("c"))
        synchronized(s) {
            if (s.remoteSet) s.pc.addIceCandidate(c) else s.pendingIce += c
        }
    }

    private fun markRemoteSet(s: Session) {
        synchronized(s) {
            s.remoteSet = true
            s.pendingIce.forEach { s.pc.addIceCandidate(it) }
            s.pendingIce.clear()
        }
    }

    // ---- plumbing ------------------------------------------------------------------------

    private fun newSession(sid: String, sender: Boolean): Session? {
        lateinit var holder: Session
        val pc = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(c: IceCandidate) {
                emit(sid, "ice", JSONObject().put("mid", c.sdpMid).put("idx", c.sdpMLineIndex).put("c", c.sdp).toString())
            }
            override fun onDataChannel(dc: DataChannel) { if (!sender) attachReceiver(holder, dc) }
            override fun onConnectionChange(st: PeerConnection.PeerConnectionState) {
                if (st == PeerConnection.PeerConnectionState.FAILED && !holder.done) fail(holder, "connection failed")
            }
            override fun onSignalingChange(p: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(p: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(p: Boolean) {}
            override fun onIceGatheringChange(p: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(p: Array<out IceCandidate>?) {}
            override fun onAddStream(p: org.webrtc.MediaStream?) {}
            override fun onRemoveStream(p: org.webrtc.MediaStream?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(r: org.webrtc.RtpReceiver?, m: Array<out org.webrtc.MediaStream>?) {}
        }) ?: return null
        holder = Session(sid, pc, sender)
        sessions[sid] = holder
        return holder
    }

    private fun emit(sid: String, kind: String, json: String) {
        scope.launch(Dispatchers.IO) {
            try { sendSignal(sid, kind, json) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
    }

    private fun timeout(s: Session, ms: Long) {
        scope.launch {
            delay(ms)
            if (!s.done && sessions[s.sid] === s) fail(s, "timed out")
        }
    }

    private fun fail(s: Session, why: String) {
        if (s.done) return
        s.done = true
        s.outFile?.let { PtPartialFiles.fail(it); it.delete() }
        listener?.onFailed(s.sid, why)
        close(s.sid)
    }

    fun close(sid: String) {
        pendingSends.remove(sid)
        pendingReceives.remove(sid)
        val s = sessions.remove(sid) ?: return
        s.done = true
        try { s.job?.cancel(); s.out?.close(); s.channel?.close(); s.pc.close() } catch (_: Exception) { }
    }

    fun closeAll() {
        pendingSends.clear()
        pendingReceives.clear()
        sessions.keys.toList().forEach { close(it) }
    }

    private fun text(t: String) = DataChannel.Buffer(ByteBuffer.wrap(t.toByteArray()), false)
    private fun sdpJson(d: SessionDescription) = JSONObject().put("sdp", d.description).toString()

    private open class SimpleSdp : SdpObserver {
        override fun onCreateSuccess(d: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(e: String?) {}
        override fun onSetFailure(e: String?) {}
    }

    private companion object {
        const val CHUNK = 16 * 1024
        const val MAX_BUFFERED = 1L * 1024 * 1024
        /** How often the manager is told that more of the song arrived (it re-checks if playback may start). */
        const val PARTIAL_EVERY_MS = 300L
    }
}

/**
 * File extension received from a remote peer, reduced to lowercase letters/digits (max 8) so it
 * can never contain path separators or ".." when it is used to build a cache file name.
 */
internal fun ptSafeExt(raw: String): String =
    raw.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.take(8).ifEmpty { "mp3" }
