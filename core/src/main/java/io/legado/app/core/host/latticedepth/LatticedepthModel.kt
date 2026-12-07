package io.legado.app.core.host.latticedepth

/**
 * 菱格压印 · 压深与纸厚模型（纯 JVM 整数）。
 *
 * 口径：压深与纸厚为同一单位非负整数；压穿阈值 = 纸厚 × 3 / 5，压深超过阈值即判压穿；
 * 凸起高按压深的 2 / 3 折算；压穿时建议压深回收到阈值。本包不引用其他 host 包。
 */

/**
 * 压深快照（不可变，外部只读）。
 *
 * @property depth 压深（整数）。
 * @property paper 纸厚（整数）。
 * @property bumpHeight 凸起高 = 压深 × 2 / 3（向下取整）。
 * @property through 是否压穿（压深 > 纸厚 × 3 / 5）。
 * @property suggestDepth 建议压深：压穿回收到阈值，否则保持原压深。
 * @property nowMs 调用方传入的时间戳毫秒，宿主不读取系统时钟。
 */
data class DepthLayout(
    val depth: Int,
    val paper: Int,
    val bumpHeight: Int,
    val through: Boolean,
    val suggestDepth: Int,
    val nowMs: Long,
)

/** 事件封闭集合：视觉侧发动作，压深规则收口在 [LatticedepthHost]。 */
sealed interface DepthEvent {
    /** 按压深与纸厚测算凸起与压穿；nowMs 由调用方注入。 */
    data class Press(val depth: Int, val paper: Int, val nowMs: Long) : DepthEvent

    /** 输入非法，落 Failed。 */
    data class Fault(val reason: String, val nowMs: Long) : DepthEvent

    /** 复位：清空测算结果。 */
    data object Reset : DepthEvent
}

/** 本包内收口标记。[PLAIN] 未压穿；[THROUGH] 已压穿；[INVALID] 请求非法；[DEGRADED] 数据经降级处置。 */
enum class DepthVerdict { PLAIN, THROUGH, INVALID, DEGRADED }

/**
 * 宿主四态：[Ready] 未压穿；[Degraded] 已压穿；[Empty] 压深为 0；[Failed] 纸厚非正或压深为负。
 */
enum class DepthStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
