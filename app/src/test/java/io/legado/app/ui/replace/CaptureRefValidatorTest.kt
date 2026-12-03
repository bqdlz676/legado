package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CaptureRefValidator] 与 [CaptureRefState] 捕获组引用静态校验状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：单引用合法 / 多引用合法 / 花括号写法 / 序号等于组数边界 / 序号越界 / 多越界列出 / 引用数为 0 拒绝 /
 * 序号为 0 拒绝 / 序号非数字拒绝 / 捕获组数 0 拒绝 / 模板空拒绝 / 模板超长拒绝 / 引用数超上限拒绝 /
 * 普通文本含美元符号不误判 / 幂等 / 确定序；另补负组数 / 组数超上限 / 未闭合花括号 / 空花括号 / 混合写法 /
 * 重复引用留痕 / 重置基线 / 越界态不静默。每个 sealed 分支与每条拒绝原因码至少一条断言。
 * 本件不跑编译，红绿只认云端 CI；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class CaptureRefValidatorTest {

    private fun validate(template: String, groupCount: Int): CaptureRefState =
        CaptureRefValidator.validate(template, groupCount)

    @Test
    fun `single valid reference reaches validated`() {
        val state = validate("$1", groupCount = 1)

        assertTrue(state is CaptureRefState.Validated)
        val validated = state as CaptureRefState.Validated
        assertEquals(1, validated.refCount)
        assertEquals(1, validated.maxRefGroup)
        val ref = validated.refs.single()
        assertEquals(1, ref.group)
        assertEquals(0, ref.start)
        assertEquals(2, ref.end)
        assertEquals(RefForm.DOLLAR_N, ref.form)
    }

    @Test
    fun `multiple valid references preserve encounter order`() {
        val state = validate("$1-$2", groupCount = 2)

        assertTrue(state is CaptureRefState.Validated)
        val validated = state as CaptureRefState.Validated
        assertEquals(2, validated.refCount)
        assertEquals(2, validated.maxRefGroup)
        assertEquals(listOf(1, 2), validated.refs.map { it.group })
    }

    @Test
    fun `brace form reference is accepted with bracket span`() {
        val state = validate("前缀 \${1} 后缀", groupCount = 1)

        assertTrue(state is CaptureRefState.Validated)
        val ref = (state as CaptureRefState.Validated).refs.single()
        assertEquals(1, ref.group)
        assertEquals(3, ref.start)
        assertEquals(7, ref.end)
        assertEquals(RefForm.BRACE_N, ref.form)
    }

    @Test
    fun `group number equal to count is legal boundary`() {
        val state = validate("$2", groupCount = 2)

        assertTrue(state is CaptureRefState.Validated)
        val validated = state as CaptureRefState.Validated
        assertEquals(2, validated.maxRefGroup)
        assertEquals(2, validated.refs.single().group)
    }

    @Test
    fun `single reference out of range reaches out of range state`() {
        val state = validate("$3", groupCount = 2)

        assertTrue(state is CaptureRefState.OutOfRange)
        val outOfRange = state as CaptureRefState.OutOfRange
        assertEquals(2, outOfRange.groupCount)
        assertEquals(3, outOfRange.maxRefGroup)
        assertEquals(listOf(3), outOfRange.outOfRange.map { it.group })
        assertTrue(outOfRange.reason.isNotBlank())
    }

    @Test
    fun `multiple out of range references are all listed`() {
        val state = validate("$1 $3 $2 $4", groupCount = 2)

        assertTrue(state is CaptureRefState.OutOfRange)
        val outOfRange = state as CaptureRefState.OutOfRange
        assertEquals(listOf(3, 4), outOfRange.outOfRange.map { it.group })
        assertEquals(4, outOfRange.maxRefGroup)
        assertEquals(2, outOfRange.groupCount)
    }

    @Test
    fun `template without any reference is rejected`() {
        val state = validate("纯文本模板没有引用", groupCount = 1)

        assertTrue(state is CaptureRefState.Rejected)
        val rejected = state as CaptureRefState.Rejected
        assertEquals(CaptureRejectReason.NO_REFERENCES, rejected.reason)
        assertEquals(0, rejected.receivedCount)
        assertEquals(CaptureRefLimits.MAX_REFERENCES, rejected.limit)
    }

    @Test
    fun `zero group number is rejected`() {
        val state = validate("$0", groupCount = 1)

        assertTrue(state is CaptureRefState.Rejected)
        val rejected = state as CaptureRefState.Rejected
        assertEquals(CaptureRejectReason.ZERO_GROUP, rejected.reason)
        assertTrue(rejected.message.contains("0"))
    }

    @Test
    fun `non digit group inside braces is rejected`() {
        val state = validate("\${abc}", groupCount = 1)

        assertTrue(state is CaptureRefState.Rejected)
        val rejected = state as CaptureRefState.Rejected
        assertEquals(CaptureRejectReason.NON_DIGIT_GROUP, rejected.reason)
        assertTrue(rejected.message.contains("abc"))
    }

    @Test
    fun `zero group count is rejected`() {
        val state = validate("$1", groupCount = 0)

        assertTrue(state is CaptureRefState.Rejected)
        val rejected = state as CaptureRefState.Rejected
        assertEquals(CaptureRejectReason.GROUP_COUNT_NON_POSITIVE, rejected.reason)
        assertEquals(0, rejected.receivedCount)
    }

    @Test
    fun `empty template is rejected`() {
        val state = validate("", groupCount = 1)

        assertTrue(state is CaptureRefState.Rejected)
        val rejected = state as CaptureRefState.Rejected
        assertEquals(CaptureRejectReason.EMPTY_TEMPLATE, rejected.reason)
        assertEquals(0, rejected.receivedCount)
    }

    @Test
    fun `blank only template is rejected as empty`() {
        val state = validate("   \t  ", groupCount = 1)

        assertTrue(state is CaptureRefState.Rejected)
        assertEquals(CaptureRejectReason.EMPTY_TEMPLATE, (state as CaptureRefState.Rejected).reason)
    }

    @Test
    fun `template over length limit is rejected`() {
        val longTemplate = "a".repeat(CaptureRefLimits.MAX_TEMPLATE_LENGTH + 1)
        val state = validate(longTemplate, groupCount = 1)

        assertTrue(state is CaptureRefState.Rejected)
        val rejected = state as CaptureRefState.Rejected
        assertEquals(CaptureRejectReason.TEMPLATE_TOO_LONG, rejected.reason)
        assertEquals(CaptureRefLimits.MAX_TEMPLATE_LENGTH + 1, rejected.receivedCount)
        assertEquals(CaptureRefLimits.MAX_TEMPLATE_LENGTH, rejected.limit)
    }

    @Test
    fun `reference count over limit is rejected`() {
        val refs = List(CaptureRefLimits.MAX_REFERENCES + 1) { "$1" }
        val state = validate(refs.joinToString("-"), groupCount = 1)

        assertTrue(state is CaptureRefState.Rejected)
        val rejected = state as CaptureRefState.Rejected
        assertEquals(CaptureRejectReason.REF_COUNT_OVER_LIMIT, rejected.reason)
        assertEquals(CaptureRefLimits.MAX_REFERENCES + 1, rejected.receivedCount)
        assertEquals(CaptureRefLimits.MAX_REFERENCES, rejected.limit)
    }

    @Test
    fun `stray dollar signs in plain text are not misjudged as references`() {
        val state = validate("售价 \$ 元，剩余 \$\$x，结尾 \$", groupCount = 1)

        assertTrue(state is CaptureRefState.Rejected)
        val rejected = state as CaptureRefState.Rejected
        assertEquals(CaptureRejectReason.NO_REFERENCES, rejected.reason)
        assertTrue(rejected.message.isNotBlank())
    }

    @Test
    fun `validation is idempotent for the same input`() {
        val template = "$1 与 \${2} 混排，再引 $1"
        val first = validate(template, groupCount = 2)
        val second = validate(template, groupCount = 2)

        assertEquals(first, second)
    }

    @Test
    fun `reference list follows deterministic encounter order`() {
        val state = validate("$2 $1 \${2}", groupCount = 2)

        assertTrue(state is CaptureRefState.Validated)
        val refs = (state as CaptureRefState.Validated).refs
        assertEquals(listOf(2, 1, 2), refs.map { it.group })
        assertEquals(listOf(RefForm.DOLLAR_N, RefForm.DOLLAR_N, RefForm.BRACE_N), refs.map { it.form })
    }

    @Test
    fun `mixed dollar and brace forms are both accepted`() {
        val state = validate("$1 与 \${2}", groupCount = 2)

        assertTrue(state is CaptureRefState.Validated)
        val validated = state as CaptureRefState.Validated
        assertEquals(2, validated.refCount)
        assertEquals(listOf(RefForm.DOLLAR_N, RefForm.BRACE_N), validated.refs.map { it.form })
    }

    @Test
    fun `negative group count is rejected as non positive`() {
        val state = validate("$1", groupCount = -1)

        assertTrue(state is CaptureRefState.Rejected)
        val rejected = state as CaptureRefState.Rejected
        assertEquals(CaptureRejectReason.GROUP_COUNT_NON_POSITIVE, rejected.reason)
        assertEquals(-1, rejected.receivedCount)
    }

    @Test
    fun `group count over limit is rejected`() {
        val state = validate("$1", groupCount = CaptureRefLimits.MAX_GROUP_COUNT + 1)

        assertTrue(state is CaptureRefState.Rejected)
        val rejected = state as CaptureRefState.Rejected
        assertEquals(CaptureRejectReason.GROUP_COUNT_OVER_LIMIT, rejected.reason)
        assertEquals(CaptureRefLimits.MAX_GROUP_COUNT + 1, rejected.receivedCount)
        assertEquals(CaptureRefLimits.MAX_GROUP_COUNT, rejected.limit)
    }

    @Test
    fun `unclosed brace is rejected as non digit syntax`() {
        val state = validate("\${1 未闭合", groupCount = 1)

        assertTrue(state is CaptureRefState.Rejected)
        val rejected = state as CaptureRefState.Rejected
        assertEquals(CaptureRejectReason.NON_DIGIT_GROUP, rejected.reason)
        assertTrue(rejected.message.contains("}"))
    }

    @Test
    fun `empty brace content is rejected as non digit`() {
        val state = validate("\${}", groupCount = 1)

        assertTrue(state is CaptureRefState.Rejected)
        assertEquals(CaptureRejectReason.NON_DIGIT_GROUP, (state as CaptureRefState.Rejected).reason)
    }

    @Test
    fun `repeated reference is retained once per occurrence without dedup`() {
        val state = validate("$1-$1", groupCount = 1)

        assertTrue(state is CaptureRefState.Validated)
        val validated = state as CaptureRefState.Validated
        assertEquals(2, validated.refCount)
        assertEquals(listOf(1, 1), validated.refs.map { it.group })
    }

    @Test
    fun `reset event returns empty baseline rejected state`() {
        val busy = validate("$1", groupCount = 1)
        val state = CaptureRefValidator.reduce(busy, CaptureRefEvent.Reset)

        assertTrue(state is CaptureRefState.Rejected)
        assertEquals(CaptureRejectReason.EMPTY_TEMPLATE, (state as CaptureRefState.Rejected).reason)
    }

    @Test
    fun `ref submitted event goes through validator`() {
        val state = CaptureRefValidator.reduce(
            CaptureRefState.Rejected(CaptureRejectReason.EMPTY_TEMPLATE, "基线", 0, null),
            CaptureRefEvent.RefSubmitted("\${2}", groupCount = 2),
        )

        assertTrue(state is CaptureRefState.Validated)
        assertEquals(2, (state as CaptureRefState.Validated).maxRefGroup)
    }
}
