package io.legado.app.core.port

import kotlin.ranges.LongRange

/**
 * FU-702 ducking 时间窗端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：音效帧把 BGM / 朗读短暂压低（ducking）需要一段可计算、可单测的时间窗；
 * 若由视觉件直连播放器实例算窗，纯 JVM 单测就起播放环境才能断言「窗口落点、时长口径、
 * 与切轨阶段窗是否冲突」。本端口把「按起点与时长求降压区间」抽象出去：生产实现桥到
 * 既有焦点 / 播放通道，测试实现落内存桩；调用方只认 [DuckWindowPort]。
 *
 * 冲突口径（与 FU-701 五阶段切轨并存）：本窗口与 FU-701 切轨阶段窗不得重叠冲突；
 * 一旦相交，音频优先——BGM / 朗读阶段窗保留，本 ducking 窗让位（落 [DuckSlot.StageReserved]），
 * 本端口不抢占阶段窗。
 *
 * 参数顺序与单位（接缝类最常见缺陷，钉死在契约里）：
 *  - [duckWindow] 入参顺序固定为 `atMs, ms`；
 *  - `atMs` 为单调毫秒时间戳（非墙钟、非帧号）；
 *  - `ms` 为窗口时长（毫秒），必须 `> 0`；越界 / 非正值由实现收敛到最小正时长；
 *  - 返回 [LongRange] 为闭区间视图，语义上对应半开区间 `[atMs, atMs + ms)`。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface DuckWindowPort {

    /**
     * 计算一次 ducking 降压窗口的时间区间。
     *
     * @param atMs 窗口起点，单调毫秒时间戳。
     * @param ms 窗口时长（毫秒），必须大于 0；非正值收敛到 [MIN_WINDOW_MS]。
     * @return 窗口闭区间视图；与 FU-701 阶段窗的仲裁结果见 [DuckWindowArbiter]。
     */
    fun duckWindow(atMs: Long, ms: Long): LongRange

    /** 最小合法窗口时长（毫秒）；`ms` 非正值收敛到本值。 */
    companion object {
        const val MIN_WINDOW_MS: Long = 1L
    }
}

/** ducking 窗口仲裁结果封闭枚举。 */
enum class DuckSlot {
    /** 窗口获准排入：与既有阶段窗 / 既有 duck 窗不冲突。 */
    Allowed,

    /** 与 FU-701 切轨阶段窗冲突：音频优先，本窗口让位；区间仍按纯函数给出供对照。 */
    StageReserved,
}

/**
 * ducking 窗口快照（不可变 DTO，不携播放句柄）。
 *
 * @param startMs 窗口起点（毫秒，单调时间戳）。
 * @param endMs 窗口闭区间末点（毫秒）；半开语义终点为 `endMs + 1`。
 * @param slot 仲裁结果；见 [DuckSlot]。
 */
data class DuckWindow(
    val startMs: Long,
    val endMs: Long,
    val slot: DuckSlot,
)

/**
 * 窗口仲裁纯函数器（零平台依赖）：判两区间是否相交、与阶段窗冲突时落 [DuckSlot]。
 */
object DuckWindowArbiter {

    /** 两个闭区间是否相交；空区间不参与相交判定。 */
    fun overlaps(a: LongRange, b: LongRange): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return a.first <= b.last && b.first <= a.last
    }

    /**
     * 按既有 FU-701 阶段窗清单仲裁本窗口。
     *
     * @param window 待排入的 ducking 窗口。
     * @param stageWindows 既有切轨阶段窗清单（可空）。
     * @return 任一阶段窗相交即 [DuckSlot.StageReserved]（音频优先），否则 [DuckSlot.Allowed]。
     */
    fun resolve(window: LongRange, stageWindows: List<LongRange>): DuckSlot {
        val conflict = stageWindows.any { overlaps(window, it) }
        return if (conflict) DuckSlot.StageReserved else DuckSlot.Allowed
    }
}

/**
 * 纯函数内存假件：只按起点 / 时长求区间，不接触平台时钟与播放器。
 *
 * @param reserved 与既有阶段窗相交时是否让位；默认纯计算不挂阶段清单。
 */
class FakeDuckWindowPort(
    private val reserved: Boolean = false,
) : DuckWindowPort {

    /** 最近一次登记的窗口起点（对照用；测试 / 编排不依赖本访问器）。 */
    var lastStartMs: Long = 0L
        private set

    override fun duckWindow(atMs: Long, ms: Long): LongRange {
        val safeMs = if (ms <= 0L) DuckWindowPort.MIN_WINDOW_MS else ms
        lastStartMs = atMs
        return LongRange(atMs, atMs + safeMs - 1)
    }

    /** 对照用：当前假件是否按「音频优先」让位。 */
    fun isReserved(): Boolean = reserved
}
