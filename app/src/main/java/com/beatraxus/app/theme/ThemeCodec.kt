package com.beatraxus.app.theme

import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.toArgb
import com.beatraxus.app.model.AlbumArtTransform
import com.beatraxus.app.model.HomeLayout
import com.beatraxus.app.model.IconScope
import com.beatraxus.app.model.IconStyle
import com.beatraxus.app.model.LyricDesign
import com.beatraxus.app.model.SliderStyle
import com.beatraxus.app.model.ToggleStyle
import com.beatraxus.app.model.MiniPlayerStyle
import com.beatraxus.app.model.NowPlayingLayout
import com.beatraxus.app.model.NowPlayingBackgroundMode
import com.beatraxus.app.model.QualityBadgeStyle
import com.beatraxus.app.model.SeekbarStyle
import com.beatraxus.app.ui.theme.DspPalette
import com.beatraxus.app.ui.theme.FontRepository
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * Reads, validates and writes theme files, the store index and share links/codes.
 *
 * Theme files come from the internet (the store repo, a friend's link), so everything is treated
 * as untrusted: sizes are capped, ids and paths are matched against strict patterns, numbers are
 * clamped, and unknown keys are ignored. A theme can only ever name things the app already
 * knows (a seekbar style, a font id, a palette id), never run anything.
 *
 * ### File format (schema 1)
 * ```json
 * {
 *   "schema": 1,
 *   "id": "neon-night",
 *   "name": "Neon Night",
 *   "author": "Harbertraj",
 *   "version": 1,
 *   "mode": "dark",
 *   "colors": { "accent": "#00E5C0", "accentSecondary": "#8B5CF6",
 *               "preview": ["#0B0B14", "#00E5C0", "#8B5CF6"] },
 *   "dsp": { "palette": "aurora_dusk" },
 *   "seekbar": "BEATRAXUS_MATRIX",
 *   "font": "outfit",
 *   "background": { "mode": "BLUR", "blurScale": 1.0, "blurDarkness": 0.4,
 *                   "solidIntensity": 0.6, "solidDarkness": 0.4 }
 * }
 * ```
 * A custom DSP palette is `"dsp": { "primary": "#RRGGBB", "secondary": "#RRGGBB" }`.
 *
 * ### Optional sections (all may be left out; a missing one leaves the user's own setting alone)
 * ```json
 *   "colors":   { ..., "background": "#0B0B14", "surface": "#161622", "text": "#F0F0FF" },
 *   "shape":    { "cornerScale": 1.0 },
 *   "player":   { "albumArt": "SOFT_FADE", "qualityBadge": "GLASSMORPHIC", "miniStyle": "PILL",
 *                 "miniHeight": 64, "miniCorner": 36, "miniArtCorner": 18,
 *                 "miniProgressRing": true, "miniShowTime": true, "miniTintFromArt": true },
 *   "surround": { "room": "dark", "visualizer": "wave", "visualizerEnabled": true, "speakerIcons": true,
 *                 "labels": true, "beams": true, "animated": true, "arcs": true, "screen": true },
 *   "icons":    { "color": "#FFFFFF", "scale": 1.0, "packTint": true,
 *                 "pack": { "play": "play.png", "pause": "pause.png" } },
 *   "layout":   { "nowPlaying": "VINYL", "home": "VINYL" }
 * ```
 * `layout.nowPlaying` is CLASSIC | VINYL | POSTER | AURA, `layout.home` is CLASSIC | VINYL | PRO.
 * Icon pack images live in the theme repo at `icons/<theme id>/<file>` (PNG or WebP, see [MAX_ICON_BYTES]).
 */
object ThemeCodec {
    const val SCHEMA = 1
    const val MAX_THEME_BYTES = 16 * 1024
    const val MAX_INDEX_BYTES = 256 * 1024

    const val SHARE_SCHEME = "beatraxus"
    const val SHARE_HOST = "theme"
    const val CODE_PREFIX = "BTX1."

    const val MAX_ICON_BYTES = 32 * 1024
    const val MAX_ICON_PIXELS = 512
    const val MAX_PACK_ICONS = 40

    private const val MAX_SHARE_CHARS = 32 * 1024
    private const val MAX_INDEX_ENTRIES = 500
    private const val NOT_A_THEME = "That doesn't look like a Beatraxus theme"

    private const val DARK_BG = 0xFF0B0B14.toInt()
    private const val LIGHT_BG = 0xFFF4F4F8.toInt()

    private val ID_REGEX = Regex("^[a-z0-9][a-z0-9_-]{0,47}$")
    private val FILE_REGEX = Regex("^themes/[a-z0-9][a-z0-9_-]{0,47}\\.json$")
    private val COLOR_REGEX = Regex("^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")
    private val ICON_FILE_REGEX = Regex("^[a-z0-9][a-z0-9_-]{0,39}\\.(png|webp)$")
    private val SURROUND_ROOMS = SurroundRoomTheme.ids
    private val SURROUND_VISUALIZERS = setOf("wave", "spectrum", "circle")

    fun isValidId(id: String): Boolean = ID_REGEX.matches(id)
    fun isValidFile(path: String): Boolean = FILE_REGEX.matches(path)
    fun isValidIconFile(name: String): Boolean = ICON_FILE_REGEX.matches(name)

    // ---------------------------------------------------------------- theme file

    fun parseTheme(text: String): Result<ThemeSpec> = runCatching {
        require(text.length <= MAX_THEME_BYTES) { "Theme is too large" }
        val o = JSONObject(text)
        require(o.optInt("schema", SCHEMA) == SCHEMA) { "This theme needs a newer version of Beatraxus" }

        val id = o.optString("id").trim()
        require(isValidId(id)) { "Theme id must be 1-48 characters: a-z, 0-9, - or _" }
        val name = cleanText(o.optString("name"), 40)
        require(name.isNotEmpty()) { "Theme needs a name" }
        val author = cleanText(o.optString("author"), 40).ifEmpty { "Unknown" }
        val version = o.optInt("version", 1).coerceIn(1, 9999)
        val isDark = when (o.optString("mode", "dark").trim().lowercase()) {
            "dark" -> true
            "light" -> false
            else -> throw IllegalArgumentException("mode must be \"dark\" or \"light\"")
        }

        val colors = o.optJSONObject("colors") ?: throw IllegalArgumentException("Theme needs a colors section")
        val accent = parseColor(colors.optString("accent"), "colors.accent")
        val accentSecondary =
            if (colors.has("accentSecondary")) parseColor(colors.optString("accentSecondary"), "colors.accentSecondary")
            else accent
        val preview = parsePreview(colors.optJSONArray("preview"))
            ?: listOf(if (isDark) DARK_BG else LIGHT_BG, accent, accentSecondary)

        // DSP palette: a preset id, or a custom pair. Unknown ids fall back to the default palette
        // so a theme made for a newer app version still applies on an older one.
        var paletteId = DspPalette.default.id
        var primary = DspPalette.default.primary.toArgb()
        var secondary = DspPalette.default.secondary.toArgb()
        o.optJSONObject("dsp")?.let { dsp ->
            val wanted = dsp.optString("palette").trim()
            val preset = DspPalette.presets.firstOrNull { it.id == wanted }
            if (preset != null) {
                paletteId = preset.id
                primary = preset.primary.toArgb()
                secondary = preset.secondary.toArgb()
            } else if (dsp.has("primary") && dsp.has("secondary")) {
                paletteId = DspPalette.CUSTOM_ID
                primary = parseColor(dsp.optString("primary"), "dsp.primary")
                secondary = parseColor(dsp.optString("secondary"), "dsp.secondary")
            }
        }

        val seekbar = o.optString("seekbar").trim()
            .takeIf { s -> SeekbarStyle.entries.any { it.name == s } }
            ?: SeekbarStyle.BEATRAXUS_MATRIX.name
        val font = o.optString("font").trim()
            .takeIf { f -> FontRepository.availableFonts.any { it.id == f } }
            ?: "system"

        val background = parseBackground(
            o.optJSONObject("background"),
            ThemeBackground(NowPlayingBackgroundMode.BLUR, 1f, 0.4f, 0.6f, 0.4f)
        )
        // Per-screen overrides; anything a screen leaves out comes from the shared background.
        val backgrounds = LinkedHashMap<ThemeSurface, ThemeBackground>()
        o.optJSONObject("backgrounds")?.let { all ->
            for (surface in ThemeSurface.entries) {
                all.optJSONObject(surfaceKey(surface))?.let { backgrounds[surface] = parseBackground(it, background) }
            }
        }

        ThemeSpec(
            id = id, name = name, author = author, version = version, isDark = isDark,
            accent = accent, accentSecondary = accentSecondary, preview = preview,
            dspPaletteId = paletteId, dspPrimary = primary, dspSecondary = secondary,
            seekbarStyle = seekbar, fontId = font, background = background,
            surfaces = ThemeSurfaces(
                background = optionalColor(colors, "background"),
                surface = optionalColor(colors, "surface"),
                text = optionalColor(colors, "text")
            ),
            shape = o.optJSONObject("shape")?.takeIf { it.has("cornerScale") }
                ?.let { ThemeShape(number(it, "cornerScale", 1f, 0.2f, 2f)) },
            player = parsePlayer(o.optJSONObject("player")),
            surround = parseSurround(o.optJSONObject("surround")),
            icons = parseIcons(o.optJSONObject("icons")),
            layout = parseLayout(o.optJSONObject("layout")),
            style = parseStyle(o.optJSONObject("style")),
            backgrounds = backgrounds,
            home = parseHome(o.optJSONObject("home"))
        )
    }

    /** "NOW_PLAYING" -> "nowPlaying", the name used under "backgrounds" in a theme file. */
    private fun surfaceKey(surface: ThemeSurface): String = surface.name.lowercase().split('_')
        .mapIndexed { i, part -> if (i == 0) part else part.replaceFirstChar { it.uppercase() } }
        .joinToString("")

    private fun parseBackground(bg: JSONObject?, fallback: ThemeBackground): ThemeBackground {
        val mode = bg?.optString("mode")?.trim()?.uppercase()
            ?.let { m -> NowPlayingBackgroundMode.entries.firstOrNull { it.name == m } }
            ?: fallback.mode
        return ThemeBackground(
            mode = mode,
            blurScale = number(bg, "blurScale", fallback.blurScale, 0.25f, 2f),
            blurDarkness = number(bg, "blurDarkness", fallback.blurDarkness, 0f, 1f),
            solidIntensity = number(bg, "solidIntensity", fallback.solidIntensity, 0f, 1f),
            solidDarkness = number(bg, "solidDarkness", fallback.solidDarkness, 0f, 1f)
        )
    }

    private fun backgroundJson(bg: ThemeBackground): JSONObject = JSONObject()
        .put("mode", bg.mode.name)
        .put("blurScale", bg.blurScale.toDouble())
        .put("blurDarkness", bg.blurDarkness.toDouble())
        .put("solidIntensity", bg.solidIntensity.toDouble())
        .put("solidDarkness", bg.solidDarkness.toDouble())

    private fun parseHome(h: JSONObject?): ThemeHome? {
        if (h == null) return null
        fun keys(name: String, allowed: Collection<String>): List<String>? = h.optJSONArray(name)?.let { a ->
            (0 until minOf(a.length(), 40)).map { a.optString(it).trim().uppercase() }
                .filter { it in allowed }.distinct()
        }
        val out = ThemeHome(
            // A partial order is completed with the rest, so no section ever disappears by being left out.
            order = keys("order", ThemeHome.SECTION_KEYS)?.takeIf { it.isNotEmpty() }
                ?.let { it + (ThemeHome.SECTION_KEYS - it.toSet()) },
            hidden = keys("hidden", ThemeHome.HIDEABLE_KEYS)?.toSet()
        )
        return out.takeIf { it != ThemeHome() }
    }

    private fun parseStyle(s: JSONObject?): ThemeStyle? {
        if (s == null) return null
        val out = ThemeStyle(
            toggle = enumName(s, "toggle", ToggleStyle.entries.map { it.name }),
            slider = enumName(s, "slider", SliderStyle.entries.map { it.name }),
            iconSet = enumName(s, "iconSet", IconStyle.entries.map { it.name }),
            lyrics = enumName(s, "lyrics", LyricDesign.entries.map { it.name }),
            fullCoverArt = optionalBool(s, "fullCoverArt"),
            animatedBackground = optionalBool(s, "animatedBackground"),
            miniAnimatedBackground = optionalBool(s, "miniAnimatedBackground"),
            screenIconSets = s.optJSONObject("screenIconSets")?.let { sets ->
                IconScope.entries.mapNotNull { scope ->
                    val key = scope.name.lowercase()
                    enumName(sets, key, IconStyle.entries.map { it.name })?.let { key to it }
                }.toMap()
            }.orEmpty(),
            hideTopBar = optionalBool(s, "hideTopBar"),
            expandLyrics = optionalBool(s, "expandLyrics"),
            lyricReactive = optionalBool(s, "lyricReactive"),
            lyricFollowBall = optionalBool(s, "lyricFollowBall"),
            lyricAlbumInk = optionalBool(s, "lyricAlbumInk")
        )
        return out.takeIf { it != ThemeStyle() }
    }

    private fun parseLayout(l: JSONObject?): ThemeLayout? {
        if (l == null) return null
        val out = ThemeLayout(
            nowPlaying = enumName(l, "nowPlaying", NowPlayingLayout.entries.map { it.name }),
            home = enumName(l, "home", HomeLayout.entries.map { it.name })
        )
        return out.takeIf { it != ThemeLayout() }
    }

    private fun parsePlayer(p: JSONObject?): ThemePlayer? {
        if (p == null) return null
        val out = ThemePlayer(
            albumArt = enumName(p, "albumArt", AlbumArtTransform.entries.map { it.name }),
            qualityBadge = enumName(p, "qualityBadge", QualityBadgeStyle.entries.map { it.name }),
            miniStyle = enumName(p, "miniStyle", MiniPlayerStyle.entries.map { it.name }),
            // Same ranges as the sliders in Settings > Appearance > Main Interface.
            miniHeight = optionalNumber(p, "miniHeight", 56f, 120f),
            miniCorner = optionalNumber(p, "miniCorner", 8f, 60f),
            miniArtCorner = optionalNumber(p, "miniArtCorner", 0f, 40f),
            miniProgressRing = optionalBool(p, "miniProgressRing"),
            miniShowTime = optionalBool(p, "miniShowTime"),
            miniTintFromArt = optionalBool(p, "miniTintFromArt")
        )
        return out.takeIf { it != ThemePlayer() }
    }

    private fun parseSurround(s: JSONObject?): ThemeSurround? {
        if (s == null) return null
        val out = ThemeSurround(
            room = s.optString("room").trim().takeIf { it in SURROUND_ROOMS },
            visualizer = s.optString("visualizer").trim().takeIf { it in SURROUND_VISUALIZERS },
            visualizerEnabled = optionalBool(s, "visualizerEnabled"),
            speakerIcons = optionalBool(s, "speakerIcons"),
            labels = optionalBool(s, "labels"),
            beams = optionalBool(s, "beams"),
            animated = optionalBool(s, "animated"),
            arcs = optionalBool(s, "arcs"),
            screen = optionalBool(s, "screen"),
            colorFront = optionalColor(s, "colorFront"),
            colorSurround = optionalColor(s, "colorSurround"),
            colorRear = optionalColor(s, "colorRear"),
            colorSub = optionalColor(s, "colorSub"),
            colorGlow = optionalColor(s, "colorGlow")
        )
        return out.takeIf { it != ThemeSurround() }
    }

    private fun parseIcons(i: JSONObject?): ThemeIcons? {
        if (i == null) return null
        val pack = LinkedHashMap<String, String>()
        i.optJSONObject("pack")?.let { obj ->
            val names = obj.keys()
            while (names.hasNext() && pack.size < MAX_PACK_ICONS) {
                val key = names.next()
                val file = obj.optString(key).trim()
                // Only known keys and plain file names (no folders, no "..") are accepted.
                if (key in ThemeIconKeys.keys && ICON_FILE_REGEX.matches(file)) pack[key] = file
            }
        }
        val out = ThemeIcons(
            color = optionalColor(i, "color"),
            scale = number(i, "scale", 1f, 0.7f, 1.4f),
            pack = pack,
            packTint = optionalBool(i, "packTint") ?: true
        )
        return out.takeIf { it != ThemeIcons() }
    }

    fun toJson(spec: ThemeSpec): String {
        val colors = JSONObject()
            .put("accent", hex(spec.accent))
            .put("accentSecondary", hex(spec.accentSecondary))
            .put("preview", JSONArray(spec.preview.map { hex(it) }))
        spec.surfaces.background?.let { colors.put("background", hex(it)) }
        spec.surfaces.surface?.let { colors.put("surface", hex(it)) }
        spec.surfaces.text?.let { colors.put("text", hex(it)) }
        val dsp = JSONObject()
        if (spec.dspPaletteId == DspPalette.CUSTOM_ID) {
            dsp.put("primary", hex(spec.dspPrimary)).put("secondary", hex(spec.dspSecondary))
        } else {
            dsp.put("palette", spec.dspPaletteId)
        }
        val bg = spec.background
        val root = JSONObject()
            .put("schema", SCHEMA)
            .put("id", spec.id)
            .put("name", spec.name)
            .put("author", spec.author)
            .put("version", spec.version)
            .put("mode", if (spec.isDark) "dark" else "light")
            .put("colors", colors)
            .put("dsp", dsp)
            .put("seekbar", spec.seekbarStyle)
            .put("font", spec.fontId)
            .put("background", backgroundJson(bg))
        if (spec.backgrounds.isNotEmpty()) {
            val all = JSONObject()
            spec.backgrounds.forEach { (surface, value) -> all.put(surfaceKey(surface), backgroundJson(value)) }
            root.put("backgrounds", all)
        }
        spec.home?.let { h ->
            val o = JSONObject()
            h.order?.let { o.put("order", JSONArray(it)) }
            h.hidden?.let { o.put("hidden", JSONArray(it.toList())) }
            root.put("home", o)
        }
        spec.shape?.let { root.put("shape", JSONObject().put("cornerScale", it.cornerScale.toDouble())) }
        spec.player?.let { p ->
            val o = JSONObject()
            p.albumArt?.let { o.put("albumArt", it) }
            p.qualityBadge?.let { o.put("qualityBadge", it) }
            p.miniStyle?.let { o.put("miniStyle", it) }
            p.miniHeight?.let { o.put("miniHeight", it.toDouble()) }
            p.miniCorner?.let { o.put("miniCorner", it.toDouble()) }
            p.miniArtCorner?.let { o.put("miniArtCorner", it.toDouble()) }
            p.miniProgressRing?.let { o.put("miniProgressRing", it) }
            p.miniShowTime?.let { o.put("miniShowTime", it) }
            p.miniTintFromArt?.let { o.put("miniTintFromArt", it) }
            root.put("player", o)
        }
        spec.surround?.let { s ->
            val o = JSONObject()
            s.room?.let { o.put("room", it) }
            s.visualizer?.let { o.put("visualizer", it) }
            s.visualizerEnabled?.let { o.put("visualizerEnabled", it) }
            s.speakerIcons?.let { o.put("speakerIcons", it) }
            s.labels?.let { o.put("labels", it) }
            s.beams?.let { o.put("beams", it) }
            s.animated?.let { o.put("animated", it) }
            s.arcs?.let { o.put("arcs", it) }
            s.screen?.let { o.put("screen", it) }
            s.colorFront?.let { o.put("colorFront", hex(it)) }
            s.colorSurround?.let { o.put("colorSurround", hex(it)) }
            s.colorRear?.let { o.put("colorRear", hex(it)) }
            s.colorSub?.let { o.put("colorSub", hex(it)) }
            s.colorGlow?.let { o.put("colorGlow", hex(it)) }
            root.put("surround", o)
        }
        spec.icons?.let { i ->
            val o = JSONObject()
            i.color?.let { o.put("color", hex(it)) }
            o.put("scale", i.scale.toDouble())
            o.put("packTint", i.packTint)
            if (i.pack.isNotEmpty()) o.put("pack", JSONObject(i.pack as Map<*, *>))
            root.put("icons", o)
        }
        spec.style?.let { s ->
            val o = JSONObject()
            s.toggle?.let { o.put("toggle", it) }
            s.slider?.let { o.put("slider", it) }
            s.iconSet?.let { o.put("iconSet", it) }
            s.lyrics?.let { o.put("lyrics", it) }
            s.fullCoverArt?.let { o.put("fullCoverArt", it) }
            s.animatedBackground?.let { o.put("animatedBackground", it) }
            s.miniAnimatedBackground?.let { o.put("miniAnimatedBackground", it) }
            if (s.screenIconSets.isNotEmpty()) o.put("screenIconSets", JSONObject(s.screenIconSets as Map<*, *>))
            s.hideTopBar?.let { o.put("hideTopBar", it) }
            s.expandLyrics?.let { o.put("expandLyrics", it) }
            s.lyricReactive?.let { o.put("lyricReactive", it) }
            s.lyricFollowBall?.let { o.put("lyricFollowBall", it) }
            s.lyricAlbumInk?.let { o.put("lyricAlbumInk", it) }
            root.put("style", o)
        }
        spec.layout?.let { l ->
            val o = JSONObject()
            l.nowPlaying?.let { o.put("nowPlaying", it) }
            l.home?.let { o.put("home", it) }
            root.put("layout", o)
        }
        return root.toString()
    }

    // ---------------------------------------------------------------- store index

    /** Entries that fail validation are skipped; one bad row never hides the rest of the store. */
    fun parseIndex(text: String): Result<List<ThemeIndexEntry>> = runCatching {
        require(text.length <= MAX_INDEX_BYTES) { "Theme list is too large" }
        val o = JSONObject(text)
        require(o.optInt("schema", SCHEMA) == SCHEMA) { "This theme store needs a newer version of Beatraxus" }
        val arr = o.optJSONArray("themes") ?: throw IllegalArgumentException("The theme list is empty")
        val seen = HashSet<String>()
        val out = ArrayList<ThemeIndexEntry>()
        for (i in 0 until minOf(arr.length(), MAX_INDEX_ENTRIES)) {
            val e = arr.optJSONObject(i) ?: continue
            val entry = runCatching { parseIndexEntry(e) }.getOrNull() ?: continue
            if (seen.add(entry.id)) out.add(entry)
        }
        out
    }

    private fun parseIndexEntry(e: JSONObject): ThemeIndexEntry {
        val id = e.optString("id").trim()
        require(isValidId(id))
        val file = e.optString("file").trim()
        require(isValidFile(file))
        val name = cleanText(e.optString("name"), 40)
        require(name.isNotEmpty())
        return ThemeIndexEntry(
            id = id,
            name = name,
            author = cleanText(e.optString("author"), 40).ifEmpty { "Unknown" },
            version = e.optInt("version", 1).coerceIn(1, 9999),
            file = file,
            isDark = e.optString("mode", "dark").trim().lowercase() != "light",
            preview = parsePreview(e.optJSONArray("preview")) ?: emptyList()
        )
    }

    // ---------------------------------------------------------------- sharing

    /** Deflated, URL-safe base64 of the theme JSON. Roughly 300-450 characters for a normal theme. */
    fun encodeShare(spec: ThemeSpec): String {
        val raw = toJson(spec).toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        DeflaterOutputStream(out, Deflater(Deflater.BEST_COMPRESSION, true)).use { it.write(raw) }
        return Base64.encodeToString(out.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun shareLink(spec: ThemeSpec): String = "$SHARE_SCHEME://$SHARE_HOST?data=${encodeShare(spec)}"

    fun shareCode(spec: ThemeSpec): String = CODE_PREFIX + encodeShare(spec)

    /** Accepts a beatraxus://theme?data=... link, a BTX1.<code> code, or the bare payload. */
    fun decodeShare(input: String): Result<ThemeSpec> = runCatching {
        val text = input.trim()
        require(text.isNotEmpty()) { "Nothing to import" }
        require(text.length <= MAX_SHARE_CHARS) { "That is too long to be a theme" }

        val payload = when {
            text.startsWith("$SHARE_SCHEME://", ignoreCase = true) -> {
                val uri = Uri.parse(text)
                require(uri.host.equals(SHARE_HOST, ignoreCase = true)) { "That isn't a theme link" }
                uri.getQueryParameter("data") ?: throw IllegalArgumentException("The theme link has no data")
            }
            text.startsWith(CODE_PREFIX) -> text.removePrefix(CODE_PREFIX)
            else -> text
        }.filterNot { it.isWhitespace() }

        val compressed = try {
            Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException(NOT_A_THEME)
        }
        val json = try {
            String(inflateLimited(compressed), Charsets.UTF_8)
        } catch (e: DataFormatException) {
            throw IllegalArgumentException(NOT_A_THEME)
        }
        parseTheme(json).getOrThrow()
    }

    /** Inflate with a hard output cap so a tiny payload cannot expand into a huge one. */
    private fun inflateLimited(data: ByteArray): ByteArray {
        val inflater = Inflater(true)
        try {
            inflater.setInput(data)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                out.write(buf, 0, n)
                require(out.size() <= MAX_THEME_BYTES) { "Theme is too large" }
            }
            return out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun parseColor(raw: String?, field: String): Int {
        val s = raw?.trim().orEmpty()
        require(COLOR_REGEX.matches(s)) { "$field must be a colour like #RRGGBB" }
        val v = s.substring(1).toLong(16)
        return if (s.length == 7) (0xFF000000L or v).toInt() else v.toInt()
    }

    private fun parsePreview(arr: JSONArray?): List<Int>? {
        if (arr == null) return null
        val out = ArrayList<Int>()
        for (i in 0 until minOf(arr.length(), 5)) {
            out.add(runCatching { parseColor(arr.optString(i), "preview") }.getOrNull() ?: return null)
        }
        return out.takeIf { it.size >= 2 }
    }

    private fun number(o: JSONObject?, key: String, default: Float, min: Float, max: Float): Float {
        val v = o?.optDouble(key, default.toDouble())?.toFloat() ?: default
        return if (v.isFinite()) v.coerceIn(min, max) else default
    }

    /** A colour that may be left out, or is ignored when malformed (an extra must never reject a whole theme). */
    private fun optionalColor(o: JSONObject?, key: String): Int? =
        if (o != null && o.has(key)) runCatching { parseColor(o.optString(key), key) }.getOrNull() else null

    private fun optionalNumber(o: JSONObject, key: String, min: Float, max: Float): Float? {
        if (!o.has(key)) return null
        val v = o.optDouble(key, Double.NaN).toFloat()
        return if (v.isFinite()) v.coerceIn(min, max) else null
    }

    private fun optionalBool(o: JSONObject, key: String): Boolean? =
        if (o.has(key) && o.opt(key) is Boolean) o.optBoolean(key) else null

    private fun enumName(o: JSONObject, key: String, allowed: List<String>): String? =
        o.optString(key).trim().uppercase().takeIf { it in allowed }

    private fun cleanText(raw: String, max: Int): String =
        raw.filterNot { it.isISOControl() }.trim().take(max)

    fun hex(argb: Int): String =
        if ((argb ushr 24) == 0xFF) "#%06X".format(argb and 0xFFFFFF) else "#%08X".format(argb)
}
