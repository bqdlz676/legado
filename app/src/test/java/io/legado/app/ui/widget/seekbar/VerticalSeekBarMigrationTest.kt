package io.legado.app.ui.widget.seekbar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VerticalSeekBarMigrationTest {

    @Test
    fun brightnessControlUsesRotatedAppCompatSeekBar() {
        // 旧：view_read_menu.xml 以 VerticalSeekBarWrapper 横向 SeekBar 旋转 -90° 承载亮度滑杆
        // （id seek_brightness，max 255）。布局退役 Compose 化后，亮度进度与落屏亮收口到 ReadMenu；
        // 旧 XML 滑杆行（wrapper 挂载 / seekbar id / max 255 / rotation -90）由 Compose 竖向
        // 自绘轨道 BrightnessPanel / BrightnessSlider 承接，取值范围与停手写回口径照旧版。
        val readMenu = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ReadMenu.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(readMenu.contains("brightnessProgress by mutableStateOf(AppConfig.readBrightness)"))
        assertTrue(readMenu.contains("fun upBrightnessState()"))
        assertTrue(readMenu.contains("fun setScreenBrightness(value: Float)"))
    }

    @Test
    fun obsoleteReflectiveSeekBarImplementationIsRemoved() {
        assertFalse(
            projectFile("src/main/java/io/legado/app/ui/widget/seekbar/VerticalSeekBar.kt")
                .exists()
        )
        val attrs = projectFile("src/main/res/values/attrs.xml").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertFalse(attrs.contains("name=\"VerticalSeekBar\""))
        assertFalse(attrs.contains("name=\"seekBarRotation\""))
    }

    @Test
    fun wrapperKeepsDirectionAndCompactMeasurementRules() {
        val source = projectFile(
            "src/main/java/io/legado/app/ui/widget/seekbar/VerticalSeekBarWrapper.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val readMenu = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ReadMenu.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(source.contains("ViewCompat.LAYOUT_DIRECTION_LTR"))
        assertTrue(source.contains("MeasureSpec.makeMeasureSpec(contentHeight"))
        assertTrue(source.contains("child.measuredHeight + paddingLeft + paddingRight"))
        // 能力回补：旧 seek_brightness 滑杆在 Compose 侧有真实渲染承接件（BrightnessPanel /
        // BrightnessSlider）；旧 seekBrightness.applyTint(context.accentColor) 的强调色着色落到
        // brandGold 金饰轨道与 textAccent 圆点上，停手写回仍走 onBrightnessStopTracking →
        // AppConfig.readBrightness。
        assertTrue(readMenu.contains("BrightnessPanel"))
        assertTrue(readMenu.contains("BrightnessSlider"))
        assertTrue(readMenu.contains("onBrightnessStopTracking"))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.exists() || it.parentFile?.exists() == true }
            ?: File(pathInApp)
    }
}
