package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationVisibilityFilter
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.Invalid
import io.legado.app.core.annotate.AnnotationVisibilityState.InvalidReason
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.AllHidden
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.PartiallyHidden
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibleAnnotation
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityAction
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityRule
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationVisibilityFilter] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [AnnotationVisibilityFilter] / [AnnotationVisibilityState]
 * 既有公开入口的既有分支行为逐条钉死：每条断言注释标注被 pin 的源码文件与行号；条件数上限沿用源码
 * 当前取值，源码常量无注释处写「沿用既有实现，不新增口径」。既有 [AnnotationVisibilityFilterTest]
 * 已覆盖三键屏蔽、多条件叠加、空条件全可见、类型轴矛盾、超限、全屏蔽、幂等去重、放行覆盖屏蔽、
 * 三轴非法对象、条目脏数据失败态、等值上限放行等分支；本件只补章节 / 批注员轴矛盾、超限 offending
 * 留空、去重后判上限、空白标识失败原因、命中条件方向约束、常量冻结与幂等。
 *
 * 〔覆盖〕拒绝分支（同轴同对象双向矛盾）、边界值（去重后等值上限放行）、上限触顶（超限落 Invalid）、
 * 幂等（同输入两次结论一致）、冻结常量。
 */
class AnnotationVisibilityPinContractTest {

    /** 夹具快捷构造条目；默认类型 annotation、第 0 章、批注员「砚秋」。 */
    private fun annotation(
        id: String,
        typeCode: String = "annotation",
        chapterIndex: Int = 0,
        annotator: String = "砚秋",
    ): VisibleAnnotation = VisibleAnnotation(
        id = id,
        typeCode = typeCode,
        chapterIndex = chapterIndex,
        annotator = annotator,
    )

    // ---- 拒绝分支：同轴同对象双向矛盾 ----

    /** 章节轴同章既屏蔽又放行：落 Invalid(Contradiction)，不静默取一侧。 */
    @Test
    fun pin_chapterAxisContradiction_invalid() {
        // AnnotationVisibilityFilter.kt:123-137 同 subjectKey 下 Hide 与 Allow 并存 → Invalid(Contradiction)
        // AnnotationVisibilityFilter.kt:128 offending 记后出现的对向（Allow）条件
        val rules = listOf(
            VisibilityRule.ByChapter(VisibilityAction.Hide, 2),
            VisibilityRule.ByChapter(VisibilityAction.Allow, 2),
        )
        val state = AnnotationVisibilityFilter.filter(listOf(annotation("a1")), rules)
        val invalid = state as Invalid
        assertEquals(InvalidReason.Contradiction, invalid.reason)
        val offending = invalid.offending as VisibilityRule.ByChapter
        assertEquals(VisibilityAction.Allow, offending.action)
        assertEquals(2, offending.chapterIndex)
    }

    /** 批注员轴同人既屏蔽又放行：落 Invalid(Contradiction)，与类型 / 章节轴同闸。 */
    @Test
    fun pin_annotatorAxisContradiction_invalid() {
        // AnnotationVisibilityFilter.kt:123-137 批注员轴 subjectKey 同为 annotator:砚秋 → Contradiction
        val rules = listOf(
            VisibilityRule.ByAnnotator(VisibilityAction.Hide, "砚秋"),
            VisibilityRule.ByAnnotator(VisibilityAction.Allow, "砚秋"),
        )
        val state = AnnotationVisibilityFilter.filter(listOf(annotation("a1")), rules)
        val invalid = state as Invalid
        assertEquals(InvalidReason.Contradiction, invalid.reason)
        assertTrue(invalid.offending is VisibilityRule.ByAnnotator)
    }

    // ---- 上限触顶 ----

    /** 条件数超上限落 Invalid(OverLimit)；超限态无触发条件可指认，offending 为 null。 */
    @Test
    fun pin_overLimitOffendingIsNull() {
        // AnnotationVisibilityFilter.kt:49-55 去重后条件数 > MAX_RULE_COUNT → Invalid(OverLimit)
        // AnnotationVisibilityFilter.kt:53 offending = null（超限态不记单条条件）
        // AnnotationVisibilityState.kt:33 MAX_RULE_COUNT = 12（兜底取值，规格切片未载明）
        val rules = (0..AnnotationVisibilityState.MAX_RULE_COUNT).map { chapter ->
            VisibilityRule.ByChapter(VisibilityAction.Hide, chapter)
        }
        val state = AnnotationVisibilityFilter.filter(listOf(annotation("a1")), rules)
        val invalid = state as Invalid
        assertEquals(InvalidReason.OverLimit, invalid.reason)
        assertNull(invalid.offending)
    }

    /** 重复条件幂等去重后再判上限：原始条数超限、去重后等值上限放行，不重复计入上限。 */
    @Test
    fun pin_dedupeCollapsesDuplicates_withinLimitPasses() {
        // AnnotationVisibilityFilter.kt:93-102 同方向 + 同对象键重复条件只留首条
        // AnnotationVisibilityFilter.kt:49-55 上限按去重后条数判，等值 MAX_RULE_COUNT 不触发
        val distinct = (0 until AnnotationVisibilityState.MAX_RULE_COUNT).map { chapter ->
            VisibilityRule.ByChapter(VisibilityAction.Hide, chapter)
        }
        val rules = distinct + distinct.first()
        val state = AnnotationVisibilityFilter.filter(
            listOf(annotation("far", chapterIndex = 99, annotator = "松云")),
            rules,
        )
        val partial = state as PartiallyHidden
        assertEquals(AnnotationVisibilityState.MAX_RULE_COUNT, partial.rules.size)
        assertTrue(partial.hidden.isEmpty())
    }

    // ---- 条目失败分支 ----

    /** 条目标识空白：落 Failed，原因点出「标识为空」，不补默认身份照常过滤。 */
    @Test
    fun pin_blankEntryId_failedReason() {
        // AnnotationVisibilityFilter.kt:81-84 id.isBlank() → VisibilityState.Failed
        // AnnotationVisibilityFilter.kt:83 空白标识回显占位「空白」，原因含「标识为空」
        val state = AnnotationVisibilityFilter.filter(listOf(annotation("  ")), emptyList())
        val failed = state as VisibilityState.Failed
        assertTrue(failed.reason.contains("标识为空"))
    }

    // ---- 命中条件方向约束 ----

    /** 被屏蔽条目命中条件只记屏蔽方向；放行条件不记入 hidden 的 matchedRules。 */
    @Test
    fun pin_hiddenMatchedRulesContainOnlyHideActions() {
        // AnnotationVisibilityFilter.kt:65-68 hideRules 仅取 Hide 方向，命中放行条件的条目进保留项
        // AnnotationVisibilityState.kt:153 HiddenEntry.matchedRules 方向均为 Hide
        val rules = listOf(
            VisibilityRule.ByChapter(VisibilityAction.Hide, 2),
            VisibilityRule.ByType(VisibilityAction.Hide, "excerpt"),
            VisibilityRule.ByAnnotator(VisibilityAction.Allow, "砚秋"),
        )
        val state = AnnotationVisibilityFilter.filter(
            listOf(annotation("h", chapterIndex = 2, typeCode = "excerpt", annotator = "松云")),
            rules,
        )
        // 单条条目被屏蔽、无保留条目，按源码 AnnotationVisibilityFilter.kt:74-77 落 AllHidden（全部屏蔽）。
        val hidden = (state as AllHidden).hidden.single()
        assertEquals(2, hidden.matchedRules.size)
        assertTrue(hidden.matchedRules.all { it.action == VisibilityAction.Hide })
    }

    // ---- 幂等 ----

    /** 同输入两次过滤结论逐字段一致；过滤器纯函数，不就地改动入参列表。 */
    @Test
    fun pin_idempotentSameInputEqual() {
        // AnnotationVisibilityFilter.kt:17 纯函数：不读时钟、不抛异常、不就地改动入参
        val annotations = listOf(
            annotation("a1", typeCode = "excerpt", chapterIndex = 2),
            annotation("a2", annotator = "松云"),
        )
        val rules = listOf(
            VisibilityRule.ByType(VisibilityAction.Hide, "excerpt"),
            VisibilityRule.ByChapter(VisibilityAction.Hide, 2),
        )
        assertEquals(
            AnnotationVisibilityFilter.filter(annotations, rules),
            AnnotationVisibilityFilter.filter(annotations, rules),
        )
    }

    // ---- 冻结常量 ----

    /** 条件数上限沿用既有实现，钉当前取值防漂移。 */
    @Test
    fun pin_frozenMaxRuleCount() {
        // AnnotationVisibilityState.kt:33 MAX_RULE_COUNT = 12（兜底取值：规格切片未载明可见性条件上限）
        assertEquals(12, AnnotationVisibilityState.MAX_RULE_COUNT)
    }
}
