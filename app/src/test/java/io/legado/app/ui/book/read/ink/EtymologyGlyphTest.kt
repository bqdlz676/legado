package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字源演变五字形契约 JVM 单测（纯 JVM，不触 Android / Compose / 字典单例）。
 *
 * 被测：[EtymologyEra] 五时代序列与底注、[ETYMOLOGY_HOLD_MS] / [ETYMOLOGY_MORPH_MS]
 * 常量、[PathMorph] 抽点 / 重采样 / 插值端点、[EtymologyPlayback] 推进 / 快进 / 慢看 /
 * 重播 / 空表兜底、[assembleEtymology] 与 [etymologySection] 空载兜底。
 *
 * 断言口径逐字对齐规格切片-04 §6：五时代竖排、停顿 600ms、形变段 400ms、无数据落「暂无字源」。
 */
class EtymologyGlyphTest {

    @Test
    fun `五时代固定顺序为甲骨文金文小篆隶书楷书`() {
        assertEquals(5, EtymologyEra.ORDER.size)
        assertEquals(
            listOf("甲骨文·商", "金文·西周", "小篆·《说文》", "隶书·汉", "楷书"),
            EtymologyEra.ORDER.map { it.note },
        )
    }

    @Test
    fun `停顿与形变时长常量为六百毫秒与四百毫秒`() {
        assertEquals(600L, ETYMOLOGY_HOLD_MS)
        assertEquals(400L, ETYMOLOGY_MORPH_MS)
    }

    @Test
    fun `同点数路径插值端点等于起终点且长度一致`() {
        val from = "M 0 0 L 10 0 L 10 10"
        val to = "M 0 0 L 20 0 L 20 20"
        val start = PathMorph.morphPoints(from, to, 0f)
        val end = PathMorph.morphPoints(from, to, 1f)
        assertEquals(PathMorph.pointsOf(from).size, start.size)
        assertEquals(PathMorph.pointsOf(to).size, end.size)
        assertEquals(PathMorph.pointsOf(from), start)
        assertEquals(PathMorph.pointsOf(to), end)
    }

    @Test
    fun `点数不等重采样不崩且输出取两端较小点数`() {
        val from = "M 0 0 L 1 1 L 2 2 L 3 3"
        val to = "M 0 0 L 9 9"
        val mid = PathMorph.morphPoints(from, to, 0.5f)
        assertTrue(mid.isNotEmpty())
        assertEquals(minOf(4, 2), mid.size)
    }

    @Test
    fun `空路径与坏数值回落空表不抛异常`() {
        assertTrue(PathMorph.pointsOf("").isEmpty())
        assertTrue(PathMorph.pointsOf("M ").isEmpty())
        assertTrue(PathMorph.morphPoints("", "M 1 1", 0.5f).isEmpty())
    }

    @Test
    fun `点列回填路径串以起点命令开头`() {
        val points = listOf(Pair(0f, 0f), Pair(10f, 10f))
        val dsl = PathMorph.toPathString(points)
        assertTrue(dsl.startsWith("M 0.0 0.0"))
        assertTrue(dsl.contains("L 10.0 10.0"))
        assertTrue(PathMorph.toPathString(emptyList()).isEmpty())
    }

    @Test
    fun `状态机初始驻留甲骨文 推进先形变再落下一阶段`() {
        val machine = EtymologyPlayback(5)
        assertEquals(0, machine.stage)
        assertEquals(EtymologyPhase.HOLD, machine.phase)
        machine.advance()
        assertEquals(EtymologyPhase.MORPH, machine.phase)
        machine.advance()
        assertEquals(1, machine.stage)
        assertEquals(EtymologyPhase.HOLD, machine.phase)
    }

    @Test
    fun `快进跳阶段 慢看回上一阶段 重播复位`() {
        val machine = EtymologyPlayback(5)
        machine.skipStage()
        assertEquals(1, machine.stage)
        machine.skipStage()
        assertEquals(2, machine.stage)
        machine.stepBack()
        assertEquals(1, machine.stage)
        machine.replay()
        assertEquals(0, machine.stage)
        assertEquals(false, machine.finished)
    }

    @Test
    fun `末段推进收束为完成态`() {
        val machine = EtymologyPlayback(2)
        machine.advance()
        machine.advance()
        machine.advance()
        machine.advance()
        assertEquals(1, machine.stage)
        assertTrue(machine.finished)
    }

    @Test
    fun `空表状态机直接完成 拍节与手势均不播`() {
        val machine = EtymologyPlayback(0)
        assertTrue(machine.finished)
        machine.advance()
        machine.skipStage()
        machine.stepBack()
        machine.replay()
        assertTrue(machine.finished)
    }

    @Test
    fun `空源装配空表 字源段落兜底文案`() {
        val glyphs = assembleEtymology(EmptyEtymologySource, "龘")
        assertTrue(glyphs.isEmpty())
        val section = etymologySection(EmptyEtymologySource, "龘")
        assertEquals(CharSectionKind.ETYMOLOGY, section.kind)
        assertEquals(listOf(ETYMOLOGY_EMPTY_TEXT), section.lines)
    }

    @Test
    fun `有字形数据字源段出可点入口行`() {
        val stub = object : EtymologySource {
            override fun glyphsOf(token: String) =
                EtymologyEra.ORDER.map { EtymologyGlyph(it, "M 0 0 L 1 1") }
        }
        val section = etymologySection(stub, "天")
        assertEquals(CharSectionKind.ETYMOLOGY, section.kind)
        assertEquals(listOf("字源演变 ›"), section.lines)
    }

    @Test
    fun `分区枚举含字源且原四分区仍在`() {
        val names = CharSectionKind.entries.map { it.name }
        assertTrue(names.contains("ETYMOLOGY"))
        assertTrue(names.contains("PRONUNCIATION"))
        assertTrue(names.contains("SHUOWEN"))
        assertTrue(names.contains("QUOTATIONS"))
        assertTrue(names.contains("WORDS"))
    }
}
