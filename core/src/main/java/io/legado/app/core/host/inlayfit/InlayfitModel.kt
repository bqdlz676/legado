package io.legado.app.core.host.inlayfit

/**
 * 嵌片厚与封厚平齐度裁决模型（纯 JVM 整数度量，不碰系统时钟与平台 API）。
 *
 * 口径（对齐派单判据）：
 * - 嵌片厚、封厚、已嵌入深均为整数度量单位；nowMs 由调用方注入；
 * - 凸出量 = 嵌片厚 − 已嵌入深，正为高出封面、负为下陷；
 * - |凸出量| ≤ 1 判平齐；
 * - 建议嵌入深 = 嵌片厚（压到与封面平齐），钳位到 [0, 嵌片厚]；
 * - 四态收口：Ready 平齐 / Degraded 凸出或下陷需调深 / Empty 嵌片厚为零 / Failed 脏数据。
 */

/** 处置阶段封闭四态，禁止用 null 兜底。 */
enum class InlayfitStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 一次平齐度查询：厚度与深度均为整数，nowMs 为外部注入的时间戳。 */
data class FitQuery(
    val inlayThickness: Int,
    val coverThickness: Int,
    val embedDepth: Int,
    val nowMs: Long,
)

/** 单次平齐回执：凸出量、平齐标记、建议嵌入深随结论一并出栈。 */
data class FitReport(
    val protrusion: Int,
    val flush: Boolean,
    val suggestedDepth: Int,
    val stage: InlayfitStage,
    val reason: String,
)

/** 平齐容差：凸出量绝对值不超过此值即视为平齐。 */
const val FLUSH_TOLERANCE: Int = 1
