package com.beatraxus.app.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.beatraxus.app.R

class AppFontItem(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    /** Set for fonts inside the APK; null for fonts that [FontStore] downloads. */
    private val builtIn: FontFamily? = null
) {
    val isBuiltIn: Boolean get() = builtIn != null
    val fontFamily: FontFamily get() = builtIn ?: FontStore.family(id) ?: FontFamily.Default
}

/**
 * The fonts behind the generic entries (and Inter) are inside the app (res/font) so they always work
 * offline. Every other font is downloaded once by [FontStore] when it is first needed, to keep the APK small.
 * Downloadable fonts through Google Play Services are not used: they silently fall back to the device font.
 *
 * Fonts are licensed under the SIL Open Font License, Apache 2.0 or the Ubuntu Font Licence; see
 * ATTRIBUTION.md.
 */
object FontRepository {

    /** Builds a family from bundled files. Single-weight fonts pass no bold file. */
    private fun bundled(regular: Int, bold: Int? = null): FontFamily {
        val fonts = buildList {
            add(Font(regular, FontWeight.Normal))
            if (bold != null) add(Font(bold, FontWeight.Bold))
        }
        return FontFamily(fonts)
    }

    // Shared families. The generic entries (Sans-Serif, Serif, Monospace, Cursive) are backed by
    // the fonts Android itself uses for those names, bundled here, because the real generic
    // families are replaced by the device font on phones with a custom system font.
    private val roboto = bundled(R.font.roboto_regular, R.font.roboto_bold)
    private val notoSerif = bundled(R.font.noto_serif_regular, R.font.noto_serif_bold)
    private val robotoMono = bundled(R.font.roboto_mono_regular, R.font.roboto_mono_bold)
    private val dancingScript = bundled(R.font.dancing_script_regular, R.font.dancing_script_bold)

    val availableFonts: List<AppFontItem> = listOf(
        // System / Default (FIRST OPTION - the only one that follows the device font)
        AppFontItem(
            id = "system",
            name = "System Font",
            category = "System",
            description = "Device default font",
            fontFamily = FontFamily.Default
        ),
        AppFontItem(
            id = "sans_serif",
            name = "Sans-Serif",
            category = "System",
            description = "Standard clean sans-serif (Roboto)",
            fontFamily = roboto
        ),
        AppFontItem(
            id = "serif",
            name = "Serif",
            category = "System",
            description = "Classic serif typography (Noto Serif)",
            fontFamily = notoSerif
        ),
        AppFontItem(
            id = "monospace",
            name = "Monospace",
            category = "System",
            description = "Fixed-width terminal style (Roboto Mono)",
            fontFamily = robotoMono
        ),
        AppFontItem(
            id = "cursive",
            name = "Cursive",
            category = "System",
            description = "Handwritten style font (Dancing Script)",
            fontFamily = dancingScript
        ),

        // Modern Sans-Serif
        AppFontItem("roboto", "Roboto", "Sans-Serif", "Modern & geometric", roboto),
        AppFontItem("open_sans", "Open Sans", "Sans-Serif", "Neutral & legible"),
        AppFontItem("lato", "Lato", "Sans-Serif", "Warm & balanced"),
        AppFontItem("montserrat", "Montserrat", "Sans-Serif", "Urban & bold"),
        AppFontItem("poppins", "Poppins", "Sans-Serif", "Geometric & stylish"),
        AppFontItem("inter", "Inter", "Sans-Serif", "Designed for screens", bundled(R.font.inter_regular, R.font.inter_bold)),
        AppFontItem("nunito", "Nunito", "Sans-Serif", "Rounded & friendly"),
        AppFontItem("raleway", "Raleway", "Sans-Serif", "Elegant sans-serif"),
        AppFontItem("rubik", "Rubik", "Sans-Serif", "Slightly rounded corners"),
        AppFontItem("ubuntu", "Ubuntu", "Sans-Serif", "Distinctive & clear"),
        AppFontItem("work_sans", "Work Sans", "Sans-Serif", "Optimized for print & screen"),
        AppFontItem("fira_sans", "Fira Sans", "Sans-Serif", "Mozilla open typeface"),
        AppFontItem("quicksand", "Quicksand", "Sans-Serif", "Display sans with rounded ends"),
        AppFontItem("pt_sans", "PT Sans", "Sans-Serif", "Universal legibility"),
        AppFontItem("kanit", "Kanit", "Sans-Serif", "Futuristic Thai-influenced"),
        AppFontItem("noto_sans", "Noto Sans", "Sans-Serif", "Global harmonious font"),
        AppFontItem("titillium_web", "Titillium Web", "Sans-Serif", "Technical & sharp"),
        AppFontItem("outfit", "Outfit", "Sans-Serif", "Modern geometric brand font"),
        AppFontItem("plus_jakarta_sans", "Plus Jakarta Sans", "Sans-Serif", "Contemporary clean"),
        AppFontItem("syne", "Syne", "Sans-Serif", "Artistic & unique"),

        // Display & Headline
        AppFontItem("bebas_neue", "Bebas Neue", "Display", "Tall & impactful all-caps"),
        AppFontItem("oswald", "Oswald", "Display", "Condensed classic gothic"),
        AppFontItem("righteous", "Righteous", "Display", "Retro-futuristic style"),
        AppFontItem("bungee", "Bungee", "Display", "Urban signage weight"),
        AppFontItem("audiowide", "Audiowide", "Display", "Techno & sci-fi aesthetic"),
        AppFontItem("orbitron", "Orbitron", "Display", "Futuristic geometric display"),
        AppFontItem("space_grotesk", "Space Grotesk", "Display", "Proportional monospaced aesthetic"),
        AppFontItem("abril_fatface", "Abril Fatface", "Display", "Heavy elegant titling"),
        AppFontItem("cinzel", "Cinzel", "Display", "Roman inscription inspired"),

        // Serif
        AppFontItem("playfair_display", "Playfair Display", "Serif", "High-contrast editorial serif"),
        AppFontItem("merriweather", "Merriweather", "Serif", "Designed for screen reading"),
        AppFontItem("lora", "Lora", "Serif", "Contemporary calligraphic serif"),
        AppFontItem("pt_serif", "PT Serif", "Serif", "High legibility serif"),
        AppFontItem("cormorant_garamond", "Cormorant Garamond", "Serif", "Refined classic Garamond"),

        // Handwritten & Creative
        AppFontItem("lobster", "Lobster", "Handwritten", "Bold script style"),
        AppFontItem("pacifico", "Pacifico", "Handwritten", "Brush script 1950s surf style"),
        AppFontItem("dancing_script", "Dancing Script", "Handwritten", "Lively casual script", dancingScript),
        AppFontItem("caveat", "Caveat", "Handwritten", "Natural handwriting"),
        AppFontItem("great_vibes", "Great Vibes", "Handwritten", "Formal calligraphic script"),
        AppFontItem("satisfy", "Satisfy", "Handwritten", "Timeless classic script"),
        AppFontItem("comfortaa", "Comfortaa", "Handwritten", "Rounded geometric style"),
        AppFontItem("permanent_marker", "Permanent Marker", "Handwritten", "Sharpie marker aesthetic"),
        AppFontItem("amatic_sc", "Amatic SC", "Handwritten", "Condensed hand-drawn caps"),
        AppFontItem("shadows_into_light", "Shadows Into Light", "Handwritten", "Neat personal handwriting"),

        // Monospace & Retro Code
        AppFontItem("jetbrains_mono", "JetBrains Mono", "Monospace", "Developer-focused font"),
        AppFontItem("fira_code", "Fira Code", "Monospace", "Monospaced with ligatures"),
        AppFontItem("source_code_pro", "Source Code Pro", "Monospace", "Adobe monospaced family"),
        AppFontItem("inconsolata", "Inconsolata", "Monospace", "Clean humanist monospace"),
        AppFontItem("space_mono", "Space Mono", "Monospace", "Eclectic headline monospace"),
        AppFontItem("press_start_2p", "Press Start 2P", "Retro", "8-bit retro arcade game style"),
        AppFontItem("silkscreen", "Silkscreen", "Retro", "Compact 8-bit screen font")
    )

    fun getFontFamily(fontId: String): FontFamily {
        return availableFonts.firstOrNull { it.id == fontId }?.fontFamily ?: FontFamily.Default
    }

    fun getFontItem(fontId: String): AppFontItem {
        return availableFonts.firstOrNull { it.id == fontId } ?: availableFonts.first()
    }
}
