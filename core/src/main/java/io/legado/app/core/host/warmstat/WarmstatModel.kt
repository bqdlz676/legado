package io.legado.app.core.host.warmstat

/**
 * 预热命中率统计模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：命中率千分比 = 命中数 * 1000 / 发起数，整数除法；发起数为 0 时除零保护
 * 落 0 并进入空态；命中数大于发起数视为数据矛盾进 Failed；达标阈值固定 600。
 */

/**
 * 命中率只读快照。
 *
 * @property preheated 已预热章节数（上下文计数，不参与命中率分子分母）。
 * @property hit 命中数。
 * @property issued 发起数。
 * @property ratePerMille 命中率千分比，闭区间 [0, 1000]。
 * @property threshold 达标阈值，固定 [WARMSTAT_THRESHOLD]。
 * @property qualified 是否达标。
 * @property reason 拦截或降级原因；常规态为空串。
 */
data class WarmstatState(
    val preheated: Int,
    val hit: Int,
    val issued: Int,
    val ratePerMille: Int,
    val threshold: Int,
    val qualified: Boolean,
    val reason: String,
)

/** 处置标记：PLAIN 直出；ZERO 发起数为零；BELOW 未达阈值；INVALID 输入非法或数据矛盾。 */
enum class WarmstatMark {
    PLAIN,
    ZERO,
    BELOW,
    INVALID,
}

/** 统计状态机输入事件封闭集合。 */
sealed interface WarmstatEvent {

    /** 按已预热数、命中数、发起数采样；nowMs 为注入时间戳，不读系统钟。 */
    data class Sample(
        val preheated: Int,
        val hit: Int,
        val issued: Int,
        val nowMs: Long,
    ) : WarmstatEvent

    /** 复位：回到零样本初始态；累计统计不清零。 */
    data object Reset : WarmstatEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed，禁 null 兜底。 */
enum class WarmstatStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 达标阈值（千分比）。 */
const val WARMSTAT_THRESHOLD: Int = 600

/** 命中率千分比硬上限。 */
const val WARMSTAT_MAX_RATE: Int = 1000
