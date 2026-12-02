package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ScriptRunSplitter] 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/ScriptRunSplitter.kt`
 * 与 `ScriptRunState.kt`）：纯中文 / 全英文单段、中英混排三段、中英数标点其他五段、代理对
 * （emoji）不拆、emoji 归 Other、数字单独段、标点单独段、相邻同脚本合并、空 / 超上限拒绝、
 * 首尾衔接无缝、run 覆盖全长度且码点数守恒、单字符、幂等、混合大样本抽样各有主路径与边界
 * 断言；每个 sealed 分支 ≥1 测、每个公开常量 ≥1 测。断言同时绑状态名与成品字段，
 * 禁 `assertTrue(true)`、禁只断 `!= null`。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class ScriptRunSplitterTest {

    private val splitter: ScriptRunSplitter get() = ScriptRunSplitter

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: ScriptRunState): String = when (result) {
        is ScriptRunState.Split -> "Split"
        is ScriptRunState.SingleScript -> "SingleScript"
        is ScriptRunState.Rejected -> "Rejected"
    }

    private fun asSplit(r: ScriptRunState) = r as ScriptRunState.Split

    private fun asSingle(r: ScriptRunState) = r as ScriptRunState.SingleScript

    private fun asRejected(r: ScriptRunState) = r as ScriptRunState.Rejected

    /** 取 run 脚本序列；单段取唯一段，拒绝态返回空表。 */
    private fun scriptsOf(result: ScriptRunState): List<ScriptRun> = when (result) {
        is ScriptRunState.Split -> result.runs.map { it.script }
        is ScriptRunState.SingleScript -> listOf(result.segment.script)
        is ScriptRunState.Rejected -> emptyList()
    }

    /** 取 run 快照（起点、终点、脚本、码点数），供幂等与覆盖断言逐字段对账。 */
    private fun snapshotOf(result: ScriptRunState): List<RunSnapshot> = when (result) {
        is ScriptRunState.Split -> result.runs.map { RunSnapshot(it.start, it.endExclusive, it.script, it.codePointCount) }
        is ScriptRunState.SingleScript -> listOf(
            RunSnapshot(
                result.segment.start,
                result.segment.endExclusive,
                result.segment.script,
                result.segment.codePointCount,
            ),
        )
        is ScriptRunState.Rejected -> emptyList()
    }

    private data class RunSnapshot(
        val start: Int,
        val endExclusive: Int,
        val script: ScriptRun,
        val codePointCount: Int,
    )

    @Test
    fun `纯中文整段落单段 HAN`() {
        // 红点：汉字区间被误归 Other 或被按字切散，状态名 / 脚本断言红。
        val result = splitter.split("你好世界")
        assertEquals("SingleScript", stateName(result))
        val segment = asSingle(result).segment
        assertEquals(ScriptRun.HAN, segment.script)
        assertEquals(0, segment.start)
        assertEquals(4, segment.endExclusive)
        assertEquals(4, segment.codePointCount)
    }

    @Test
    fun `中英混排切出三段`() {
        // 红点：汉 / 拉边界未切开，或相邻汉段被错误合并，脚本序列断言红。
        val result = splitter.split("你好Hello世界")
        assertEquals("Split", stateName(result))
        assertEquals(listOf(ScriptRun.HAN, ScriptRun.LATIN, ScriptRun.HAN), scriptsOf(result))
        val runs = asSplit(result).runs
        assertEquals(0, runs[0].start)
        assertEquals(2, runs[0].endExclusive)
        assertEquals(2, runs[1].start)
        assertEquals(7, runs[1].endExclusive)
        assertEquals(7, runs[2].start)
        assertEquals(9, runs[2].endExclusive)
    }

    @Test
    fun `中英数字标点其他五段`() {
        // 红点：数字并入拉丁、标点并入其他、或符号漏归类，脚本序列断言红。
        val result = splitter.split("你好A1，★")
        assertEquals("Split", stateName(result))
        assertEquals(
            listOf(ScriptRun.HAN, ScriptRun.LATIN, ScriptRun.DIGIT, ScriptRun.PUNCT, ScriptRun.OTHER),
            scriptsOf(result),
        )
        val runs = asSplit(result).runs
        assertEquals(5, runs.size)
        assertEquals(1, runs[2].codePointCount)
        assertEquals(ScriptRun.PUNCT, runs[3].script)
        assertEquals(ScriptRun.OTHER, runs[4].script)
    }

    @Test
    fun `代理对 emoji 不拆开`() {
        // 红点：代理对被拆到两个 run，或终点下标按单码元计，emoji run 的起止 / 码点数断言红。
        val result = splitter.split("好🙂了")
        assertEquals("Split", stateName(result))
        val runs = asSplit(result).runs
        assertEquals(3, runs.size)
        val emoji = runs.first { it.script == ScriptRun.OTHER }
        assertEquals(1, emoji.start)
        assertEquals(3, emoji.endExclusive)
        assertEquals(1, emoji.codePointCount)
        assertEquals(4, "好🙂了".length)
    }

    @Test
    fun `emoji 单字符归 Other 单段`() {
        // 红点：emoji 被归标点或拉丁，脚本断言红。
        val result = splitter.split("🙂")
        assertEquals("SingleScript", stateName(result))
        val segment = asSingle(result).segment
        assertEquals(ScriptRun.OTHER, segment.script)
        assertEquals(1, segment.codePointCount)
        assertEquals(2, segment.endExclusive)
    }

    @Test
    fun `数字单独成段不与拉丁合并`() {
        // 红点：数字被并入相邻拉丁 run，段数 / 脚本序列断言红。
        val result = splitter.split("abc123def")
        assertEquals("Split", stateName(result))
        assertEquals(
            listOf(ScriptRun.LATIN, ScriptRun.DIGIT, ScriptRun.LATIN),
            scriptsOf(result),
        )
        val digitRun = asSplit(result).runs.first { it.script == ScriptRun.DIGIT }
        assertEquals(3, digitRun.start)
        assertEquals(6, digitRun.endExclusive)
        assertEquals(3, digitRun.codePointCount)
    }

    @Test
    fun `标点单独成段`() {
        // 红点：标点并入汉字 run，或被归其他，脚本序列断言红。
        val result = splitter.split("你好，世界")
        assertEquals("Split", stateName(result))
        assertEquals(
            listOf(ScriptRun.HAN, ScriptRun.PUNCT, ScriptRun.HAN),
            scriptsOf(result),
        )
        val punctRun = asSplit(result).runs.first { it.script == ScriptRun.PUNCT }
        assertEquals(2, punctRun.start)
        assertEquals(3, punctRun.endExclusive)
        assertEquals(1, punctRun.codePointCount)
    }

    @Test
    fun `相邻同脚本合并为一个 run`() {
        // 红点：同脚本邻段未合并，段数大于 1，状态名 / 码点数断言红。
        val latin = splitter.split("HelloWorld")
        assertEquals("SingleScript", stateName(latin))
        assertEquals(10, asSingle(latin).segment.codePointCount)

        val han = splitter.split("你好世界")
        assertEquals("SingleScript", stateName(han))
        assertEquals(ScriptRun.HAN, asSingle(han).segment.script)
    }

    @Test
    fun `空文本拒绝 EMPTY`() {
        // 红点：空串落单段或出空 run 表，状态名 / 原因断言红。
        val result = splitter.split("")
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(ScriptRejectReason.EMPTY, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
        assertTrue(rejected.events.last() is ScriptRunEvent.Rejected)
    }

    @Test
    fun `超上限拒绝 OVERLONG 不截断当完整`() {
        // 红点：超长文被截断出部分 run，或原因落空，状态名 / 原因 / 无 run 断言红。
        val over = "好".repeat(ScriptRunSplitter.MAX_TEXT_CODEPOINTS + 1)
        val result = splitter.split(over)
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(ScriptRejectReason.OVERLONG, rejected.reason)
        assertEquals(over, rejected.text)
        assertTrue(rejected.detail.contains(ScriptRunSplitter.MAX_TEXT_CODEPOINTS.toString()))
        assertTrue(snapshotOf(result).isEmpty())
    }

    @Test
    fun `公开上限常量取兜底值`() {
        // 红点：阈值被散落成其他魔法数，常量值断言红。
        assertEquals(4000, ScriptRunSplitter.MAX_TEXT_CODEPOINTS)
    }

    @Test
    fun `run 首尾衔接无缝`() {
        // 红点：相邻段起点不等于上段终点，衔接断言红。
        val result = splitter.split("你好A1，★🌙")
        val runs = when (result) {
            is ScriptRunState.Split -> result.runs
            else -> failCast(result)
        }
        for (index in 1 until runs.size) {
            assertEquals("第 $index 段衔接断裂", runs[index - 1].endExclusive, runs[index].start)
        }
    }

    @Test
    fun `run 覆盖全文本且码点数守恒`() {
        // 红点：首段起点非 0、末段终点非全长、码点数与原文不一致，覆盖断言红。
        val text = "混排Mix2026，标记★"
        val result = splitter.split(text)
        val runs = when (result) {
            is ScriptRunState.Split -> result.runs
            else -> failCast(result)
        }
        assertEquals(0, runs.first().start)
        assertEquals(text.length, runs.last().endExclusive)
        assertEquals(text.codePointCount(0, text.length), runs.sumOf { it.codePointCount })
    }

    @Test
    fun `单字符落单段`() {
        // 红点：单字符被切散或归错类，状态名 / 脚本断言红。
        val latin = splitter.split("A")
        assertEquals("SingleScript", stateName(latin))
        assertEquals(ScriptRun.LATIN, asSingle(latin).segment.script)

        val han = splitter.split("好")
        assertEquals("SingleScript", stateName(han))
        assertEquals(ScriptRun.HAN, asSingle(han).segment.script)
    }

    @Test
    fun `全英文落单段 LATIN`() {
        // 红点：拉丁字母被拆段或归其他，状态名 / 脚本断言红。
        val result = splitter.split("Kotlin")
        assertEquals("SingleScript", stateName(result))
        assertEquals(ScriptRun.LATIN, asSingle(result).segment.script)
    }

    @Test
    fun `重复切段幂等结果逐字段一致`() {
        // 红点：两次调用产出不同 run 表（依赖哈希序或可变状态），快照比对断言红。
        val text = "你好Hello123，★moon"
        val first = splitter.split(text)
        val second = splitter.split(text)
        assertEquals(stateName(first), stateName(second))
        assertEquals(snapshotOf(first), snapshotOf(second))
    }

    @Test
    fun `混合大样本抽样覆盖与分类一致`() {
        // 红点：大样本出现相邻同脚本未合并、覆盖缺口、或 run 分类与分类器不符，逐项断言红。
        val text = "中文Hi1，★".repeat(60)
        val result = splitter.split(text)
        assertTrue(result is ScriptRunState.Split)
        val runs = asSplit(result).runs
        assertEquals(0, runs.first().start)
        assertEquals(text.length, runs.last().endExclusive)
        assertEquals(text.codePointCount(0, text.length), runs.sumOf { it.codePointCount })
        for (index in 1 until runs.size) {
            assertEquals(runs[index - 1].endExclusive, runs[index].start)
            assertFalse("相邻同脚本未合并", runs[index].script == runs[index - 1].script)
        }
        for (run in runs) {
            val slice = text.substring(run.start, run.endExclusive)
            for (code in slice.codePoints().toArray()) {
                assertEquals(run.script, splitter.classify(code))
            }
        }
    }

    @Test
    fun `拉丁夹数字夹拉丁三段互不合并`() {
        // 红点：两侧拉丁被数字段连通成一个 run，段数断言红。
        val result = splitter.split("a1b")
        assertEquals("Split", stateName(result))
        assertEquals(
            listOf(ScriptRun.LATIN, ScriptRun.DIGIT, ScriptRun.LATIN),
            scriptsOf(result),
        )
        assertEquals(3, asSplit(result).runCount)
    }

    @Test
    fun `Split 携带 run 数与最长 run 码点数`() {
        // 红点：run 数 / 最长长度字段未按表汇总，汇总断言红。
        val result = splitter.split("你你你abc")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals(2, split.runCount)
        assertEquals(3, split.maxRunCodePoints)
    }

    @Test
    fun `符号与空白归 Other 并相邻合并`() {
        // 红点：空白 / 货币符号被归标点或拉丁，或相邻 Other 未合并，脚本序列 / 码点数断言红。
        val result = splitter.split("a $")
        assertEquals("Split", stateName(result))
        assertEquals(listOf(ScriptRun.LATIN, ScriptRun.OTHER), scriptsOf(result))
        val other = asSplit(result).runs.first { it.script == ScriptRun.OTHER }
        assertEquals(1, other.start)
        assertEquals(3, other.endExclusive)
        assertEquals(2, other.codePointCount)
    }

    @Test
    fun `越界 run 被内部不变量校验拦出`() {
        // 红点：校验器放行下标越界或衔接断裂的 run 表，原因返回值断言红。
        val outOfRange = listOf(ScriptRunSegment(0, 2, ScriptRun.HAN, 1))
        val bad = splitter.validateRuns("好", outOfRange)
        assertNotNull(bad)
        assertTrue(bad!!.contains("区间外"))

        val seamBreak = listOf(
            ScriptRunSegment(0, 1, ScriptRun.HAN, 1),
            ScriptRunSegment(2, 3, ScriptRun.HAN, 1),
        )
        val broken = splitter.validateRuns("好好好", seamBreak)
        assertNotNull(broken)
        assertTrue(broken!!.contains("衔接断裂"))

        val valid = listOf(ScriptRunSegment(0, 3, ScriptRun.HAN, 3))
        assertNull(splitter.validateRuns("好好好", valid))
    }

    /** 辅助：非 Split 态直接抛断言错误，避免 `as` 强转掩盖状态名红因。 */
    private fun failCast(result: ScriptRunState): Nothing {
        throw AssertionError("期望 Split，实际 ${stateName(result)}")
    }
}
