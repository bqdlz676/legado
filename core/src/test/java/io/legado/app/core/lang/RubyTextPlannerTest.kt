package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RubyTextPlanner] 单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/RubyTextPlanner.kt` 与
 * `RubyTextState.kt`）：单条注音、两条不重叠、两条重叠拒绝（含重叠对列出）、相邻衔接不重叠、
 * 基字数 0 / 负拒绝、起始负 / 末尾越界拒绝、注音空 / 全空白拒绝、注音超长拒绝、条目超上限拒绝、
 * 无标注态、升序稳定、幂等、中文基字覆盖、代理对字位、大样本抽样、确定序各有主路径与边界
 * 断言；每个 sealed 分支 ≥1 测、每个公开常量 ≥1 测、空 / 超界边界 ≥1 测。断言同时绑状态名与
 * 成品字段，禁 `assertTrue(true)`、禁只断 `!= null`。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class RubyTextPlannerTest {

    private val planner: RubyTextPlanner get() = RubyTextPlanner

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: RubyTextState): String = when (result) {
        is RubyTextState.Annotated -> "Annotated"
        is RubyTextState.NoAnnotation -> "NoAnnotation"
        is RubyTextState.Rejected -> "Rejected"
    }

    private fun asAnnotated(r: RubyTextState) = r as RubyTextState.Annotated

    private fun asRejected(r: RubyTextState) = r as RubyTextState.Rejected

    private fun asNoAnnotation(r: RubyTextState) = r as RubyTextState.NoAnnotation

    /** 取条目快照（起始字位、基字数、注音串），供幂等与确定序断言逐字段对账。 */
    private fun snapshotOf(result: RubyTextState): List<EntrySnapshot> = when (result) {
        is RubyTextState.Annotated -> result.entries.map {
            EntrySnapshot(it.startCodePoint, it.baseCount, it.ruby)
        }
        is RubyTextState.NoAnnotation -> emptyList()
        is RubyTextState.Rejected -> emptyList()
    }

    private data class EntrySnapshot(
        val start: Int,
        val baseCount: Int,
        val ruby: String,
    )

    @Test
    fun `单条注音落 Annotated 并回报覆盖字数与条目数`() {
        // 红点：单条被误判拒绝，或条目数 / 覆盖字数算成 0，状态名与字段断言红。
        val result = planner.plan("晋献公", listOf(RubyTextEntry(0, 1, "jin")))
        assertEquals("Annotated", stateName(result))
        val annotated = asAnnotated(result)
        assertEquals(1, annotated.entryCount)
        assertEquals(1, annotated.coveredCodePoints)
        assertEquals(0, annotated.entries.first().startCodePoint)
        assertEquals(1, annotated.entries.first().baseCount)
        assertEquals("jin", annotated.entries.first().ruby)
    }

    @Test
    fun `两条不重叠注音都落 Annotated`() {
        // 红点：第二条合法条目被误拒，或覆盖字数未累加，字段断言红。
        val result = planner.plan(
            "晋献公伐虢",
            listOf(
                RubyTextEntry(0, 1, "jin"),
                RubyTextEntry(3, 1, "guo"),
            ),
        )
        assertEquals("Annotated", stateName(result))
        val annotated = asAnnotated(result)
        assertEquals(2, annotated.entryCount)
        assertEquals(2, annotated.coveredCodePoints)
    }

    @Test
    fun `两条同起点重叠拒绝并列出重叠对`() {
        // 红点：重叠被静默合并 / 丢弃，或重叠对表为空，原因枚举与对表断言红。
        val first = RubyTextEntry(0, 2, "jin")
        val second = RubyTextEntry(0, 1, "xian")
        val result = planner.plan("晋国", listOf(first, second))
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(RubyRejectReason.ENTRY_OVERLAP, rejected.reason)
        assertEquals(1, rejected.overlaps.size)
        val pair = rejected.overlaps.first()
        assertEquals(first, pair.first)
        assertEquals(second, pair.second)
    }

    @Test
    fun `相邻衔接区间不算重叠`() {
        // 红点：首尾相接 [0,1) 与 [1,2) 被误判相交，状态名断言红。
        val result = planner.plan(
            "晋国",
            listOf(
                RubyTextEntry(1, 1, "guo"),
                RubyTextEntry(0, 1, "jin"),
            ),
        )
        assertEquals("Annotated", stateName(result))
        val annotated = asAnnotated(result)
        assertEquals(2, annotated.entryCount)
        assertEquals(2, annotated.coveredCodePoints)
    }

    @Test
    fun `半重叠区间拒绝并列出相交对`() {
        // 红点：前一条压住后一条首字未判相交，重叠对表断言红。
        val result = planner.plan(
            "晋献公",
            listOf(
                RubyTextEntry(0, 2, "jin"),
                RubyTextEntry(1, 2, "xian"),
            ),
        )
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(RubyRejectReason.ENTRY_OVERLAP, rejected.reason)
        assertEquals(1, rejected.overlaps.size)
        assertEquals(0, rejected.overlaps.first().first.startCodePoint)
        assertEquals(1, rejected.overlaps.first().second.startCodePoint)
    }

    @Test
    fun `基字数为 0 拒绝`() {
        // 红点：零基字条目被放行，原因枚举断言红。
        val result = planner.plan("晋", listOf(RubyTextEntry(0, 0, "jin")))
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(RubyRejectReason.BASE_COUNT_ZERO, rejected.reason)
        assertTrue(rejected.detail.contains("基字数 0"))
    }

    @Test
    fun `基字数为负拒绝`() {
        // 红点：负基字数条目被放行，原因枚举断言红。
        val result = planner.plan("晋", listOf(RubyTextEntry(0, -1, "jin")))
        assertEquals("Rejected", stateName(result))
        assertEquals(RubyRejectReason.BASE_COUNT_ZERO, asRejected(result).reason)
    }

    @Test
    fun `起始为负越界拒绝`() {
        // 红点：负起点被放行，原因枚举断言红。
        val result = planner.plan("晋", listOf(RubyTextEntry(-1, 1, "jin")))
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(RubyRejectReason.START_OUT_OF_RANGE, rejected.reason)
        assertTrue(rejected.detail.contains("区间外"))
    }

    @Test
    fun `末尾越界拒绝：起点加基字数超过码点总长`() {
        // 红点：右端越界被放行，原因枚举断言红。
        val result = planner.plan("晋", listOf(RubyTextEntry(0, 2, "jin")))
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(RubyRejectReason.START_OUT_OF_RANGE, rejected.reason)
        assertTrue(rejected.detail.contains("[0, 2)"))
    }

    @Test
    fun `注音空串拒绝`() {
        // 红点：空注音被放行，原因枚举断言红。
        val result = planner.plan("晋", listOf(RubyTextEntry(0, 1, "")))
        assertEquals("Rejected", stateName(result))
        assertEquals(RubyRejectReason.RUBY_EMPTY, asRejected(result).reason)
    }

    @Test
    fun `注音全空白拒绝`() {
        // 红点：纯空格注音被放行，原因枚举断言红。
        val result = planner.plan("晋", listOf(RubyTextEntry(0, 1, "   ")))
        assertEquals("Rejected", stateName(result))
        assertEquals(RubyRejectReason.RUBY_EMPTY, asRejected(result).reason)
    }

    @Test
    fun `注音超长拒绝并带长度细节`() {
        // 红点：超长注音被截断放行，或长度细节未带出，原因枚举与细节断言红。
        val ruby = "a".repeat(RubyTextPlanner.MAX_RUBY_LENGTH + 1)
        val result = planner.plan("晋", listOf(RubyTextEntry(0, 1, ruby)))
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(RubyRejectReason.RUBY_OVERLONG, rejected.reason)
        assertTrue(rejected.detail.contains(RubyTextPlanner.MAX_RUBY_LENGTH.toString()))
    }

    @Test
    fun `条目数超上限拒绝`() {
        // 红点：超上限条目集被放行，原因枚举与条目数断言红。
        val entries = (0..RubyTextPlanner.MAX_ENTRY_COUNT).map {
            RubyTextEntry(it, 1, "a")
        }
        val text = "字".repeat(RubyTextPlanner.MAX_ENTRY_COUNT + 1)
        val result = planner.plan(text, entries)
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(RubyRejectReason.ENTRY_LIMIT_EXCEEDED, rejected.reason)
        assertTrue(rejected.detail.contains((RubyTextPlanner.MAX_ENTRY_COUNT + 1).toString()))
    }

    @Test
    fun `空请求表落无标注态`() {
        // 红点：空表被当成已标注或拒绝，状态名断言红。
        val result = planner.plan("晋国", emptyList())
        assertEquals("NoAnnotation", stateName(result))
        assertEquals("晋国", asNoAnnotation(result).text)
    }

    @Test
    fun `乱序输入按起始字位升序稳定输出`() {
        // 红点：输出保持输入乱序，或同起点先后被打乱，快照序列断言红。
        val result = planner.plan(
            "晋献公伐虢",
            listOf(
                RubyTextEntry(3, 1, "fa"),
                RubyTextEntry(0, 1, "jin"),
                RubyTextEntry(1, 1, "xian"),
            ),
        )
        assertEquals("Annotated", stateName(result))
        assertEquals(
            listOf(0, 1, 3),
            asAnnotated(result).entries.map { it.startCodePoint },
        )
    }

    @Test
    fun `两次规划结果逐字段一致（幂等）`() {
        // 红点：同输入两次调用快照不一致，幂等断言红。
        val requests = listOf(
            RubyTextEntry(2, 1, "guo"),
            RubyTextEntry(0, 1, "jin"),
        )
        val first = planner.plan("晋献公虢", requests)
        val second = planner.plan("晋献公虢", requests)
        assertEquals(snapshotOf(first), snapshotOf(second))
        assertEquals(asAnnotated(first).coveredCodePoints, asAnnotated(second).coveredCodePoints)
    }

    @Test
    fun `中文基字覆盖字数按码点累加`() {
        // 红点：多基字条目覆盖字数漏计，覆盖数字段断言红。
        val result = planner.plan(
            "晋文公",
            listOf(RubyTextEntry(0, 3, "jinwen")),
        )
        assertEquals("Annotated", stateName(result))
        val annotated = asAnnotated(result)
        assertEquals(1, annotated.entryCount)
        assertEquals(3, annotated.coveredCodePoints)
    }

    @Test
    fun `含代理对字符的字位按码点计`() {
        // 红点：emoji 被按 UTF-16 码元拆成两位，导致后续字位错位，起点与覆盖断言红。
        val result = planner.plan("a😀b", listOf(RubyTextEntry(1, 1, "face")))
        assertEquals("Annotated", stateName(result))
        val annotated = asAnnotated(result)
        assertEquals(1, annotated.entries.first().startCodePoint)
        assertEquals(1, annotated.coveredCodePoints)
    }

    @Test
    fun `代理对场景末尾越界按码点总长判`() {
        // 红点：按码元长度越界判定，代理对后半被误判合法，原因枚举断言红。
        val result = planner.plan("a😀b", listOf(RubyTextEntry(2, 2, "x")))
        assertEquals("Rejected", stateName(result))
        assertEquals(RubyRejectReason.START_OUT_OF_RANGE, asRejected(result).reason)
    }

    @Test
    fun `大样本不重叠抽样条目数与覆盖守恒`() {
        // 红点：批量合法条目被误拒，或覆盖字数不等于条目基字数之和，计数断言红。
        val text = "字".repeat(80)
        val entries = (0 until 40).map { RubyTextEntry(it * 2, 1, "zi") }
        val result = planner.plan(text, entries)
        assertEquals("Annotated", stateName(result))
        val annotated = asAnnotated(result)
        assertEquals(40, annotated.entryCount)
        assertEquals(40, annotated.coveredCodePoints)
        assertEquals((0 until 40).map { it * 2 }, annotated.entries.map { it.startCodePoint })
    }

    @Test
    fun `确定序：重叠对按输入先后记录不依赖哈希序`() {
        // 红点：重叠对先后顺序随迭代序 / 哈希序漂移，对表首字段断言红。
        val a = RubyTextEntry(2, 2, "a")
        val b = RubyTextEntry(0, 2, "b")
        val c = RubyTextEntry(1, 2, "c")
        val result = planner.plan("晋献公伐", listOf(a, b, c))
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(RubyRejectReason.ENTRY_OVERLAP, rejected.reason)
        val pairs = rejected.overlaps.map { it.first.startCodePoint to it.second.startCodePoint }
        assertEquals(listOf(2 to 1, 0 to 1), pairs)
    }
}
