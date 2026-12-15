package io.legado.app.ui.components.inkslate

import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 画板工具图标映射单测（切片-24 `PAINT_TOOLS` 落点）。
 *
 * 为什么测这条：画板工具栏原先只露文字，本轮接矢量图；断言七工具逐枚对得上登记清单，
 * 撤销/重做/导出三件底栏图标各自独立，防以后加工具或换图时图标与工具错位。
 * 纯 JVM：不构造 Context、不测像素。
 */
class PaintToolIconsTest {

    @Test
    fun seven_tools_map_to_seven_distinct_icons() {
        assertEquals(7, PaintToolIcons.ordered.size)
        assertEquals(7, PaintToolIcons.ordered.toSet().size)
        assertTrue(PaintToolIcons.ordered.all { it > 0 })
    }

    @Test
    fun undo_redo_export_resolve_to_registered_icons() {
        assertEquals(InkIconSet.PAINT_UNDO, PaintToolIcons.undo)
        assertEquals(InkIconSet.PAINT_REDO, PaintToolIcons.redo)
        assertEquals(InkIconSet.PAINT_EXPORT, PaintToolIcons.export)
    }

    @Test
    fun bottom_bar_icons_are_distinct_from_tool_icons() {
        val bottom = setOf(PaintToolIcons.undo, PaintToolIcons.redo, PaintToolIcons.export)
        assertEquals(3, bottom.size)
        assertTrue(bottom.none { it in PaintToolIcons.ordered })
    }

    @Test
    fun each_tool_maps_to_expected_icon() {
        assertEquals(InkIconSet.PAINT_BRUSH, PaintToolIcons.iconFor(InkTool.BRUSH))
        assertEquals(InkIconSet.PAINT_LINE, PaintToolIcons.iconFor(InkTool.LINE))
        assertEquals(InkIconSet.PAINT_ARROW, PaintToolIcons.iconFor(InkTool.ARROW))
        assertEquals(InkIconSet.PAINT_RECT, PaintToolIcons.iconFor(InkTool.RECT))
        assertEquals(InkIconSet.PAINT_CIRCLE, PaintToolIcons.iconFor(InkTool.CIRCLE))
        assertEquals(InkIconSet.PAINT_TEXT, PaintToolIcons.iconFor(InkTool.TEXT))
        assertEquals(InkIconSet.PAINT_ERASER, PaintToolIcons.iconFor(InkTool.ERASER))
    }
}
