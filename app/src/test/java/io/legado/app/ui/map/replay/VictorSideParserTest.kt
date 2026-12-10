package io.legado.app.ui.map.replay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.File

/**
 * 沙盘败方轨解析器单测：键名兼容、取值形态、单侧反推、自相矛盾降级、非法输入兜底。
 * 纯 JVM，不依赖 Android 资源；所有用例不允许抛异常穿透。
 */
class VictorSideParserTest {

    // ── 胜方六种键名各命中一次 ──

    @Test
    fun `victor 键名解析为胜方 ID`() {
        assertEquals("qin", VictorSideParser.parseVictorSide("""{"victor":"qin"}"""))
    }

    @Test
    fun `winner 键名解析为胜方 ID`() {
        assertEquals("qin", VictorSideParser.parseVictorSide("""{"winner":"qin"}"""))
    }

    @Test
    fun `victorySide 键名解析为胜方 ID`() {
        assertEquals("qin", VictorSideParser.parseVictorSide("""{"victorySide":"qin"}"""))
    }

    @Test
    fun `胜方 中文键名解析为胜方 ID`() {
        assertEquals("qin", VictorSideParser.parseVictorSide("""{"胜方":"qin"}"""))
    }

    @Test
    fun `获胜方 中文键名解析为胜方 ID`() {
        assertEquals("qin", VictorSideParser.parseVictorSide("""{"获胜方":"qin"}"""))
    }

    @Test
    fun `胜 单字键名解析为胜方 ID`() {
        assertEquals("qin", VictorSideParser.parseVictorSide("""{"胜":"qin"}"""))
    }

    // ── 败方四种键名各命中一次 ──

    @Test
    fun `loser 键名解析为败方 ID`() {
        val facts = VictorSideParser.parseCampaignSide("""{"loser":"zhao"}""")
        assertEquals("zhao", facts?.loserSideId)
    }

    @Test
    fun `defeated 键名解析为败方 ID`() {
        val facts = VictorSideParser.parseCampaignSide("""{"defeated":"zhao"}""")
        assertEquals("zhao", facts?.loserSideId)
    }

    @Test
    fun `败方 中文键名解析为败方 ID`() {
        val facts = VictorSideParser.parseCampaignSide("""{"败方":"zhao"}""")
        assertEquals("zhao", facts?.loserSideId)
    }

    @Test
    fun `战败方 中文键名解析为败方 ID`() {
        val facts = VictorSideParser.parseCampaignSide("""{"战败方":"zhao"}""")
        assertEquals("zhao", facts?.loserSideId)
    }

    // ── 三种取值形态各命中一次 ──

    @Test
    fun `字符串 ID 形态直接采信`() {
        assertEquals("qin", VictorSideParser.parseVictorSide("""{"victor":"qin"}"""))
    }

    @Test
    fun `数字 ID 形态归一为字符串`() {
        assertEquals("201", VictorSideParser.parseVictorSide("""{"victor":201}"""))
    }

    @Test
    fun `对象形态取 id 字段`() {
        val raw = """{"victor":{"id":"qin","name":"秦"}}"""
        assertEquals("qin", VictorSideParser.parseVictorSide(raw))
    }

    // ── 单侧给出 + 阵营集合反推另一侧 ──

    @Test
    fun `只有胜方时由阵营集合反推败方并记 Inferred`() {
        val raw = """
            {"victor":"qin","sides":[{"id":"qin","name":"秦"},{"id":"zhao","name":"赵"}]}
        """.trimIndent()
        val facts = VictorSideParser.parseCampaignSide(raw)

        assertEquals("qin", facts?.victorSideId)
        assertEquals("zhao", facts?.loserSideId)
        assertSame(Confidence.Inferred, facts?.confidence)
    }

    @Test
    fun `只有败方时由阵营集合反推胜方并记 Inferred`() {
        val raw = """
            {"loser":"zhao","sides":[{"id":"qin","name":"秦"},{"id":"zhao","name":"赵"}]}
        """.trimIndent()
        val facts = VictorSideParser.parseCampaignSide(raw)

        assertEquals("qin", facts?.victorSideId)
        assertEquals("zhao", facts?.loserSideId)
        assertSame(Confidence.Inferred, facts?.confidence)
    }

    @Test
    fun `两侧都明确给出且不矛盾时记 Exact`() {
        val raw = """
            {"victor":"qin","loser":"zhao","sides":[{"id":"qin"},{"id":"zhao"}]}
        """.trimIndent()
        val facts = VictorSideParser.parseCampaignSide(raw)

        assertEquals("qin", facts?.victorSideId)
        assertEquals("zhao", facts?.loserSideId)
        assertSame(Confidence.Exact, facts?.confidence)
    }

    // ── 自相矛盾：两侧同 ID，整体退回未知 ──

    @Test
    fun `胜方败方指向同一 ID 时两侧置 null 且置信度 Unknown`() {
        val facts = VictorSideParser.parseCampaignSide("""{"victor":"qin","loser":"qin"}""")

        assertNull(facts?.victorSideId)
        assertNull(facts?.loserSideId)
        assertSame(Confidence.Unknown, facts?.confidence)
    }

    // ── 非法 / 空输入：不抛异常，按约定返回 null ──

    @Test
    fun `截断的非 JSON 串返回 null 且不抛异常`() {
        assertNull(VictorSideParser.parseCampaignSide("""{"victor":"qin" """))
        assertNull(VictorSideParser.parseVictorSide("""{"victor":"qin" """))
    }

    @Test
    fun `根节点为数组返回 null`() {
        assertNull(VictorSideParser.parseCampaignSide("""[1, 2, 3]"""))
    }

    @Test
    fun `根节点为数字返回 null`() {
        assertNull(VictorSideParser.parseCampaignSide("123"))
    }

    @Test
    fun `null 输入返回 null`() {
        assertNull(VictorSideParser.parseCampaignSide(null))
        assertNull(VictorSideParser.parseVictorSide(null))
    }

    @Test
    fun `空白串输入返回 null`() {
        assertNull(VictorSideParser.parseCampaignSide("   "))
        assertNull(VictorSideParser.parseVictorSide("\t"))
    }

    @Test
    fun `胜方字段类型错位为数组时不抛异常并记 Unknown`() {
        val facts = VictorSideParser.parseCampaignSide("""{"victor":["qin","zhao"]}""")

        assertNull(facts?.victorSideId)
        assertNull(facts?.loserSideId)
        assertSame(Confidence.Unknown, facts?.confidence)
    }

    @Test
    fun `胜负字段落在嵌套 victory 容器内也能命中`() {
        val raw = """{"victory":{"winner":"qin","loser":"zhao"}}"""
        val facts = VictorSideParser.parseCampaignSide(raw)

        assertEquals("qin", facts?.victorSideId)
        assertEquals("zhao", facts?.loserSideId)
        assertSame(Confidence.Exact, facts?.confidence)
    }

    // ── 既有资产别名：campaign JSON victory.side ──

    @Test
    fun `嵌套 victory 容器内 side 别名解析为胜方 ID`() {
        val raw = """{"victory":{"side":"qin"}}"""
        assertEquals("qin", VictorSideParser.parseVictorSide(raw))
    }

    @Test
    fun `嵌套 victory 容器内 sideId 别名解析为胜方 ID`() {
        val raw = """{"victory":{"sideId":"qin"}}"""
        assertEquals("qin", VictorSideParser.parseVictorSide(raw))
    }

    @Test
    fun `victory target 是败方主帅军 id 不被当作阵营 ID`() {
        // target 指向军队 id（zhaokuo），不是阵营；解析器不读 target，胜方仍取 side。
        val raw = """{"victory":{"type":"annihilate","target":"zhaokuo","side":"qin"}}"""
        assertEquals("qin", VictorSideParser.parseVictorSide(raw))
    }

    // ── 接线层 resolveVictorSideId：Exact/Inferred 写值，Unknown 回落 null ──

    @Test
    fun `resolveVictorSideId 两侧明确给出时写胜方 ID`() {
        val raw = """{"victor":"qin","loser":"zhao"}"""
        assertEquals("qin", VictorSideParser.resolveVictorSideId(raw))
    }

    @Test
    fun `resolveVictorSideId 反推情形下仍写胜方 ID`() {
        val raw = """{"victor":"qin","sides":[{"id":"qin"},{"id":"zhao"}]}"""
        assertEquals("qin", VictorSideParser.resolveVictorSideId(raw))
    }

    @Test
    fun `resolveVictorSideId 自相矛盾时回落 null`() {
        assertNull(VictorSideParser.resolveVictorSideId("""{"victor":"qin","loser":"qin"}"""))
    }

    @Test
    fun `resolveVictorSideId 非法输入回落 null`() {
        assertNull(VictorSideParser.resolveVictorSideId("""{"victor":"qin" """))
        assertNull(VictorSideParser.resolveVictorSideId(null))
        assertNull(VictorSideParser.resolveVictorSideId("   "))
    }

    // ── 种子战役烟雾：源战役 JSON 经解析器得出预设胜方 qin ──

    @Test
    fun `种子战役源数据经解析器解析出胜方 qin`() {
        val raw = File(repositoryRoot(), "app/src/main/assets/map/campaigns/changping.json").readText()
        assertEquals("qin", VictorSideParser.resolveVictorSideId(raw))
    }

    private fun repositoryRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main/assets").isDirectory }
    }
}
