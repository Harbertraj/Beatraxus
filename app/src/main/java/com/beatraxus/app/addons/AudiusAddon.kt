package com.beatraxus.app.addons

import android.content.Context
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class AudiusAddon(
    override val id: String,
    override val displayName: String,
    override val authType: String
) : MediaServerAddon, PagedAddon {
    override val description: String = "Audius"
    override val brandColor: Color = Color(0xFFCC0FE0)
    override val icon: ImageVector = Icons.Default.Headphones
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

    private val api = "https://api.audius.co/v1"

    override suspend fun page(query: String?, page: Int): AddonPage {
        val paging = "limit=30&offset=${page * 30}&app_name=Beatraxus"
        val url = if (query.isNullOrBlank()) "$api/tracks/trending?$paging"
            else "$api/tracks/search?query=${Uri.encode(query)}&$paging"
        val data = JSONObject(AddonHttp.getTextCancellable(url)).optJSONArray("data") ?: JSONArray()
        val items = (0 until data.length()).mapNotNull { i ->
            val t = data.getJSONObject(i)
            // Gated or unstreamable tracks would fail on play.
            if (t.optBoolean("is_stream_gated") || !t.optBoolean("is_streamable", true)) return@mapNotNull null
            val trackId = t.getString("id")
            val artist = t.optJSONObject("user")?.optString("name")
            AddonMediaItem(
                id = trackId, title = t.optString("title"), subtitle = artist,
                artworkUrl = t.optJSONObject("artwork")?.optString("480x480"),
                mediaType = "audio", durationMs = t.optLong("duration") * 1000,
                directPlayUrl = "$api/tracks/$trackId/stream?app_name=Beatraxus", artist = artist
            )
        }
        return AddonPage(items, data.length() == 30)
    }

    override suspend fun streamUrl(item: AddonMediaItem): String = item.directPlayUrl
}
