package io.legado.app.ui2.page

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R14 关 3D 接线契约（纯 JVM 源码文本断言）。
 *
 * 收口点：[io.legado.app.ui2.page.render.PageCurlCanvas] 是 `ui2/page/render` 包内唯一
 * 落 3D 变换（rotationX / rotationY / cameraDistance）的组件。`AppConfig.no3D` 为 true
 * 时走平面分支：角度归零、不配透视相机、不叠纸背阴影；`content()` 照常渲染，翻页仍可用。
 */
class PageCurl3DWiringContractTest {

    @Test
    fun `canvas reads no3D and takes the flat branch`() {
        val canvas = source("ui2/page/render/PageCurlCanvas.kt")
        assertTrue(canvas.contains("val threeDDisabled = AppConfig.no3D"))
        assertTrue(canvas.contains("if (threeDDisabled)"))
        assertTrue(canvas.contains("0f to 0f"))
    }

    @Test
    fun `flat branch drops perspective camera and backface shade`() {
        val canvas = source("ui2/page/render/PageCurlCanvas.kt")
        assertTrue(canvas.contains("if (!threeDDisabled) cameraDistance = 12.dp.toPx()"))
        assertTrue(canvas.contains("if (!threeDDisabled && curl != null)"))
    }

    @Test
    fun `content still renders in degraded mode so page turn stays usable`() {
        val canvas = source("ui2/page/render/PageCurlCanvas.kt")
        assertTrue(canvas.contains("content()"))
    }

    private fun source(path: String): String = sequenceOf(
        File("src/main/java/io/legado/app/$path"),
        File("app/src/main/java/io/legado/app/$path"),
    ).first { it.isFile }.readText().replace("\r\n", "\n")
}
