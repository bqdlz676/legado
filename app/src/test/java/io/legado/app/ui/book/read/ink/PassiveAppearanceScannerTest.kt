package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 被动出场扫描器纯函数单测（Q-789 / Q-792）。
 *
 * Q-789 覆盖五类边界：空人物表 / 空章节文本 / 超 200 人上限 / 同章同人去重 / 人名含正则元字符字面量匹配。
 * Q-792 补三条确定性拦截用例：通用敬称停用不登记 / 两字别称不登记 / 三字本名登记。
 * Q-809 补七类边界：停用表代表词对照 / 两字门槛分层对照 / 重复出现幂等 / 标点换行引号邻接 /
 * 补充平面代理对 / limit 零一超上限 / 守卫口径双空。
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

    @Test
    fun `通用敬称即便登记为本名也被停用表跳过不登记`() {
        // Q-809：停用表代表词（公子/姑娘/夫人/先生/老爷）即便档案按本名收录，字面量命中也跳过。
        // 停用表常量为 private，测试件不可直接引用；这里经 matchGuardedNames 公开面等价行为锁定拦截口径。
        val candidates = listOf(
            PassiveAppearanceScanner.CallCandidate("公子", "p1", realName = true),
            PassiveAppearanceScanner.CallCandidate("姑娘", "p2", realName = true),
            PassiveAppearanceScanner.CallCandidate("夫人", "p3", realName = true),
            PassiveAppearanceScanner.CallCandidate("先生", "p4", realName = true),
            PassiveAppearanceScanner.CallCandidate("老爷", "p5", realName = true),
        )
        val text = "公子唤姑娘，夫人随先生，老爷端坐堂上"
        val result = PassiveAppearanceScanner.matchGuardedNames(text, candidates, 200)
        assertEquals(
            "停用表内通用敬称应全部跳过不登记，实际命中 $result",
            emptyList<PassiveAppearanceScanner.CallCandidate>(),
            result,
        )
    }

    @Test
    fun `两字本名放行两字别称跳过三字别称放行`() {
        // Q-809：两字门槛分层对照口径——两字本名登记；两字字号/别称跳过；三字以上别称放行。
        val candidates = listOf(
            PassiveAppearanceScanner.CallCandidate("赵云", "p1", realName = true),
            PassiveAppearanceScanner.CallCandidate("子龙", "p1", realName = false),
            PassiveAppearanceScanner.CallCandidate("卧龙居士", "p2", realName = false),
        )
        val text = "赵云字子龙，号卧龙居士，常山真定人也"
        val result = PassiveAppearanceScanner.matchGuardedNames(text, candidates, 200)
        assertEquals(
            "应只放行两字本名与三字别称，两字别称被拦截，实际 ${result.map { it.name }}",
            listOf("赵云", "卧龙居士"),
            result.map { it.name },
        )
    }

    @Test
    fun `同一候选章内多次出现纯函数层只记一条`() {
        // Q-809：幂等同章同人在纯函数层按候选去重；personId 级去重在 scan 链路外层兜底。
        val candidate = PassiveAppearanceScanner.CallCandidate("张三", "p1", realName = true)
        val result = PassiveAppearanceScanner.matchGuardedNames("张三 张三 张三 又唤张三", listOf(candidate), 200)
        assertEquals("同一候选重复出现应只记一条，实际 $result", listOf(candidate), result)
    }

    @Test
    fun `人名紧邻标点换行引号仍字面量命中`() {
        // Q-809：字面量 indexOf 不依赖词边界；人名后接逗号/句号/引号/换行均应命中且只记一条。
        val result = PassiveAppearanceScanner.matchNames(
            "「李寻欢，」踱入院内。\n李寻欢立在廊下不语",
            listOf("李寻欢"),
            200,
        )
        assertEquals("紧邻标点/换行/引号的人名应命中且去重，实际 $result", listOf("李寻欢"), result)
    }

    @Test
    fun `正文夹emoji与生僻扩展区汉字不抛异常不串位`() {
        // Q-809：补充平面代理对（emoji 😀 U+1F600、生僻字 𠮷 U+20BB7）出现在正文中，
        // 纯函数按码元索引查找不应抛异常、不应把半个代理对串到相邻字符；生僻字整对命中一条，emoji 不计入名单。
        val rareChar = "𠮷"
        val text = "只见${rareChar}😀与那少年相对而立，${rareChar}又笑了一声😊"
        val result = PassiveAppearanceScanner.matchNames(text, listOf(rareChar), 200)
        assertEquals("补充平面生僻字应整对命中一条，实际 $result", listOf(rareChar), result)
        assertEquals("结果不应包含 emoji，实际 $result", emptyList<String>(), result.filter { it.contains("😀") || it.contains("😊") })
    }

    @Test
    fun `limit为零或一或超上限时条数不超限且不重复`() {
        // Q-809：limit=0 空结果；limit=1 最多一条且不重复；limit 超过候选数时全量返回且保持去重有序。
        val names = (1..5).map { "N" + it.toString().padStart(3, '0') }
        val longText = names.joinToString(" ") + "　".repeat(2000)
        val zero = PassiveAppearanceScanner.matchNames(longText, names, 0)
        assertEquals("limit=0 应返回空名单，实际 $zero", emptyList<String>(), zero)

        val one = PassiveAppearanceScanner.matchNames(longText, names, 1)
        assertEquals("limit=1 应只保留一条，实际 ${one.size} 条", 1, one.size)
        assertEquals("limit=1 结果应无重复，实际 $one", one.distinct(), one)

        val over = PassiveAppearanceScanner.matchNames(longText, names, 999)
        assertEquals("limit 超候选数应全量返回，实际 ${over.size} 条", names.size, over.size)
        assertEquals("全量结果应保持有序去重，实际 $over", names, over)
        assertEquals("全量结果不应有重复项，实际 $over", over.distinct(), over)
    }

    @Test
    fun `空文本空候选表在守卫口径下返回空不抛`() {
        // Q-809：守卫纯函数双空分支——空正文 / 空候选表均返回空名单，不抛异常。
        val candidate = PassiveAppearanceScanner.CallCandidate("张三", "p1", realName = true)
        val byEmptyText = PassiveAppearanceScanner.matchGuardedNames("", listOf(candidate), 200)
        assertEquals("空正文应返回空名单，实际 $byEmptyText", emptyList<PassiveAppearanceScanner.CallCandidate>(), byEmptyText)

        val byEmptyCandidates = PassiveAppearanceScanner.matchGuardedNames("张三推门进屋", emptyList(), 200)
        assertEquals("空候选表应返回空名单，实际 $byEmptyCandidates", emptyList<PassiveAppearanceScanner.CallCandidate>(), byEmptyCandidates)
    }
}
