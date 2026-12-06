package io.legado.app.core.backup.restore.plan

/**
 * 一步恢复的处置动作。
 *
 * 为什么三态：覆盖整项替换、合并按字段融合、跳过不落地；三种动作后续依赖与回滚口径不同，
 * 用枚举收口，避免上游传裸字符串导致同类动作被算成两种。
 */
enum class RestoreAction {
    /** 整项覆盖：远端记录替换本地同实体记录。 */
    OVERWRITE,

    /** 字段级合并：交 conflict 包逐字段裁决后融合。 */
    MERGE,

    /** 跳过：本实体不恢复，也不进回滚清单。 */
    SKIP,
}

/**
 * 一步恢复编排项（不可变纯数据）。
 *
 * @param entity 实体名（类别 / 条目标识，与备份清单对齐）；空白不是合法实体，由 [isValid] 标记。
 * @param action 本步处置动作，见 [RestoreAction]。
 * @param dependsOn 依赖实体名：所列实体须先于本步落地；空表表示无前置依赖。
 */
data class RestoreStep(
    val entity: String,
    val action: RestoreAction,
    val dependsOn: List<String> = emptyList(),
) {
    /** 跳过步：不落地、不回滚。 */
    fun isSkipped(): Boolean = action == RestoreAction.SKIP

    /** 自洽：实体名非空白，且依赖表内不含自身名。 */
    fun isValid(): Boolean = entity.isNotBlank() && entity !in dependsOn
}
