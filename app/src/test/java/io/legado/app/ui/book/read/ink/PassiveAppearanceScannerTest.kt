package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 被动出场扫描器纯函数单测（Q-789 / Q-792）。
 *
 * Q-789 覆盖五类边界：空人物表 / 空章节文本 / 超 200 人上限 / 同章同人去重 / 人名含正则元字符字面量匹配。
 * Q-792 补三条确定性拦截用例：通用敬称停用不登记 / 两字别称不登记 / 三字本名登记。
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

    @Test
    fun `通用敬称即便作为本名也停用不登记`() {
        // Q-792：停用表优先于匹配口径；即便档案把「公子」收为本名，字面量命中也跳过，保守倾向不误记。
        val candidates = listOf(
            PassiveAppearanceScanner.CallCandidate("公子", "p1", realName = true),
        )
        val result = PassiveAppearanceScanner.matchGuardedNames("只见公子拂袖而去", candidates, 200)
        assertEquals(
            "停用表内通用敬称应跳过不登记，实际命中 $result",
            emptyList<PassiveAppearanceScanner.CallCandidate>(),
            result,
        )
    }

    @Test
    fun `两字别称不参与被动登记`() {
        // Q-792：两字称呼只有本名放行；来自字号 / 封号 / 别称的两字称呼歧义过大，门槛跳过。
        val candidates = listOf(
            PassiveAppearanceScanner.CallCandidate("阿瞒", "p1", realName = false),
        )
        val result = PassiveAppearanceScanner.matchGuardedNames("那人阿瞒为人狡诈", candidates, 200)
        assertEquals(
            "两字别称应被门槛拦截，实际命中 $result",
            emptyList<PassiveAppearanceScanner.CallCandidate>(),
            result,
        )
    }

    @Test
    fun `三字本名字面量命中并登记`() {
        // Q-792：三字以上称呼不受两字门槛限制；本名按既有字面量口径命中且只记一条。
        val candidate = PassiveAppearanceScanner.CallCandidate("诸葛亮", "p1", realName = true)
        val result = PassiveAppearanceScanner.matchGuardedNames("诸葛亮躬耕于南阳", listOf(candidate), 200)
        assertEquals("三字本名应字面量命中且只记一条，实际 $result", listOf(candidate), result)
    }
}
