import com.beatraxus.app.upscale.Anime4kShader
import java.io.File
fun main(args: Array<String>) {
    Anime4kShader.parse(File(args[0]).readText()).forEachIndexed { i, p ->
        File(args[1], "%02d_%s_%s_%d_%s.frag".format(i, p.save, p.sizeOf, p.scale, p.binds.joinToString("-"))).writeText(p.fragment)
    }
}
