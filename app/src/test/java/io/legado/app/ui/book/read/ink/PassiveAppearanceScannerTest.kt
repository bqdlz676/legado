package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 被动出场扫描器纯函数单测（Q-789）。
 *
 * 覆盖五类边界：空人物表 / 空章节文本 / 超 200 人上限 / 同章同人去重 / 人名含正则元字符字面量匹配。
 * 只调扫描器内抽出的纯函数 [PassiveAppearanceScanner.matchNames]，不触协程上下文、档案与 Android 类，
 * 可在纯 JVM 环境跑；写表 / 取消 / 截断口径由 scan 链路在 CI 真机与后续用例兜底。
 */
class PassiveAppearanceScannerTest {

    @Test
    fun `空人物表不产生任何命中`() {
        val result = PassiveAppearanceScanner.matchNames("张三推门进屋", emptyList(), 200)
        assertEquals("人物表为空时应返回空名单，实际命中 $result", emptyList<String>(), result)
    }

    @Test
    fun `空章节文本不产生任何命中`() {
        val result = PassiveAppearanceScanner.matchNames("", listOf("张三", "李四"), 200)
        assertEquals("章节文本为空时应返回空名单，实际命中 $result", emptyList<String>(), result)
    }

    @Test
    fun `命中人数超过上限时最多保留 200 条`() {
        // 固定三位宽度编码，避免「P1」被子串「P10」误命中，保证 201 个候选互不重叠。
        val names = (1..201).map { "P" + it.toString().padStart(3, '0') }
        val text = names.joinToString(" ")
        val result = PassiveAppearanceScanner.matchNames(text, names, 200)
        assertEquals("上限 200 时命中条数应被截断为 200，实际 ${result.size} 条", 200, result.size)
        assertTrue("命中名单应全部来自候选表，越界项：${result.filter { it !in names }}", result.all { it in names })
    }

    @Test
    fun `同一称呼在章内重复出现只记一条`() {
        val result = PassiveAppearanceScanner.matchNames("张三 张三 张三 又唤张三", listOf("张三"), 200)
        assertEquals("同人同章重复出现应去重为一条，实际 $result", listOf("张三"), result)
    }

    @Test
    fun `人名含正则元字符按字面量匹配且不抛异常`() {
        // 这串字符若被塞进正则构造会直接 PatternSyntaxException；这里走字面量 indexOf，应按普通字符命中。
        val metaName = ".*+?()[]"
        val text = "只见那人 .*+?()[] 立在廊下不语"
        val result = PassiveAppearanceScanner.matchNames(text, listOf(metaName), 200)
        assertEquals("元字符人名应按字面量命中且只记一条，实际 $result", listOf(metaName), result)
    }
}
