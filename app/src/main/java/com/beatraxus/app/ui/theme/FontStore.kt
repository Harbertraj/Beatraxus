package com.beatraxus.app.ui.theme

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.beatraxus.app.theme.ThemeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Downloads the fonts that are not inside the APK from the `fonts/` folder of the themes branch, once,
 * into `filesDir/fonts/`. Every file is checked against the size and SHA-256 listed here before use.
 * The state is Compose state, so text switches to the font as soon as it arrives.
 */
object FontStore {
    enum class Status { DOWNLOADING, FAILED }

    private class FontFile(val name: String, val weight: FontWeight, val size: Int, val sha256: String)

    private val families = mutableStateMapOf<String, FontFamily>()
    private val statuses = mutableStateMapOf<String, Status>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var folder: File? = null

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private val bases = listOf(
        "https://raw.githubusercontent.com/${ThemeRepository.REPO}/${ThemeRepository.BRANCH}/fonts/",
        "https://cdn.jsdelivr.net/gh/${ThemeRepository.REPO}@${ThemeRepository.BRANCH}/fonts/"
    )

    /** Call once at app start: registers the fonts downloaded earlier. */
    fun init(context: Context) {
        val dir = File(context.filesDir, "fonts")
        folder = dir
        for ((id, files) in REMOTE) {
            if (files.all { File(dir, it.name).length() == it.size.toLong() }) families[id] = build(dir, files)
        }
    }

    /** The downloaded family, or null while the font is not on the phone. */
    fun family(id: String): FontFamily? = families[id]

    fun status(id: String): Status? = statuses[id]

    val hasFailures: Boolean get() = statuses.values.any { it == Status.FAILED }

    /** True while at least one downloadable font is not on the phone. */
    val hasMissing: Boolean get() = REMOTE.keys.any { it !in families }

    private fun failedIds() = statuses.filterValues { it == Status.FAILED }.keys.toList()

    fun retryFailed() = failedIds().forEach(::request)

    fun dismissFailures() = failedIds().forEach { statuses.remove(it) }

    /** Downloads [id] if it is a downloadable font that is missing. Call from the main thread. */
    fun request(id: String) {
        val files = REMOTE[id] ?: return
        val dir = folder ?: return
        if (id in families || statuses[id] == Status.DOWNLOADING) return
        statuses[id] = Status.DOWNLOADING
        scope.launch {
            try {
                dir.mkdirs()
                for (file in files) download(dir, file)
                families[id] = build(dir, files)
                statuses.remove(id)
            } catch (e: Exception) {
                Log.w("FontStore", "Couldn't download font $id: ${e.message}")
                statuses[id] = Status.FAILED
            }
        }
    }

    private fun build(dir: File, files: List<FontFile>) =
        FontFamily(files.map { Font(File(dir, it.name), it.weight) })

    private fun download(dir: File, file: FontFile) {
        val target = File(dir, file.name)
        if (target.length() == file.size.toLong()) return
        var last: Exception? = null
        for (base in bases) {
            try {
                val bytes = http.newCall(Request.Builder().url(base + file.name).build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    val source = response.body?.source() ?: throw IOException("Empty response")
                    if (source.request(file.size + 1L)) throw IOException("Response too large")
                    source.buffer.readByteArray()
                }
                val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                if (hash != file.sha256) throw IOException("Checksum mismatch")
                val tmp = File(dir, file.name + ".tmp")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(target)) throw IOException("Couldn't save ${file.name}")
                return
            } catch (e: Exception) {
                last = e
            }
        }
        throw IOException("Download failed: ${file.name}", last)
    }

    private val REMOTE: Map<String, List<FontFile>> = mapOf(
    "open_sans" to listOf(
        FontFile("open_sans_regular.ttf", FontWeight.Normal, 130832, "33e93bec67d91c396876db50694213802a39e43a911bb5c22322f0dbdf4d5e43"),
        FontFile("open_sans_bold.ttf", FontWeight.Bold, 130860, "5f4c6f0c6beae94863a099a7a538059c480f91587f1abffc06552e9fa3a44f40")
    ),
    "lato" to listOf(
        FontFile("lato_regular.ttf", FontWeight.Normal, 75152, "e82542aed8293f49fc83c4aaea566b1f6b4fc7a9ab5da11e6fb9bc0973b5324b"),
        FontFile("lato_bold.ttf", FontWeight.Bold, 73332, "d7f0b7f2570f2f28b504da1181b4d71b1420b10be2c4fd690927f1c8ee3b19c3")
    ),
    "montserrat" to listOf(
        FontFile("montserrat_regular.ttf", FontWeight.Normal, 330948, "ef9cf99f0175bef530b88934bd904fcf56f773cec6fd4dfb8ccaf7ce2bbd395e"),
        FontFile("montserrat_bold.ttf", FontWeight.Bold, 335788, "7fa93d7daa5c2f881a6727229c211782de6b76008fbd6346b3d7664e8fc83f43")
    ),
    "poppins" to listOf(
        FontFile("poppins_regular.ttf", FontWeight.Normal, 158240, "707fdc5c8bab57a90061c6a8ed7b70d5ffb82fc810e994e79f90bace890c255a"),
        FontFile("poppins_bold.ttf", FontWeight.Bold, 153944, "7219547ee25334cbac0fe4b3acf0bf631e48ebb622c71af038edaaa652c60875")
    ),
    "nunito" to listOf(
        FontFile("nunito_regular.ttf", FontWeight.Normal, 132200, "b0885056b60511b29aa9f69198055fe3bad13e76ec8a9b9e37cd61da7b4ee1e5"),
        FontFile("nunito_bold.ttf", FontWeight.Bold, 132148, "ad443e47990c5fc4b263693b3018b7807868263b8c42ccb1115e030158931960")
    ),
    "raleway" to listOf(
        FontFile("raleway_regular.ttf", FontWeight.Normal, 163840, "bf386500b0655a15f11a20c06a459aec2002fa2d1f44e0bc2549a08bb69a8f76"),
        FontFile("raleway_bold.ttf", FontWeight.Bold, 163768, "dc26a12a68cb78a83d13dcea38848af687b6d0260fa2df7ace13381508516ae1")
    ),
    "rubik" to listOf(
        FontFile("rubik_regular.ttf", FontWeight.Normal, 207628, "6b94e23adedab4522e1b65d21158e83c75f377fc99f916c58f8ec40ecc7dd035"),
        FontFile("rubik_bold.ttf", FontWeight.Bold, 208316, "2fb105e3a66c3540e2308321e7c5bd786ce98a232930cd31c62e20d47747ad20")
    ),
    "ubuntu" to listOf(
        FontFile("ubuntu_regular.ttf", FontWeight.Normal, 299684, "540f19be11a368130641d00ec1c354b535c0803560f598d7d062486c9278387a"),
        FontFile("ubuntu_bold.ttf", FontWeight.Bold, 270164, "6dbcce3fdd846f3aebc7e1890b5ccca234806cbd84763785f7ced043a99e8268")
    ),
    "work_sans" to listOf(
        FontFile("work_sans_regular.ttf", FontWeight.Normal, 188916, "e67985a843df0d3cdee51a3d0f329eb1774a344ad9ff0c9ab923751f1577e2a4"),
        FontFile("work_sans_bold.ttf", FontWeight.Bold, 191304, "240d125fc9f8561363dc1ea3f513501253bd70942f41468f48f0b0cafb0c82e2")
    ),
    "fira_sans" to listOf(
        FontFile("fira_sans_regular.ttf", FontWeight.Normal, 440984, "3dabf3d48bf4599f95cffd92f99ea426a014d5311f52a5eb5ec3af265e97cd97"),
        FontFile("fira_sans_bold.ttf", FontWeight.Bold, 473876, "74b477a3e2b7c745e6dac8c01764c8fd82e53763b47ef1eccd24dce36d2ff71f")
    ),
    "quicksand" to listOf(
        FontFile("quicksand_regular.ttf", FontWeight.Normal, 78932, "7953184f6fcb2191e643b2f5e206b985914b420efa7f46e63a6093e6810c82b1"),
        FontFile("quicksand_bold.ttf", FontWeight.Bold, 78592, "65561a329de20024699162ef86bec0e79a0415c90b30a60ebc301fc00d67f87b")
    ),
    "pt_sans" to listOf(
        FontFile("pt_sans_regular.ttf", FontWeight.Normal, 278612, "23b91352992c21de231c39dd77441f7c5c3f3e684f4a06e31b65c63d33427560"),
        FontFile("pt_sans_bold.ttf", FontWeight.Bold, 288340, "6233f84e139f226690649b3105c077b0f87ec24a23ca4a18ada298c962a06f4f")
    ),
    "kanit" to listOf(
        FontFile("kanit_regular.ttf", FontWeight.Normal, 169744, "7b3ec7e81c6e18e82bbd1512b21b8489103e71ed9a956aa70bf0725e590be2df"),
        FontFile("kanit_bold.ttf", FontWeight.Bold, 172876, "2dc2caa0815dd6fde3560d115b1fdda20adcd8033c8bebed5f4b732f4e84302d")
    ),
    "noto_sans" to listOf(
        FontFile("noto_sans_regular.ttf", FontWeight.Normal, 629024, "fe8c022f48d8dd29f17b744d16f9346f4357e16f7d4f7be58b000ae7c291b614"),
        FontFile("noto_sans_bold.ttf", FontWeight.Bold, 630968, "13a813c49624ae3ba3c5c6e72c5ebffc4b9e1e6ea32f421c04069b037c6ad431")
    ),
    "titillium_web" to listOf(
        FontFile("titillium_web_regular.ttf", FontWeight.Normal, 57392, "486e78be7ca7596376418b5120443ee1a359e95488da17f7a88282d82f34d51c"),
        FontFile("titillium_web_bold.ttf", FontWeight.Bold, 53896, "fe3d6895510631f14e0bff85e487b32be20972364a457e7df4047b58f41559c2")
    ),
    "outfit" to listOf(
        FontFile("outfit_regular.ttf", FontWeight.Normal, 54912, "f24945365147c9e783e91d8649959b59be6b00c9ee4ecd2f6b33afbb2dd871fe"),
        FontFile("outfit_bold.ttf", FontWeight.Bold, 55392, "6654b93d21301ec61887d3cedd6c11d9df1b1dfb63f9cf45ac7995f6e2235ab1")
    ),
    "plus_jakarta_sans" to listOf(
        FontFile("plus_jakarta_sans_regular.ttf", FontWeight.Normal, 94756, "ca6ef907028d1d1808870967d7b7ddcf68c0f33552d15d7f0c6c7d6ae97e7571"),
        FontFile("plus_jakarta_sans_bold.ttf", FontWeight.Bold, 94772, "71af7a0aac7db1b7e30cd389d7aabdabb44b5b5553d470ddd5aa25c0537c8108")
    ),
    "syne" to listOf(
        FontFile("syne_regular.ttf", FontWeight.Normal, 68720, "c0ce0f962c48c3b86237e6f057324e245266bb3fe00644dc26cb7b1c67288af6"),
        FontFile("syne_bold.ttf", FontWeight.Bold, 69172, "d7563b96fd9fc25a2b9efc4a11a112922edc986c6763c09f8699f45b4030950d")
    ),
    "bebas_neue" to listOf(
        FontFile("bebas_neue_regular.ttf", FontWeight.Normal, 57676, "830ea186acffc2316ed1a4e42319246ba3b46b04e33a211079249bf901193f04")
    ),
    "oswald" to listOf(
        FontFile("oswald_regular.ttf", FontWeight.Normal, 87248, "147373bfe10a9b1e0eb649bcf6408566d0cb7334271845f24d4c224cca1c4412"),
        FontFile("oswald_bold.ttf", FontWeight.Bold, 87600, "21843a0ccca2e97030da1330961646510ed6e9b8bb39620974c1195b9803034a")
    ),
    "righteous" to listOf(
        FontFile("righteous_regular.ttf", FontWeight.Normal, 40908, "d8127a961758fcec3fa59de792a3d4b457b6d62c7007300daee3bdd9ca74b8ef")
    ),
    "bungee" to listOf(
        FontFile("bungee_regular.ttf", FontWeight.Normal, 118080, "b90c3ca443713b070cb1dec6a3bb1ef7572c2b565c431d9a85d74bbfa07e24cc")
    ),
    "audiowide" to listOf(
        FontFile("audiowide_regular.ttf", FontWeight.Normal, 47676, "434a720871336d359378beff5ebff3f9fd654d958693d272c7c6f2e271c7e41c")
    ),
    "orbitron" to listOf(
        FontFile("orbitron_regular.ttf", FontWeight.Normal, 24716, "739162ac8e6fcadb559226f2fee57f55baad126728cec901b321042c7224088e"),
        FontFile("orbitron_bold.ttf", FontWeight.Bold, 24668, "69403fffca24d8e5d3c588f89fdc832ed75b9e9d3176850b96ce23b27aeebbb2")
    ),
    "space_grotesk" to listOf(
        FontFile("space_grotesk_regular.ttf", FontWeight.Normal, 86588, "637578d47b0e70e02b3eb5056847dd9add17bd683234d28f5d11a6cf66ff2725"),
        FontFile("space_grotesk_bold.ttf", FontWeight.Bold, 86516, "8fb63865c6afd083723dc1775548306b7751f20397bebcb79646032c598c81b9")
    ),
    "abril_fatface" to listOf(
        FontFile("abril_fatface_regular.ttf", FontWeight.Normal, 58448, "583d89b4dee24140d8c2228b55a5b71668c172c06ee2a7c71e1d1892b2eb01d7")
    ),
    "cinzel" to listOf(
        FontFile("cinzel_regular.ttf", FontWeight.Normal, 76640, "6e67a440d19a22e7a14631e7fb8efb71cdf43fde8adf040b7935ac2b38519ab0"),
        FontFile("cinzel_bold.ttf", FontWeight.Bold, 77060, "f606ab3a8a0a75863022676ea496478bb0f4d520ae8c40b6050df3d6dbffad20")
    ),
    "playfair_display" to listOf(
        FontFile("playfair_display_regular.ttf", FontWeight.Normal, 193380, "861f838d481d28cbbd4793e45dc02f01d04c81e06ed98ab2779ca152ace9f27b"),
        FontFile("playfair_display_bold.ttf", FontWeight.Bold, 193720, "4f3b87b5aa297eed5e5a48dbd9941356ca0313d4725b02c29a298cb042b7b31b")
    ),
    "merriweather" to listOf(
        FontFile("merriweather_regular.ttf", FontWeight.Normal, 1064500, "f1541057f1765ffa5ee7eb873f01bec1dd2238c85a8b1602c462fd8eda92b6df"),
        FontFile("merriweather_bold.ttf", FontWeight.Bold, 1064804, "d9587d1266fb18da859f44a0ada7bdc5e7cb68af29ea87aa7caab2607cd74579")
    ),
    "lora" to listOf(
        FontFile("lora_regular.ttf", FontWeight.Normal, 133888, "7ed00e7c9cdf16ab7e2fd2361fe45d4f0b61263cd60aae398b27b7ee08108827"),
        FontFile("lora_bold.ttf", FontWeight.Bold, 133828, "7d74015e950c2fb66519c7295b8155621d22200ae2ca2a4c6b43ce3c490cac87")
    ),
    "pt_serif" to listOf(
        FontFile("pt_serif_regular.ttf", FontWeight.Normal, 215516, "13d9f82f41fcd7d2813dc0a44a9639dec0c1e9a922ab96c7de8dec467c3dec55"),
        FontFile("pt_serif_bold.ttf", FontWeight.Bold, 196092, "e868267095de0f61d908dfc18de98c5fc7b9185c8505a814f0fbb8eac627ecc5")
    ),
    "cormorant_garamond" to listOf(
        FontFile("cormorant_garamond_regular.ttf", FontWeight.Normal, 666632, "7b99138ffa3baab8616d8491dc6d75961c5ae568b206c5031fbc7bb127385428"),
        FontFile("cormorant_garamond_bold.ttf", FontWeight.Bold, 665952, "8a41a6f966a0d60daa5065609150ad666347c789432369bb3d7951020a022131")
    ),
    "lobster" to listOf(
        FontFile("lobster_regular.ttf", FontWeight.Normal, 396740, "cddd7779fb2e78382a654f91dd5a656218cf133a244e17a2f5d960c06f95d73c")
    ),
    "pacifico" to listOf(
        FontFile("pacifico_regular.ttf", FontWeight.Normal, 315408, "4dac9db3fa9ca072f7861fd916bf04bdceac6069d0f3a886f5e523d922e918f1")
    ),
    "caveat" to listOf(
        FontFile("caveat_regular.ttf", FontWeight.Normal, 256968, "271ee7c4a60b1be2ba13a66990e7475c76c982ac6e906c9db25139976282f6b8"),
        FontFile("caveat_bold.ttf", FontWeight.Bold, 257316, "b42cc772f3528d9150c29d6051e2ed3fd472ad4e584c73fe1500ee628d6b1ac0")
    ),
    "great_vibes" to listOf(
        FontFile("great_vibes_regular.ttf", FontWeight.Normal, 445300, "8671b4332bff26a2ca32c7388a2929320e0ade036e460bd76cd1a22abbd4d5b4")
    ),
    "satisfy" to listOf(
        FontFile("satisfy_regular.ttf", FontWeight.Normal, 46976, "4b32302598dbc046768ae507e913c1468e7247cbeee3140540b445605a22c942")
    ),
    "comfortaa" to listOf(
        FontFile("comfortaa_regular.ttf", FontWeight.Normal, 111300, "3e24b56fd39db40cf2acec608f0d7d42851273b61144082f7784a41c50026277"),
        FontFile("comfortaa_bold.ttf", FontWeight.Bold, 111488, "492a6c62d53e4b0c8dbb1f4e53112b73a736537fb6a3a62eec26e0a6dbf92dee")
    ),
    "permanent_marker" to listOf(
        FontFile("permanent_marker_regular.ttf", FontWeight.Normal, 73620, "4a613a4e0a67ad9c48ee6bbf664a59f73450069ad27c08d4ed21e1b9b1893590")
    ),
    "amatic_sc" to listOf(
        FontFile("amatic_sc_regular.ttf", FontWeight.Normal, 142696, "f3772587b6b7bab9d32ee774ff26687ee21be817720b62cc23d8e113a1b62ef5"),
        FontFile("amatic_sc_bold.ttf", FontWeight.Bold, 146796, "5d0655b2d1ef39d26138a2023e4b3bff466434002e2ef1629d522033314b4528")
    ),
    "shadows_into_light" to listOf(
        FontFile("shadows_into_light_regular.ttf", FontWeight.Normal, 48468, "2d697208b133a900ab1f5607e437d039b19a0f956fc3d998760cabb3c11ad3b0")
    ),
    "jetbrains_mono" to listOf(
        FontFile("jetbrains_mono_regular.ttf", FontWeight.Normal, 114904, "b6b1ff4ddefe36d7f2a6174e1d001cab374e594519ee9049af028d577b64c5f5"),
        FontFile("jetbrains_mono_bold.ttf", FontWeight.Bold, 114828, "a2349098b9e45419e7bf0e2958d6c4937a049dded37387b08be725be4c7615f3")
    ),
    "fira_code" to listOf(
        FontFile("fira_code_regular.ttf", FontWeight.Normal, 188500, "5dc1651a1143c53169d4394dfc55585860d13c158cc0bcc2e56c23a1da5dd777"),
        FontFile("fira_code_bold.ttf", FontWeight.Bold, 189148, "1f7ed6466a394b1bb35767581b26af537c14c259771725d708d7e174234eb861")
    ),
    "source_code_pro" to listOf(
        FontFile("source_code_pro_regular.ttf", FontWeight.Normal, 133596, "1bd0bb61d974f62f9cc208a162fd3a7a13f95ba0b56b88b870730bf3ae1ba358"),
        FontFile("source_code_pro_bold.ttf", FontWeight.Bold, 133464, "402e3a7661938b6606272ff8e126d761b25f2df5881833c59fa620adf1a82350")
    ),
    "inconsolata" to listOf(
        FontFile("inconsolata_regular.ttf", FontWeight.Normal, 101748, "e0267abf9d734e2b9f766f8cb7a496b552c57cdfeacfa0efdc5bfd21940ae145"),
        FontFile("inconsolata_bold.ttf", FontWeight.Bold, 102148, "bc133a205c09ca6be9ad2b8d32a4d94bc08deb01a4da62ac27a31843e08daffd")
    ),
    "space_mono" to listOf(
        FontFile("space_mono_regular.ttf", FontWeight.Normal, 98320, "508a2a382b46a55be24d9edb70ce7d59be695cd5808e641fda24c40864b0d5d2"),
        FontFile("space_mono_bold.ttf", FontWeight.Bold, 97256, "35da133403a96d2972f91744f4e8dd3f3d0155e6b9aedbaf14266efa58c12d2d")
    ),
    "press_start_2p" to listOf(
        FontFile("press_start_2p_regular.ttf", FontWeight.Normal, 116008, "8d0248e41694fdd875dbcde859ee1bae5982ecfdc6c7e5e451b48950d29ba95a")
    ),
    "silkscreen" to listOf(
        FontFile("silkscreen_regular.ttf", FontWeight.Normal, 31960, "49567408600809e25147e9225ac4f37f410e2df45a750696c45027531fb65f1b"),
        FontFile("silkscreen_bold.ttf", FontWeight.Bold, 30384, "c4aabd4fe9bfc1d215ffca231a721ea46993b6d5f7b2124eac4d2395eb208d08")
    )
    )
}
