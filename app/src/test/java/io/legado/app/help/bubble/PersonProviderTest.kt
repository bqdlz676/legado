package io.legado.app.help.bubble

import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.ConfidenceTier
import io.legado.app.help.person.PersonDirectory
import io.legado.app.help.person.PersonProfile
import io.legado.app.help.person.PersonSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Q-852 · 气泡人物卡称谓 / 字号别称 / 谱系归一键去重验收（气泡路径）。
 *
 * 覆盖三条拼串接线：
 * 1. 称谓行（body `称谓　`）与字号别称行（detail `字 / 号 / 别称　`）共用的 callNames，
 *    经 [NameVariantKey.distinctByKey] 按归一键去重，同键变体只留首现原文；
 * 2. 谱系行（detail `谱系　`）逐项过归一键，空列表不出行、单项原样拼接不变形。
 *
 * 口径同 NameVariantKeyTest / PersonSheetSectionsTest：JVM classpath 上 `android.icu` 为 stub，
 * 繁转简退化恒等，繁简对同键合并仅设备 ICU 可用时生效；本件单测只锁零宽 / 首尾空白 / 全半角轴，
 * 繁简合并真值待云端 CI / 真机复核。样例均为合成串，不引用语料种子条目。
 */
class PersonProviderTest {

    @Before
    fun setUp() {
        ContextAnchor.reset()
    }

    private fun profile(
        id: String,
        name: String,
        aliases: List<String> = emptyList(),
        lineage: List<String> = emptyList(),
    ) = PersonProfile(
        personId = id,
        name = name,
        nationality = "合成国",
        identity = "合成身份",
        biography = "合成小传",
        aliases = aliases,
        lineage = lineage,
        notableEvent = "合成事迹",
        source = PersonSource.Classic("《合成典籍·合成列传》"),
        tier = ConfidenceTier.L1,
    )

    // ---------- 1. 称谓 / 字号别称同键去重（零宽轴） ----------

    @Test
    fun `称谓零宽变体同键去重 只留首现原文 不改写上屏`() {
        PersonDirectory.register(listOf(profile(
            id = "q852:zero",
            name = "归甲客",
            aliases = listOf("甲支称", "甲\u200B支称", "甲\uFEFF支称"),
        )))

        val bubble = PersonProvider.query("归甲客", ContextAnchor)
        assertNotNull(bubble)
        val detailLines = bubble!!.detail.split("\n")
        val bodyLines = bubble.body.split("\n")

        assertEquals("字 / 号 / 别称　甲支称", detailLines.first { it.startsWith("字 / 号 / 别称　") })
        assertEquals("称谓　甲支称", bodyLines.first { it.startsWith("称谓　") })
        // 同键变体只出一份：别称行全件仅一行，标签后仅一个条目。
        assertEquals(1, detailLines.count { it.startsWith("字 / 号 / 别称　") })
    }

    // ---------- 2. 首尾空白 / 全角空格变体只留首现 ----------

    @Test
    fun `首尾空白与全角空格变体 首现原文逐字保留 后续变体剔除`() {
        PersonDirectory.register(listOf(profile(
            id = "q852:trim",
            name = "归乙客",
            aliases = listOf(" 甲支称 ", "甲支称", "　甲支称　"),
        )))

        val bubble = PersonProvider.query("归乙客", ContextAnchor)
        assertNotNull(bubble)
        val detailLine = bubble!!.detail.split("\n").first { it.startsWith("字 / 号 / 别称　") }
        val bodyLine = bubble.body.split("\n").first { it.startsWith("称谓　") }

        // 首现原文带首尾空格逐字保留，后续空白 / 全角空格变体被剔除，不替换首现写法。
        assertEquals("字 / 号 / 别称　 甲支称 ", detailLine)
        assertEquals("称谓　 甲支称 ", bodyLine)
    }

    // ---------- 3. 谱系空列表不出行；单项不变形 ----------

    @Test
    fun `谱系空列表不出行 单项谱系原样拼接不变形`() {
        PersonDirectory.register(listOf(
            profile(id = "q852:lineage-empty", name = "归丙客", lineage = emptyList()),
            profile(id = "q852:lineage-single", name = "归丁客", lineage = listOf("支系 · 甲")),
        ))

        val emptyBubble = PersonProvider.query("归丙客", ContextAnchor)
        assertNotNull(emptyBubble)
        assertEquals(
            emptyList<String>(),
            emptyBubble!!.detail.split("\n").filter { it.startsWith("谱系　") },
        )

        val singleBubble = PersonProvider.query("归丁客", ContextAnchor)
        assertNotNull(singleBubble)
        assertEquals(
            "谱系　支系 · 甲",
            singleBubble!!.detail.split("\n").first { it.startsWith("谱系　") },
        )
    }

    // ---------- 4. D8 · 同场人物 / 首末出场块并入 detail（既有档案行不丢） ----------

    @Test
    fun `D8 同场人物与首末出场块并入人物气泡 detail`() {
        ContextAnchor.bookId = "d8-book"
        PersonDirectory.register(listOf(
            profile(id = "d8:zhu", name = "同场甲"),
            profile(id = "d8:lv", name = "同场乙"),
        ))
        PersonDirectory.recordAppearance(
            AppearanceRecord("d8:zhu", "d8-book", "ch1", 0, "卷一", "甲初登场"),
        )
        PersonDirectory.recordAppearance(
            AppearanceRecord("d8:zhu", "d8-book", "ch3", 2, "卷三", "甲末段"),
        )
        PersonDirectory.recordAppearance(
            AppearanceRecord("d8:lv", "d8-book", "ch1", 1, "卷一", "乙同场"),
        )

        val bubble = PersonProvider.query("同场甲", ContextAnchor)
        assertNotNull(bubble)
        val detail = bubble!!.detail.split("\n")

        // 既有档案行不丢：本名 / 生卒 / 事迹仍在。
        assertTrue(detail.any { it.startsWith("本名　") })
        assertTrue(detail.any { it.startsWith("事迹　") })

        // 同场人物块：共现者按出场表同章同现管道带出，不另造抽取。
        assertTrue(detail.contains("【同场人物】"))
        assertTrue(detail.any { it.contains("同场乙") })

        // 首末出场块：仅 Hit 分支落「首次 / 末次」成对行。
        assertTrue(detail.contains("【首末出场】"))
        assertTrue(detail.any { it.startsWith("首次　") })
        assertTrue(detail.any { it.startsWith("末次　") })
    }

    @Test
    fun `D8 出场表未索引 首末块不出 既有档案气泡不降级`() {
        ContextAnchor.bookId = "d8-nobook"
        PersonDirectory.register(listOf(profile(id = "d8:orphan", name = "孤档客")))

        val bubble = PersonProvider.query("孤档客", ContextAnchor)
        assertNotNull(bubble)
        val detail = bubble!!.detail.split("\n")
        assertFalse(detail.any { it.startsWith("【首末出场】") })
        assertFalse(detail.any { it.startsWith("首次　") })
        // 未索引不挂边界态行，本名行仍在。
        assertTrue(detail.any { it.startsWith("本名　") })
    }
}
