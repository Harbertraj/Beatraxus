package com.beatraxus.app.repository

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * Remembers which IEM / headphone the user says is plugged into each output (deviceId -> model name).
 *
 * Android reports a USB DAC but never what is connected to its jack, so this is how "FiiO KA3" becomes
 * "FiiO KA3 -> Moondrop Aria". The device id is the one [DspPreferences.getCurrentDeviceId] returns, so the
 * pairing comes back by itself whenever the same DAC is plugged in again.
 *
 * Backed by SharedPreferences so the current label can be built synchronously from the audio-device callback.
 */
class DeviceTransducerStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val lock = Any()
    private val _pairings = MutableStateFlow(load())

    /** deviceId -> paired transducer name. */
    val pairings: StateFlow<Map<String, String>> = _pairings.asStateFlow()

    fun get(deviceId: String): String? = _pairings.value[deviceId]

    /** Pairs [name] with [deviceId]; a blank or null [name] removes the pairing. */
    fun set(deviceId: String, name: String?) {
        val clean = name?.trim()?.takeIf { it.isNotEmpty() }
        synchronized(lock) {
            val next = _pairings.value.toMutableMap()
            if (clean == null) next.remove(deviceId) else next[deviceId] = clean
            if (next == _pairings.value) return
            _pairings.value = next
            try {
                prefs.edit().putString(KEY, JSONObject(next).toString()).apply()
            } catch (t: Throwable) {
                Log.w(TAG, "Could not save the paired device: ${t.message}")
            }
        }
    }

    private fun load(): Map<String, String> = try {
        val raw = prefs.getString(KEY, null)
        if (raw.isNullOrBlank()) emptyMap() else {
            val json = JSONObject(raw)
            buildMap { json.keys().forEach { k -> json.optString(k).takeIf { it.isNotBlank() }?.let { put(k, it) } } }
        }
    } catch (t: Throwable) {
        Log.w(TAG, "Paired devices unreadable, starting empty: ${t.message}")
        emptyMap()
    }

    companion object {
        private const val TAG = "DeviceTransducerStore"
        private const val FILE = "device_transducers"
        private const val KEY = "pairings"

        @Volatile private var instance: DeviceTransducerStore? = null

        fun getInstance(context: Context): DeviceTransducerStore =
            instance ?: synchronized(this) {
                instance ?: DeviceTransducerStore(context).also { instance = it }
            }
    }
}
