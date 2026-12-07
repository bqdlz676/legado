package io.legado.app.core.host.silverwear

/**
 * 烫银边线·磨耗压痕输入（纯 JVM 整数，不持有平台类型）。
 *
 * 为什么这样做：磨耗只由「摩擦次数 × 压痕深」两个整数折算，
 * 时间戳由调用方带入，Host 不取系统时钟；本包与其他 host 子目录互不 import。
 *
 * @property frictionCount 摩擦次数（非负整数）。
 * @property indentDepth 压痕深度（深度单位，非负整数）。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不另取时钟。
 */
data class WearInput(
    val frictionCount: Int,
    val indentDepth: Int,
    val nowMs: Long,
)

/**
 * 磨耗诊断快照（不可变，外部只读；全部为整数口径）。
 *
 * @property frictionCount 归一化之后的摩擦次数。
 * @property indentDepth 归一化之后的压痕深。
 * @property wear 磨耗值，折算后钳制在 0–1000 区间。
 * @property exposedBase 磨耗超过露底阈值时为 true，银层磨穿见底。
 * @property needTouchUp 达到补烫线或已露底时为 true，建议补烫。
 */
data class WearSnapshot(
    val frictionCount: Int,
    val indentDepth: Int,
    val wear: Int,
    val exposedBase: Boolean,
    val needTouchUp: Boolean,
)

/**
 * 磨耗诊断四态封闭集合：Ready / Degraded / Empty / Failed，禁 null 兜底。
 *
 * - Ready：输入合法，磨耗低于补烫线。
 * - Degraded：达到补烫线或已露底，壳层按建议键渲染「补烫」动作。
 * - Empty：摩擦次数与压痕深均为 0，没有可诊断的磨耗对象。
 * - Failed：次数或压痕为负，携带错误码与文案键。
 */
sealed class WearResult {

    /** 测算通过：磨耗轻微，快照完整。 */
    data class Ready(
        val snapshot: WearSnapshot,
        val nowMs: Long,
    ) : WearResult()

    /** 降级：需补烫或已露底，壳层按建议键渲染动作。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val snapshot: WearSnapshot,
        val nowMs: Long,
    ) : WearResult()

    /** 空态：无摩擦无压痕，只回文案与建议。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : WearResult()

    /** 失败：负值，携带错误码，不产出快照。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : WearResult()
}
