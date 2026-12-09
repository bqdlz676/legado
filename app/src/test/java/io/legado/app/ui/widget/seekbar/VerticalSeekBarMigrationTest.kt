package io.legado.app.ui.widget.seekbar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VerticalSeekBarMigrationTest {

    // 已退役：原断言锁旧 view_read_menu.xml 内 VerticalSeekBarWrapper + AppCompatSeekBar 亮度滑杆
    // （seek_brightness、max=255、rotation=-90）；旧布局随 08fd6668b 删除，新壳无亮度竖滑杆
    // （缺口 G-亮度控件）。反射旧实现 VerticalSeekBar.kt 与 attrs.xml 已收口，不回流。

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

        assertTrue(source.contains("ViewCompat.LAYOUT_DIRECTION_LTR"))
        assertTrue(source.contains("MeasureSpec.makeMeasureSpec(contentHeight"))
        assertTrue(source.contains("child.measuredHeight + paddingLeft + paddingRight"))
        // 旧 ReadMenu seekBrightness.applyTint(accentColor) 着色接线随 08fd6668b 删除；
        // 新壳若上亮度滑杆需补 tint 接线（缺口 G-亮度滑杆 tint）。
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.exists() || it.parentFile?.exists() == true }
            ?: File(pathInApp)
    }
}
