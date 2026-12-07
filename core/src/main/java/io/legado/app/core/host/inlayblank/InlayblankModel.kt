package io.legado.app.core.host.inlayblank

/**
 * 嵌片空态裁决模型（纯 JVM 整数度量，不碰系统时钟与平台 API）。
 *
 * 口径（对齐派单判据）：
 * - 三种空态：嵌片宽为 0 / 封厚非法（非正）/ 胶量为 0；
 * - 空态回执带文案键与操作建议，文案键稳定供接线 i18n；
 * - 判定优先级：嵌片宽为零 → 封厚非法 → 胶量为零；
 * - 四态收口：Ready 齐备 / Degraded 胶量偏少 / Empty 命中空态 / Failed 脏数据。
 */

/** 空态分类：宽度缺失 / 封厚非法 / 胶量为零 / 非空态。 */
enum class BlankKind {
    WidthZero,
    CoverIllegal,
    GlueZero,
    None,
}

/** 处置阶段封闭四态，禁止用 null 兜底。 */
enum class InlayblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 一次空态核查查询：宽、封厚、胶量均为整数，nowMs 为外部注入时间戳。 */
data class BlankQuery(
    val inlayW: Int,
    val coverThickness: Int,
    val glueMg: Int,
    val nowMs: Long,
)

/** 单次核查回执：空态分类、文案键、建议随结论一并出栈。 */
data class BlankReport(
    val kind: BlankKind,
    val copyKey: String,
    val advice: String,
    val stage: InlayblankStage,
    val reason: String,
)

/** 嵌片宽为零文案键。 */
const val KEY_WIDTH_ZERO: String = "inlay.blank.width.zero"

/** 封厚非法文案键。 */
const val KEY_COVER_ILLEGAL: String = "inlay.blank.cover.illegal"

/** 胶量为零文案键。 */
const val KEY_GLUE_ZERO: String = "inlay.blank.glue.zero"

/** 胶量偏少提醒下限：低于此值进 Degraded。 */
const val LOW_GLUE: Int = 50

/** 胶量上限（毫克），与配胶包口径一致。 */
const val MAX_GLUE: Int = 1000
