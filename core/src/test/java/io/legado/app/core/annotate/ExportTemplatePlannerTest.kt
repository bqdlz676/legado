package io.legado.app.core.annotate

import io.legado.app.core.annotate.ExportTemplateState.ExportField
import io.legado.app.core.annotate.ExportTemplateState.ExportTemplate
import io.legado.app.core.annotate.ExportTemplateState.FIELD_BOOK_TITLE
import io.legado.app.core.annotate.ExportTemplateState.FIELD_CHAPTER_TITLE
import io.legado.app.core.annotate.ExportTemplateState.FIELD_EXCERPT
import io.legado.app.core.annotate.ExportTemplateState.FIELD_NOTE
import io.legado.app.core.annotate.ExportTemplateState.FIELD_REPLIES
import io.legado.app.core.annotate.ExportTemplateState.FIELD_TAGS
import io.legado.app.core.annotate.ExportTemplateState.FIELD_TIMESTAMP
import io.legado.app.core.annotate.ExportTemplateState.MAX_FIELD_COUNT
import io.legado.app.core.annotate.ExportTemplateState.MAX_FIELD_NAME_LENGTH
import io.legado.app.core.annotate.ExportTemplateState.RejectReason
import io.legado.app.core.annotate.ExportTemplateState.TemplateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ExportTemplatePlanner] 导出模板裁剪规划单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：三档模板裁剪、必填缺项逐条列出、重复 / 空集 / 未知模板 / 超上限 /
 * 字段名超长分别落拒绝态、输出按模板序稳定、空值保留、同输入幂等确定；每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class ExportTemplatePlannerTest {

    /** 夹具快捷构造字段；默认值 "v"，需要空值时显式传 null / 空白串。 */
    private fun field(name: String, value: String? = "v"): ExportField = ExportField(name, value)

    /** 取已裁剪结果；非已裁剪态直接判红。 */
    private fun pruned(state: TemplateState): TemplateState.Pruned = when (state) {
        is TemplateState.Pruned -> state
        else -> error("期望已裁剪态，实际 $state")
    }

    /** 取拒绝结果；非拒绝态直接判红。 */
    private fun rejected(state: TemplateState): TemplateState.Rejected = when (state) {
        is TemplateState.Rejected -> state
        else -> error("期望拒绝态，实际 $state")
    }

    @Test
    fun `纯文本模板裁剪通过并携带模板与字段数`() {
        // 红点：纯文本档被拒、或模板 / 字段数未随状态携带，状态类型与断言会红。
        val state = ExportTemplatePlanner.plan(
            "plain",
            listOf(field(FIELD_EXCERPT), field(FIELD_NOTE)),
        )
        val pruned = pruned(state)
        assertEquals(ExportTemplate.PlainText, pruned.template)
        assertEquals(2, pruned.fieldCount)
        assertEquals(listOf(FIELD_EXCERPT, FIELD_NOTE), pruned.fields.map { it.name })
    }

    @Test
    fun `卡片模板裁剪通过`() {
        // 红点：卡片档必填校验口径错位，或模板识别错到别档，模板枚举断言会红。
        val state = ExportTemplatePlanner.plan(
            "card",
            listOf(field(FIELD_BOOK_TITLE), field(FIELD_EXCERPT)),
        )
        val pruned = pruned(state)
        assertEquals(ExportTemplate.Card, pruned.template)
        assertEquals(2, pruned.fieldCount)
    }

    @Test
    fun `Markdown 模板裁剪通过并保留回复字段`() {
        // 红点：Markdown 档回复字段被模板序丢掉，或档识别错误，字段清单断言会红。
        val state = ExportTemplatePlanner.plan(
            "markdown",
            listOf(field(FIELD_EXCERPT), field(FIELD_BOOK_TITLE), field(FIELD_REPLIES)),
        )
        val pruned = pruned(state)
        assertEquals(ExportTemplate.Markdown, pruned.template)
        assertTrue(pruned.fields.any { it.name == FIELD_REPLIES })
    }

    @Test
    fun `缺必填摘录落必填缺失态并列出缺项`() {
        // 红点：缺必填被补默认值照常裁剪，或缺项漏报，状态类型 / 缺项清单断言会红。
        val state = ExportTemplatePlanner.plan("plain", listOf(field(FIELD_NOTE)))
        val missing = state as TemplateState.MissingRequired
        assertEquals(ExportTemplate.PlainText, missing.template)
        assertEquals(listOf(FIELD_EXCERPT), missing.missing)
    }

    @Test
    fun `卡片缺书名与摘录两项按必填序列出`() {
        // 红点：多缺项只报第一条、或缺项次序偏离模板必填序，缺项清单断言会红。
        val state = ExportTemplatePlanner.plan("card", listOf(field(FIELD_TAGS)))
        val missing = state as TemplateState.MissingRequired
        assertEquals(listOf(FIELD_BOOK_TITLE, FIELD_EXCERPT), missing.missing)
    }

    @Test
    fun `同名字段重复拒绝并点出重复名`() {
        // 红点：重复字段被静默去重照常裁剪，或拒绝清单漏报名，状态类型 / 触发名断言会红。
        val state = ExportTemplatePlanner.plan(
            "plain",
            listOf(field(FIELD_EXCERPT, "一"), field(FIELD_EXCERPT, "二")),
        )
        val rejected = rejected(state)
        assertEquals(RejectReason.DuplicateField, rejected.reason)
        assertEquals(FIELD_EXCERPT, rejected.offending)
        assertTrue(rejected.detail.contains(FIELD_EXCERPT))
    }

    @Test
    fun `字段集为空拒绝`() {
        // 红点：空集被落已裁剪空态、或必填缺失态，状态类型 / 原因码断言会红。
        val state = ExportTemplatePlanner.plan("plain", emptyList())
        val rejected = rejected(state)
        assertEquals(RejectReason.EmptyFieldSet, rejected.reason)
    }

    @Test
    fun `未知模板键拒绝不猜默认档`() {
        // 红点：未知键被猜成纯文本照常裁剪，状态类型 / 触发键断言会红。
        val state = ExportTemplatePlanner.plan("pdf", listOf(field(FIELD_EXCERPT)))
        val rejected = rejected(state)
        assertEquals(RejectReason.UnknownTemplate, rejected.reason)
        assertEquals("pdf", rejected.offending)
    }

    @Test
    fun `空模板键落未知模板拒绝`() {
        // 红点：null 键被兜底成默认档，状态类型断言会红。
        val state = ExportTemplatePlanner.plan(null, listOf(field(FIELD_EXCERPT)))
        assertEquals(RejectReason.UnknownTemplate, rejected(state).reason)
    }

    @Test
    fun `字段数超上限拒绝并报出条数`() {
        // 红点：超限被静默裁尾照常裁剪，或拒绝漏报条数，原因码 / 文案断言会红。
        val fields = buildList {
            add(field(FIELD_EXCERPT))
            repeat(MAX_FIELD_COUNT) { add(field("extra-$it")) }
        }
        val state = ExportTemplatePlanner.plan("plain", fields)
        val rejected = rejected(state)
        assertEquals(RejectReason.FieldCountExceeded, rejected.reason)
        assertTrue(rejected.detail.contains(MAX_FIELD_COUNT.toString()))
    }

    @Test
    fun `输出字段按卡片模板默认序稳定排列`() {
        // 红点：输出回退输入原序或 hash 序，字段名次序断言会红。
        val state = ExportTemplatePlanner.plan(
            "card",
            listOf(
                field(FIELD_TIMESTAMP),
                field(FIELD_EXCERPT),
                field(FIELD_BOOK_TITLE),
                field(FIELD_NOTE),
                field(FIELD_CHAPTER_TITLE),
            ),
        )
        val names = pruned(state).fields.map { it.name }
        assertEquals(
            listOf(
                FIELD_BOOK_TITLE,
                FIELD_CHAPTER_TITLE,
                FIELD_EXCERPT,
                FIELD_NOTE,
                FIELD_TIMESTAMP,
            ),
            names,
        )
    }

    @Test
    fun `同输入两次规划结果幂等一致`() {
        // 红点：两次调用次序漂移或状态不一致，深比较断言会红。
        val fields = listOf(
            field(FIELD_EXCERPT, "引文"),
            field(FIELD_BOOK_TITLE, "左传"),
            field(FIELD_NOTE, "注"),
            field(FIELD_TAGS, "史"),
        )
        val first = ExportTemplatePlanner.plan("markdown", fields)
        val second = ExportTemplatePlanner.plan("markdown", fields)
        assertEquals(pruned(first).fields.map { it.name to it.value },
            pruned(second).fields.map { it.name to it.value })
    }

    @Test
    fun `单字段请求裁剪通过`() {
        // 红点：单字段被拆缺必填、或字段丢失，字段数断言会红。
        val state = ExportTemplatePlanner.plan("plain", listOf(field(FIELD_EXCERPT)))
        val pruned = pruned(state)
        assertEquals(1, pruned.fieldCount)
        assertEquals(FIELD_EXCERPT, pruned.fields.single().name)
    }

    @Test
    fun `空值字段原样保留不丢弃`() {
        // 红点：null / 空白串字段被静默裁掉，保留字段清单断言会红。
        val state = ExportTemplatePlanner.plan(
            "plain",
            listOf(
                field(FIELD_EXCERPT, null),
                field(FIELD_NOTE, ""),
                field(FIELD_BOOK_TITLE, "   "),
            ),
        )
        val pruned = pruned(state)
        assertEquals(3, pruned.fieldCount)
        val note = pruned.fields.first { it.name == FIELD_NOTE }
        assertEquals("", note.value)
        assertNull(pruned.fields.first { it.name == FIELD_EXCERPT }.value)
    }

    @Test
    fun `字段名超长拒绝并点出超长名`() {
        // 红点：超长名被截断后照常通过，或拒绝不带触发名，原因码 / 触发名断言会红。
        val longName = "x".repeat(MAX_FIELD_NAME_LENGTH + 1)
        val state = ExportTemplatePlanner.plan(
            "plain",
            listOf(field(FIELD_EXCERPT), field(longName)),
        )
        val rejected = rejected(state)
        assertEquals(RejectReason.FieldNameTooLong, rejected.reason)
        assertEquals(longName, rejected.offending)
    }

    @Test
    fun `上限内大样本抽样通过且字段数一致`() {
        // 红点：边界内样本被误拒，或字段数对不上入参条数，字段数 / 抽样名断言会红。
        val fields = buildList {
            add(field(FIELD_EXCERPT))
            repeat(MAX_FIELD_COUNT - 1) { add(field("sample-$it")) }
        }
        val state = ExportTemplatePlanner.plan("plain", fields)
        val pruned = pruned(state)
        assertEquals(MAX_FIELD_COUNT, pruned.fieldCount)
        assertTrue(pruned.fields.any { it.name == "sample-0" })
        assertTrue(pruned.fields.any { it.name == "sample-${MAX_FIELD_COUNT - 2}" })
    }

    @Test
    fun `反转输入顺序输出确定不漂移`() {
        // 红点：稳定排序失效，反转输入原序后字段次序不同，次序断言会红。
        val fields = listOf(
            field(FIELD_EXCERPT),
            field(FIELD_BOOK_TITLE),
            field(FIELD_CHAPTER_TITLE),
            field(FIELD_NOTE),
            field(FIELD_TIMESTAMP),
        )
        val forward = ExportTemplatePlanner.plan("card", fields)
        val reversed = ExportTemplatePlanner.plan("card", fields.reversed())
        assertEquals(
            pruned(forward).fields.map { it.name },
            pruned(reversed).fields.map { it.name },
        )
    }

    @Test
    fun `中文与缩写模板别名命中对应档`() {
        // 红点：别名映射漏挂，中文 / 缩写键落未知模板拒绝，模板枚举断言会红。
        val plain = ExportTemplatePlanner.plan("纯文本", listOf(field(FIELD_EXCERPT)))
        val card = ExportTemplatePlanner.plan("卡片", listOf(field(FIELD_BOOK_TITLE), field(FIELD_EXCERPT)))
        val markdown = ExportTemplatePlanner.plan("md", listOf(field(FIELD_EXCERPT), field(FIELD_BOOK_TITLE)))
        assertEquals(ExportTemplate.PlainText, pruned(plain).template)
        assertEquals(ExportTemplate.Card, pruned(card).template)
        assertEquals(ExportTemplate.Markdown, pruned(markdown).template)
    }

    @Test
    fun `模板外字段附在模板序后按名字典序`() {
        // 红点：模板外字段混入模板序、或按 hash 序 / 输入序排列，尾部次序断言会红。
        val state = ExportTemplatePlanner.plan(
            "card",
            listOf(
                field("zeta-extra"),
                field(FIELD_BOOK_TITLE),
                field("alpha-extra"),
                field(FIELD_EXCERPT),
            ),
        )
        val names = pruned(state).fields.map { it.name }
        assertEquals(FIELD_BOOK_TITLE, names.first())
        assertEquals(FIELD_EXCERPT, names[1])
        assertEquals(listOf("alpha-extra", "zeta-extra"), names.drop(2))
    }

    @Test
    fun `Markdown 缺书名落必填缺失态`() {
        // 红点：Markdown 档必填表漏挂书名，缺书名被照常裁剪，状态类型断言会红。
        val state = ExportTemplatePlanner.plan("markdown", listOf(field(FIELD_EXCERPT)))
        val missing = state as TemplateState.MissingRequired
        assertEquals(listOf(FIELD_BOOK_TITLE), missing.missing)
    }
}
