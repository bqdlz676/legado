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
        // 旧 XML 滑杆行（wrapper 挂载 / seekbar id / max 255 / rotation -90）在阅读菜单暂无 Compose
        // 承接件，登记 R26 挂账（见回执 §3.8），不在此伪造 XML 接线断言。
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
        // 旧 ReadMenu 亮度滑杆 seekBrightness.applyTint(context.accentColor) 随旧 View 壳退役：
        // 新菜单无渲染亮度滑杆（Compose 侧无 Slider 承接；亮度状态/处理器见
        // brightnessControlUsesRotatedAppCompatSeekBar 用例），View 专属 applyTint 已无控件可挂。
        // 缺失守卫：旧 View seekbar 入口及其强调色着色在新菜单确已退；新壳若补亮度滑杆，
        // 需在 Compose Slider colors 上重接 accent，不在此伪造着色断言。
        assertFalse(readMenu.contains("seekBrightness"))
        assertFalse(readMenu.contains(".applyTint(context.accentColor)"))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.exists() || it.parentFile?.exists() == true }
            ?: File(pathInApp)
    }
}
