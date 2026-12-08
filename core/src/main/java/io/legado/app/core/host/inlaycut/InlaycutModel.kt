package io.legado.app.core.host.inlaycut

/**
 * 嵌片尺寸与挖槽公差裁决模型（纯 JVM 整数度量，不碰系统时钟与平台 API）。
 *
 * 口径（对齐派单判据）：
 * - 嵌片宽高、实测槽宽高、公差均为整数度量单位；nowMs 由调用方注入；
 * - 建议槽宽 = 嵌片宽 + 2×公差，建议槽高 = 嵌片高 + 2×公差（双边留量）；
 * - 过盈量 = 嵌片尺寸 − 实测槽尺寸，正为过盈、负为间隙；
 * - 任一轴过盈绝对值超过公差即需二次修边；
 * - 四态收口：Ready 公差内贴合 / Degraded 超公差需修边 / Empty 嵌片缺尺寸 / Failed 脏数据。
 */

/** 处置阶段封闭四态，禁止用 null 兜底。 */
enum class InlaycutStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 一次挖槽核对查询：长宽公差均为整数，nowMs 为外部注入的时间戳。 */
data class CutQuery(
    val inlayW: Int,
    val inlayH: Int,
    val slotW: Int,
    val slotH: Int,
    val tolerance: Int,
    val nowMs: Long,
)

/** 单次核对回执：建议槽尺寸按双边公差留量，过盈与修边标记随结论一并出栈。 */
data class CutReport(
    val slotW: Int,
    val slotH: Int,
    val suggestSlotW: Int,
    val suggestSlotH: Int,
    val interferenceW: Int,
    val interferenceH: Int,
    val needTrim: Boolean,
    val stage: InlaycutStage,
    val reason: String,
)

/** 公差上限（整数单位），超出判脏数据。 */
const val MAX_TOLERANCE: Int = 999
