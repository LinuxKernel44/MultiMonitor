package app.multimonitor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntSize
import app.multimonitor.ui.Scene
import app.multimonitor.ui.drawScene
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test

class SceneRenderTest {
    @Test fun render() {
        val out = System.getenv("SCENE_OUT") ?: return
        File(out).mkdirs()
        for (dark in listOf(true, false)) for (sc in Scene.entries) {
            val scene = androidx.compose.ui.ImageComposeScene(360, 740, Density(1f)) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().drawBehind { drawScene(sc, dark) })
            }
            val data = scene.render().encodeToData(EncodedImageFormat.PNG)!!
            scene.close()
            File(out, "${sc.id}-${if (dark) "dark" else "light"}.png").writeBytes(data.bytes)
        }
    }
}
