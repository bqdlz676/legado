package io.legado.app.core.host.inlayglue

/**
 * 上胶量与面积配比对裁决模型（纯 JVM 整数度量，不碰系统时钟与平台 API）。
 *
 * 口径（对齐派单判据）：
 * - 胶量取值区间 0–1000（毫克），面积为整数平方单位；nowMs 由调用方注入；
 * - 每平方胶量 = 胶量 / 面积（整数向下取整，除零先判非法）；
 * - 每平方胶量 > 700 判溢胶；
 * - 建议胶量按目标密度 500 折算：500 × 面积 / 1000，钳位到 [0, 1000]；
 * - 四态收口：Ready 胶量适中 / Degraded 溢胶 / Empty 胶量为零 / Failed 脏数据。
 */

/** 处置阶段封闭四态，禁止用 null 兜底。 */
enum class InlayglueStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 一次配胶查询：胶量毫克数与面积平方单位均为整数，nowMs 为外部注入时间戳。 */
data class GlueQuery(
    val glueMg: Int,
    val areaMm2: Int,
    val nowMs: Long,
)

/** 单次配胶回执：密度、溢胶标记、建议胶量随结论一并出栈。 */
data class GlueReport(
    val density: Int,
    val overflow: Boolean,
    val suggestedGlue: Int,
    val stage: InlayglueStage,
    val reason: String,
)

/** 胶量上限（毫克）。 */
const val MAX_GLUE: Int = 1000

/** 溢胶密度阈值：每平方胶量超过此值判溢胶。 */
const val OVERFLOW_DENSITY: Int = 700

/** 目标密度：建议胶量按此值折算。 */
const val TARGET_DENSITY: Int = 500

/** 面积折算档位：建议胶量 = 目标密度 × 面积 / 档位。 */
const val AREA_SCALE: Int = 1000
