package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LigatureFoldMapper] 单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/LigatureFoldMapper.kt`）：
 * 连字展开为基本字母串；特殊字形与 ASCII 大写按注册表折叠；未命中字原样保留并计保留数；
 * 不可逆折叠逐条标注依据；空输入 / 超上限 / 表超上限 / 键非单字符 / 值空 / 同键多值
 * 歧义拒绝；记录与事件按扫描序；单遍折叠幂等。断言同时绑状态名、成品文本与计数 / 记录
 * 字段，禁 `assertTrue(true)`、禁只断状态不断文本。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class LigatureFoldMapperTest {

    private val mapper = LigatureFoldMapper

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: LigatureFoldState): String = when (result) {
        is LigatureFoldState.Normalized -> "Normalized"
        is LigatureFoldState.Unchanged -> "Unchanged"
        is LigatureFoldState.Rejected -> "Rejected"
    }

    /** 从成品结论里取 Normalized 分支；红点：边界态走错分支时这里直接抛 ClassCastException。 */
    private fun asNormalized(result: LigatureFoldState): LigatureFoldState.Normalized =
        result as LigatureFoldState.Normalized

    /** 从无变化结论里取 Unchanged 分支；红点：该落无变化态却落成品 / 拒绝时抛 ClassCastException。 */
    private fun asUnchanged(result: LigatureFoldState): LigatureFoldState.Unchanged =
        result as LigatureFoldState.Unchanged

    /** 从拒绝结论里取 Rejected 分支；红点：该落拒绝态却落成品 / 无变化时抛 ClassCastException。 */
    private fun asRejected(result: LigatureFoldState): LigatureFoldState.Rejected =
        result as LigatureFoldState.Rejected

    @Test
    fun `输入为空落拒绝态 EMPTY_INPUT`() {
        // 红点：空串落无变化态或抛异常，本用例红。
        val result = mapper.fold("")
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(FoldRejectReason.EMPTY_INPUT, rejected.reason)
        assertTrue(rejected.detail.contains("空串"))
    }

    @Test
    fun `输入超上限落拒绝态 OVERLONG_INPUT 不截断`() {
        // 红点：超长输入被截断继续折叠，或拒绝态不带原文，本用例红。
        val raw = "字".repeat(LigatureFoldLimits.MAX_INPUT_LENGTH + 1)
        val result = mapper.fold(raw)
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(FoldRejectReason.OVERLONG_INPUT, rejected.reason)
        assertEquals(raw, rejected.text)
    }

    @Test
    fun `非映射字符原样透传并计入保留数`() {
        // 红点：未命中字被吞掉 / 被替换，或保留计数漏计，本用例红。
        val result = mapper.fold("中A")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("中a", normalized.text)
        assertEquals(1, normalized.mappedCount)
        assertEquals(1, normalized.retainedCount)
    }

    @Test
    fun `拉丁连字 fi 展开为基本字母串`() {
        // 红点：注册表漏命中 ﬁ，或展开结果写反，本用例红。
        val result = mapper.fold("ﬁ")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("fi", normalized.text)
        assertEquals(1, normalized.mappedCount)
    }

    @Test
    fun `连续连字逐位展开并按扫描序留痕`() {
        // 红点：连续连字只展开首位、扫描序错位，本用例红。
        val result = mapper.fold("ﬁﬂ")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("fifl", normalized.text)
        assertEquals(2, normalized.records.size)
        assertEquals(0, normalized.records[0].startIndex)
        assertEquals(1, normalized.records[1].startIndex)
        assertEquals("ﬁ", normalized.records[0].original)
        assertEquals("ﬂ", normalized.records[1].original)
    }

    @Test
    fun `三字母连字 ffi 展开为三字母串`() {
        // 红点：ﬃ 被拆成 ﬀ + i 或漏展，成品串对不上，本用例红。
        val result = mapper.fold("ﬃ")
        assertEquals("Normalized", stateName(result))
        assertEquals("ffi", asNormalized(result).text)
    }

    @Test
    fun `德语 sharp s 折叠为 ss 并标注不可逆与依据`() {
        // 红点：ß 未折叠，或不可逆标注 / 依据说明缺失，本用例红。
        val result = mapper.fold("ß")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("ss", normalized.text)
        val record = normalized.records.single()
        assertTrue(record.irreversible)
        assertTrue(record.reason.contains("ss"))
        assertEquals(1, normalized.irreversibleCount)
    }

    @Test
    fun `大写尖 S 折叠为 ss`() {
        // 红点：ẞ 漏收注册表，本用例红。
        val result = mapper.fold("ẞ")
        assertEquals("Normalized", stateName(result))
        assertEquals("ss", asNormalized(result).text)
    }

    @Test
    fun `ASCII 大写字母折叠为小写`() {
        // 红点：大写未折叠，或按区域性规则误转，本用例红。
        val result = mapper.fold("ABC")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("abc", normalized.text)
        assertEquals(3, normalized.mappedCount)
    }

    @Test
    fun `混合输入折叠与保留共存`() {
        // 红点：混合串中保留字被折叠，或命中 / 保留计数错位，本用例红。
        val result = mapper.fold("ﬁß中")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("fiss中", normalized.text)
        assertEquals(2, normalized.mappedCount)
        assertEquals(1, normalized.retainedCount)
    }

    @Test
    fun `全未命中落无变化态成品原样带回`() {
        // 红点：无命中却落 Normalized，或成品被改动，本用例红。
        val result = mapper.fold("你好，世界")
        assertEquals("Unchanged", stateName(result))
        val unchanged = asUnchanged(result)
        assertEquals("你好，世界", unchanged.text)
        assertEquals(5, unchanged.records.size)
        assertTrue(unchanged.records.all { !it.irreversible })
    }

    @Test
    fun `自定义条目命中折叠并入注册表口径`() {
        // 红点：注入条目未被查表命中，或折叠结果写错，本用例红。
        val custom = listOf("㐀" to "qq")
        val result = mapper.fold("㐀", custom)
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("qq", normalized.text)
        assertEquals(1, normalized.mappedCount)
    }

    @Test
    fun `映射表条目超上限落 TABLE_TOO_LARGE 不静默裁条`() {
        // 红点：大表被裁条收录或落成品，本用例红。
        val oversized = List(LigatureFoldLimits.MAX_TABLE_ENTRIES + 1) { "k$it" to "x" }
        val result = mapper.fold("A", oversized)
        assertEquals("Rejected", stateName(result))
        assertEquals(FoldRejectReason.TABLE_TOO_LARGE, asRejected(result).reason)
    }

    @Test
    fun `映射键非单字符落 KEY_NOT_SINGLE_CHAR`() {
        // 红点：多字符键被截成首字收录，本用例红。
        val badKey = listOf("ab" to "x")
        val result = mapper.fold("A", badKey)
        assertEquals("Rejected", stateName(result))
        assertEquals(FoldRejectReason.KEY_NOT_SINGLE_CHAR, asRejected(result).reason)
    }

    @Test
    fun `映射值为空落 VALUE_EMPTY`() {
        // 红点：空值被当成「删除该字符」静默放行，本用例红。
        val badValue = listOf("字" to "")
        val result = mapper.fold("A", badValue)
        assertEquals("Rejected", stateName(result))
        assertEquals(FoldRejectReason.VALUE_EMPTY, asRejected(result).reason)
    }

    @Test
    fun `同键多值歧义落 AMBIGUOUS_KEY 不猜选`() {
        // 红点：歧义被静默取首个值或落成品，本用例红。
        val ambiguous = listOf("字" to "x", "字" to "y")
        val result = mapper.fold("A", ambiguous)
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(FoldRejectReason.AMBIGUOUS_KEY, rejected.reason)
        assertTrue(rejected.detail.contains("同键"))
    }

    @Test
    fun `不可逆计数等于标注不可逆的命中条数`() {
        // 红点：irreversibleCount 漏计或多计，本用例红。
        val result = mapper.fold("ßﬁ")
        val normalized = asNormalized(result)
        assertEquals("ssfi", normalized.text)
        assertEquals(2, normalized.mappedCount)
        assertEquals(2, normalized.irreversibleCount)
        assertTrue(normalized.records.all { it.irreversible })
    }

    @Test
    fun `事件轨迹按扫描序先命中后保留`() {
        // 红点：事件序错位、保留事件被误记为命中，本用例红。
        val result = mapper.fold("A中")
        val normalized = asNormalized(result)
        assertEquals(2, normalized.events.size)
        assertTrue(normalized.events[0] is FoldEvent.Mapped)
        assertTrue(normalized.events[1] is FoldEvent.Retained)
        assertEquals("A", (normalized.events[0] as FoldEvent.Mapped).record.original)
        assertEquals("中", (normalized.events[1] as FoldEvent.Retained).record.original)
    }

    @Test
    fun `折叠成品再跑一次结果保持不变幂等`() {
        // 红点：成品中的基本字母被二次回扫替换，本用例红。
        val first = asNormalized(mapper.fold("ﬁß ABC"))
        val second = mapper.fold(first.text)
        assertEquals("Unchanged", stateName(second))
        assertEquals(first.text, asUnchanged(second).text)
        assertEquals("fiss abc", first.text)
    }

    @Test
    fun `CJK 字符不被折叠原样保留`() {
        // 红点：CJK 字被近形猜测折叠或吞掉，本用例红。
        val result = mapper.fold("落文")
        assertEquals("Unchanged", stateName(result))
        assertEquals("落文", asUnchanged(result).text)
    }
}
