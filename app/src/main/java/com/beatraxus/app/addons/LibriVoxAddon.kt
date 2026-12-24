package com.beatraxus.app.addons

import android.content.Context
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class LibriVoxAddon(
    override val id: String,
    override val displayName: String,
    override val authType: String
) : MediaServerAddon, PagedAddon {
    override val description: String = "LibriVox"
    override val brandColor: Color = Color(0xFFC9A227)
    override val icon: ImageVector = Icons.Default.MenuBook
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

    private val api = "https://librivox.org/api/feed/audiobooks"

    private suspend fun books(params: String): JSONArray = try {
        JSONObject(AddonHttp.getTextCancellable("$api?format=json&extended=1&coverart=1&$params"))
            .optJSONArray("books") ?: JSONArray()
    } catch (e: AddonHttp.HttpStatusException) {
        if (e.code == 404) JSONArray() else throw e // LibriVox answers 404 for "no matches"
    }

    override suspend fun page(query: String?, page: Int): AddonPage {
        val filter = if (query.isNullOrBlank()) "" else "&title=%5E${Uri.encode(query)}"
        val list = books("limit=20&offset=${page * 20}$filter")
        val items = (0 until list.length()).map { i ->
            val b = list.getJSONObject(i)
            val author = b.optJSONArray("authors")?.optJSONObject(0)
                ?.let { "${it.optString("first_name")} ${it.optString("last_name")}".trim() }
            AddonMediaItem(
                id = b.getString("id"), title = b.optString("title"), subtitle = author,
                artworkUrl = b.optString("coverart_thumbnail").ifBlank { null },
                mediaType = "audio", durationMs = b.optLong("totaltimesecs") * 1000,
                directPlayUrl = "", artist = author, pageUrl = b.optString("url_librivox")
            )
        }
        return AddonPage(items, list.length() == 20)
    }

    override suspend fun tracks(item: AddonMediaItem): List<AddonMediaItem> {
        if (item.directPlayUrl.isNotBlank()) return emptyList()
        val sections = books("id=${item.id}").optJSONObject(0)?.optJSONArray("sections") ?: return emptyList()
        return (0 until sections.length()).map { i ->
            val s = sections.getJSONObject(i)
            item.copy(
                id = "${item.id}_$i", title = s.optString("title"), album = item.title,
                trackNumber = i + 1, durationMs = s.optLong("playtime") * 1000,
                directPlayUrl = httpsOnly(s.getString("listen_url"))
            )
        }
    }

    override suspend fun streamUrl(item: AddonMediaItem): String =
        item.directPlayUrl.ifBlank { tracks(item).firstOrNull()?.directPlayUrl }
            ?: throw IOException("This audiobook has no playable chapters")
}
