package io.legado.app.contrast

import io.legado.app.contrast.engine.LayoutEngine
import io.legado.app.contrast.ui.VerticalCell
import io.legado.app.contrast.ui.VerticalGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** W3 引擎接入的契约：门面几何与竖排网格逐格一致、标点不丢、GL-013 边界不被击穿。 */
class LayoutEngineTest {

    @Test
    fun engine_facade_matches_grid_geometry() {
        val g = VerticalGrid.of(360f, 600f, 18f, 20f)
        val text = "甲乙丙丁戊己庚辛壬癸子丑寅卯辰巳午未申酉戌亥"
        val page = LayoutEngine.verticalPage(text, 18f, 32.4f, 45f, g.rows)
        assertEquals(22, page.cells.size)
        assertTrue("合法度量不应有兜底告警: ${page.warnings}", page.warnings.isEmpty())
        assertEquals(VerticalCell(17, "未", 1, 0), page.cells[17])
        // 网格自身的 layout 现在走引擎，两条路径必须逐格相等（含 col/row/index/ch）
        assertEquals(g.layout(text), page.cells)
    }

    @Test
    fun engine_facade_keeps_punctuation_and_survives_bad_rows() {
        val page = LayoutEngine.verticalPage("「甲」，乙。", 18f, 32.4f, 45f, 17)
        assertEquals(listOf("「", "甲", "」", "，", "乙", "。"), page.cells.map { it.ch })
        // rows=0 是非法规格：门面 coerceAtLeast(1) 兜底，不抛异常、不丢字
        val odd = LayoutEngine.verticalPage("甲乙丙", 18f, 32.4f, 45f, 0)
        assertEquals(3, odd.cells.size)
    }

    @Test
    fun gl013_only_facade_touches_the_engine_package() {
        val src = File("src/main/java")
        assertTrue("单测工作目录应为 app 模块: ${File(".").absolutePath}", src.isDirectory)
        val offenders = src.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("io.legado.app.core.text") }
            .map { it.relativeTo(src).path }
            .toList()
        assertEquals(listOf("io/legado/app/contrast/engine/LayoutEngine.kt"), offenders)
    }
}