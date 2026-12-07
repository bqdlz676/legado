package io.legado.app.core.host.silverseg

/**
 * 烫银边线·线段转折输入（纯 JVM 整数，不持有平台类型）。
 *
 * 为什么这样做：线段拆分只由「线段总长 × 转折点数」两个整数决定，
 * 时间戳由调用方带入，Host 不取系统时钟；本包与其他 host 子目录互不 import。
 *
 * @property totalLength 线段总长（长度单位，非负整数）。
 * @property turns 转折点数（非负整数；n 个转折把线段切成 n+1 段）。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不另取时钟。
 */
data class SegInput(
    val totalLength: Int,
    val turns: Int,
    val nowMs: Long,
)

/**
 * 线段拆分快照（不可变，外部只读；全部为整数口径）。
 *
 * @property totalLength 归一化之后的线段总长。
 * @property turns 归一化之后的转折点数。
 * @property segmentCount 段数 = 转折点数 + 1。
 * @property segmentLength 每段长 = 总长 / 段数（整数除法）。
 * @property remainder 末段余 = 总长 % 段数。
 * @property totalAngleDeg 总转角（度）= 转折点数 × 单转角度。
 */
data class SegSnapshot(
    val totalLength: Int,
    val turns: Int,
    val segmentCount: Int,
    val segmentLength: Int,
    val remainder: Int,
    val totalAngleDeg: Int,
)

/**
 * 线段诊断四态封闭集合：Ready / Degraded / Empty / Failed，禁 null 兜底。
 *
 * - Ready：输入合法，段长均分且每段非空。
 * - Degraded：存在末段余，或段数过多导致每段长为 0。
 * - Empty：线段总长为 0，没有可拆分的对象。
 * - Failed：总长或转折为负，携带错误码与文案键。
 */
sealed class SegResult {

    /** 测算通过：均分无余，快照完整。 */
    data class Ready(
        val snapshot: SegSnapshot,
        val nowMs: Long,
    ) : SegResult()

    /** 降级：末段有余或段长不足，壳层按建议键渲染动作。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val snapshot: SegSnapshot,
        val nowMs: Long,
    ) : SegResult()

    /** 空态：总长为 0，只回文案与建议。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : SegResult()

    /** 失败：负值，携带错误码，不产出快照。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : SegResult()
}
