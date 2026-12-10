package io.legado.app.core.annotate

import io.legado.app.core.annotate.ExportTemplateState.ExportField
import io.legado.app.core.annotate.ExportTemplateState.ExportTemplate
import io.legado.app.core.annotate.ExportTemplateState.MAX_FIELD_COUNT
import io.legado.app.core.annotate.ExportTemplateState.MAX_FIELD_NAME_LENGTH
import io.legado.app.core.annotate.ExportTemplateState.RejectReason
import io.legado.app.core.annotate.ExportTemplateState.TemplateState

/**
 * 导出模板裁剪规划器：给定模板键与请求字段集，校验模板 / 必填 / 重复 / 空集 / 上限 / 字段名长度，
 * 按模板默认序稳定裁剪字段清单的纯函数内核。
 *
 * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表；状态模型与三态定义见
 * [ExportTemplateState]。本件只做字段集裁剪与口径校验，条目分组排序归 [AnnotationListGrouper]，
 * 回复楼层归 `AnnotationReplyFolder`，条目去重与文本渲染归 [AnnotationExport]，交互回显归接线层。
 *
 * 〔裁剪与定序口径〕
 * - 模板：封闭三档，未知键整体拒绝，不猜默认档。
 * - 必填：模板必填字段名必须出现在请求集；缺项按模板必填序列出，不静默补默认值。
 * - 重复：去空白后同名字段出现多次即拒绝，重复名按首次出现顺序列出。
 * - 空值：字段值为 null / 空白串时原样保留，不丢字段；空值是否在渲染层隐藏行归渲染侧。
 * - 定序：模板词汇内字段按模板默认序排列；模板外字段附在词汇字段之后，按字段名字典序升序兜底，
 *   保证同输入结果确定，不依赖输入原序或 hash 序。
 * - 幂等：同一输入（模板键、字段集）两次调用结果状态与字段次序一致。
 */
object ExportTemplatePlanner {

    /**
     * 裁剪入口：模板闸 → 空集闸 → 重复闸 → 数量上限闸 → 字段名长度闸 → 必填闸 → 模板序裁剪。
     *
     * @param templateKey 模板口径键；null / 未登记落 [TemplateState.Rejected]
     * @param fields 请求字段集（顺序任意，入口内按确定性键重排；不就地改动）
     */
    fun plan(templateKey: String?, fields: List<ExportField>): TemplateState {
        val template = ExportTemplate.fromCode(templateKey)
            ?: return TemplateState.Rejected(
                reason = RejectReason.UnknownTemplate,
                detail = "模板键「${templateKey?.trim().orEmpty()}」未登记；已知档：" +
                    ExportTemplate.values().joinToString(" / ") { it.code },
                offending = templateKey,
            )

        if (fields.isEmpty()) {
            return TemplateState.Rejected(
                reason = RejectReason.EmptyFieldSet,
                detail = "请求字段集为空，无字段可裁剪",
                offending = null,
            )
        }

        val trimmed = fields.map { it.copy(name = it.name.trim()) }

        val blankName = trimmed.firstOrNull { it.name.isEmpty() }
        if (blankName != null) {
            return TemplateState.Rejected(
                reason = RejectReason.EmptyFieldSet,
                detail = "存在空白字段名，字段集不成立",
                offending = null,
            )
        }

        val duplicated = duplicatedNames(trimmed.map { it.name })
        if (duplicated.isNotEmpty()) {
            return TemplateState.Rejected(
                reason = RejectReason.DuplicateField,
                detail = "字段重复：" + duplicated.joinToString("、") { "「$it」" },
                offending = duplicated.firstOrNull(),
            )
        }

        if (trimmed.size > MAX_FIELD_COUNT) {
            return TemplateState.Rejected(
                reason = RejectReason.FieldCountExceeded,
                detail = "字段数 ${trimmed.size} 超过上限 $MAX_FIELD_COUNT；" +
                    "本档最多保留 $MAX_FIELD_COUNT 个字段",
                offending = null,
            )
        }

        val tooLong = trimmed.firstOrNull { it.name.length > MAX_FIELD_NAME_LENGTH }
        if (tooLong != null) {
            return TemplateState.Rejected(
                reason = RejectReason.FieldNameTooLong,
                detail = "字段名「${tooLong.name}」长度 ${tooLong.name.length} 超过" +
                    "上限 $MAX_FIELD_NAME_LENGTH",
                offending = tooLong.name,
            )
        }

        val present = trimmed.map { it.name }.toSet()
        val missing = template.required.filter { it !in present }
        if (missing.isNotEmpty()) {
            return TemplateState.MissingRequired(
                template = template,
                missing = missing,
            )
        }

        val ordered = orderFields(template, trimmed)
        return TemplateState.Pruned(
            template = template,
            fields = ordered,
            fieldCount = ordered.size,
        )
    }

    /** 模板默认字段序；供上层展示模板字段骨架，不做校验。 */
    fun defaultOrder(template: ExportTemplate): List<String> = template.defaultOrder

    /**
     * 重复名检测：按首次出现顺序返回出现次数 >1 的字段名；同名比较以去空白后的名字为准。
     */
    private fun duplicatedNames(names: List<String>): List<String> {
        val counts = names.groupingBy { it }.eachCount()
        val out = mutableListOf<String>()
        for (name in names) {
            if (counts.getValue(name) > 1 && name !in out) out += name
        }
        return out
    }

    /**
     * 定序：模板词汇内字段按 [ExportTemplate.defaultOrder] 排列；模板外字段附后，按名字典序升序。
     * 同名字段在重复闸已拒绝，此处一名字段，不再做二次去重。
     */
    private fun orderFields(template: ExportTemplate, fields: List<ExportField>): List<ExportField> {
        val byName = fields.associateBy { it.name }
        val known = template.defaultOrder.filter { it in byName.keys }
            .mapNotNull { byName[it] }
        val extras = fields.filter { it.name !in template.defaultOrder }
            .sortedWith(compareBy({ it.name }, { it.value.orEmpty() }))
        return known + extras
    }
}
