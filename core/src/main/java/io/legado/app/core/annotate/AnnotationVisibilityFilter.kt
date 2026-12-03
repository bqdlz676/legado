package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.AllHidden
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.AllVisible
import io.legado.app.core.annotate.AnnotationVisibilityState.HiddenEntry
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.Invalid
import io.legado.app.core.annotate.AnnotationVisibilityState.InvalidReason
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.PartiallyHidden
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibleAnnotation
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityAction
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityRule
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.AllHidden
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.AllVisible
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.Invalid

/**
 * 批注可见性过滤器：给定批注列表与条件集，出过滤快照（保留项 / 屏蔽项分开，屏蔽项带命中条件）。
 *
 * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表；条件模型与五态定义见
 * [AnnotationVisibilityState]。本件只做匹配与分流，条件的增删交互归接线层。
 *
 * 〔匹配口径〕
 * - 条目按三键分别比对：类型识别码、0 起始章序号、批注员标识；命中即记该条件。
 * - 方向优先级：命中任一 [VisibilityAction.Allow] 条件即强制保留，放行覆盖屏蔽；
 *   未被放行覆盖且命中至少一条 [VisibilityAction.Hide] 条件的条目进屏蔽快照。
 * - 条件为空：全部条目保留，落 [VisibilityState.AllVisible]。
 *
 * 〔封闭分支〕
 * - 条件互相矛盾（同一轴同一对象既屏蔽又允许）：落 [Invalid]，原因码 [InvalidReason.Contradiction]。
 * - 去重后条件数超 [AnnotationVisibilityState.MAX_RULE_COUNT]：落 [Invalid]，原因码 [InvalidReason.OverLimit]。
 * - 条件对象空白 / 越界：落 [Invalid]，原因码 [InvalidReason.InvalidSubject]。
 * - 条目标识空白 / 章节序号为负：落 [AnnotationVisibilityState.Failed]。
 */
object AnnotationVisibilityFilter {

    /**
     * 过滤入口：校验条目 → 校验并去重条件 → 逐条匹配分流 → 按保留 / 屏蔽分布出五态。
     *
     * @param annotations 待过滤批注条目；顺序在保留项中原序保留
     * @param rules 可见性条件集；重复同条件幂等去重，不重复计入上限
     */
    fun filter(
        annotations: List<VisibleAnnotation>,
        rules: List<VisibilityRule>,
    ): VisibilityState {
        validateEntries(annotations)?.let { return it }

        val deduped = dedupeRules(rules)
        validateSubjects(deduped)?.let { return it }
        detectContradiction(deduped)?.let { return it }
        if (deduped.size > AnnotationVisibilityState.MAX_RULE_COUNT) {
            return Invalid(
                reason = InvalidReason.OverLimit,
                detail = "条件数 ${deduped.size} 超过上限 ${AnnotationVisibilityState.MAX_RULE_COUNT}，请收敛后重试",
                offending = null,
            )
        }

        if (deduped.isEmpty()) {
            return AllVisible(retained = annotations)
        }

        val retained = mutableListOf<VisibleAnnotation>()
        val hidden = mutableListOf<HiddenEntry>()
        for (annotation in annotations) {
            val matched = matchRules(annotation, deduped)
            val hideRules = matched.filter { it.action == VisibilityAction.Hide }
            val hasAllow = matched.any { it.action == VisibilityAction.Allow }
            if (!hasAllow && hideRules.isNotEmpty()) {
                hidden += HiddenEntry(annotation = annotation, matchedRules = hideRules)
            } else {
                retained += annotation
            }
        }

        return when {
            retained.isEmpty() && hidden.isNotEmpty() -> AllHidden(rules = deduped, hidden = hidden)
            else -> PartiallyHidden(rules = deduped, retained = retained, hidden = hidden)
        }
    }

    /** 条目闸：标识空白、章节序号为负均属输入不可用，落失败态，不替条目补默认身份。 */
    private fun validateEntries(annotations: List<VisibleAnnotation>): VisibilityState.Failed? {
        annotations.firstOrNull { it.id.isBlank() }?.let {
            return VisibilityState.Failed("批注条目「${it.id.ifBlank { "空白" }}」标识为空，条目身份缺失")
        }
        annotations.firstOrNull { it.chapterIndex < 0 }?.let {
            return VisibilityState.Failed(
                "批注条目「${it.id}」章节序号 ${it.chapterIndex} 为负，章节口径非法",
            )
        }
        return null
    }

    /** 幂等去重：同一方向 + 同一对象键的重复条件只保留首条；重复添加不产生第二条屏蔽口径。 */
    private fun dedupeRules(rules: List<VisibilityRule>): List<VisibilityRule> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<VisibilityRule>()
        for (rule in rules) {
            val key = "${rule.action.name}|${rule.subjectKey}"
            if (seen.add(key)) out += rule
        }
        return out
    }

    /** 条件对象闸：类型码 / 批注员空白、章节序号为负，落条件非法并带回首个非法条件。 */
    private fun validateSubjects(rules: List<VisibilityRule>): Invalid? {
        rules.firstOrNull { rule ->
            when (rule) {
                is VisibilityRule.ByType -> rule.typeCode.isBlank()
                is VisibilityRule.ByChapter -> rule.chapterIndex < 0
                is VisibilityRule.ByAnnotator -> rule.annotator.isBlank()
            }
        }?.let { bad ->
            return Invalid(
                reason = InvalidReason.InvalidSubject,
                detail = describeInvalidSubject(bad),
                offending = bad,
            )
        }
        return null
    }

    /** 矛盾闸：同一对象键下同时出现屏蔽与放行两个方向，落条件非法；不静默取一侧。 */
    private fun detectContradiction(rules: List<VisibilityRule>): Invalid? {
        val bySubject = rules.groupBy { it.subjectKey }
        bySubject.forEach { (_, grouped) ->
            val actions = grouped.map { it.action }.toSet()
            if (VisibilityAction.Hide in actions && VisibilityAction.Allow in actions) {
                val offending = grouped.first { it.action == VisibilityAction.Allow }
                return Invalid(
                    reason = InvalidReason.Contradiction,
                    detail = "条件「${offending.subjectKey}」既屏蔽又放行，方向互相矛盾",
                    offending = offending,
                )
            }
        }
        return null
    }

    /** 逐条匹配：三键各自相等即命中；不做繁简 / 空格归一，原样比对。 */
    private fun matchRules(
        annotation: VisibleAnnotation,
        rules: List<VisibilityRule>,
    ): List<VisibilityRule> = rules.filter { rule ->
        when (rule) {
            is VisibilityRule.ByType -> rule.typeCode == annotation.typeCode
            is VisibilityRule.ByChapter -> rule.chapterIndex == annotation.chapterIndex
            is VisibilityRule.ByAnnotator -> rule.annotator == annotation.annotator
        }
    }

    /** 非法条件的可展示细节，按轴取对应字段。 */
    private fun describeInvalidSubject(rule: VisibilityRule): String = when (rule) {
        is VisibilityRule.ByType -> "类型条件的类型识别码为空白，无法参与匹配"
        is VisibilityRule.ByChapter -> "章节条件序号 ${rule.chapterIndex} 为负，章节口径非法"
        is VisibilityRule.ByAnnotator -> "批注员条件的标识为空白，无法参与匹配"
    }
}
