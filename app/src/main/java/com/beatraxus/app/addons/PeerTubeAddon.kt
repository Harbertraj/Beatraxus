package com.beatraxus.app.addons

import android.content.Context
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class PeerTubeAddon(
    override val id: String,
    override val displayName: String,
    override val authType: String
) : MediaServerAddon, PagedAddon {
    override val description: String = "PeerTube"
    override val brandColor: Color = Color(0xFFF1680D)
    override val icon: ImageVector = Icons.Default.SmartDisplay
    override val capability: AddonCapability = AddonCapability.CONTROL

    private val state = MutableStateFlow(AddonConnectionState.NOT_CONNECTED)
    override val connectionState: StateFlow<AddonConnectionState> = state.asStateFlow()

    // Public catalog: no account needed.
    override fun connect(context: Context) { state.value = AddonConnectionState.CONNECTED }
    override fun disconnect() { state.value = AddonConnectionState.NOT_CONNECTED }
    override fun play(context: Context, query: String?) {}
    override fun buttonLabel(): String = "OPEN"
    override suspend fun login(serverUrl: String, username: String, password: String): Result<AuthToken> {
        state.value = AddonConnectionState.CONNECTED
        return Result.success(AuthToken("", ""))
    }
    override suspend fun browse(path: String?): List<AddonMediaItem> = page(null, 0).items
    override suspend fun search(query: String): List<AddonMediaItem> = page(query, 0).items

    // Sepia Search is the PeerTube project's cross-instance index.
    override suspend fun page(query: String?, page: Int): AddonPage {
        val q = if (query.isNullOrBlank()) "sort=-publishedAt" else "search=${Uri.encode(query)}"
        val json = JSONObject(AddonHttp.getTextCancellable(
            "https://sepiasearch.org/api/v1/search/videos?$q&nsfw=false&start=${page * 20}&count=20"))
        val data = json.optJSONArray("data") ?: JSONArray()
        val items = (0 until data.length()).mapNotNull { i ->
            val v = data.getJSONObject(i)
            val host = v.optJSONObject("account")?.optString("host").orEmpty()
            if (host.isBlank() || v.optBoolean("nsfw")) return@mapNotNull null
            val channel = v.optJSONObject("channel")?.optString("displayName")
            AddonMediaItem(
                id = "$host/${v.getString("uuid")}", title = v.optString("name"), subtitle = channel,
                artworkUrl = v.optString("thumbnailUrl").ifBlank { null },
                mediaType = "video", durationMs = v.optLong("duration") * 1000,
                directPlayUrl = "", pageUrl = v.optString("url")
            )
        }
        return AddonPage(items, data.length() == 20)
    }

    override suspend fun streamUrl(item: AddonMediaItem): String {
        val (host, uuid) = item.id.split("/", limit = 2)
        val video = JSONObject(AddonHttp.getTextCancellable("https://$host/api/v1/videos/$uuid"))
        val hls = video.optJSONArray("streamingPlaylists")?.optJSONObject(0)?.optString("playlistUrl")
        if (!hls.isNullOrBlank()) return hls
        return video.optJSONArray("files")?.optJSONObject(0)?.optString("fileUrl")?.takeIf { it.isNotBlank() }
            ?: throw IOException("This video has no playable stream")
    }
}
