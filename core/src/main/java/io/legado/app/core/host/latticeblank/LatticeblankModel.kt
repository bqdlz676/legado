package io.legado.app.core.host.latticeblank

/**
 * 菱格压印 · 空态收口模型（纯 JVM 纯数据）。
 *
 * 口径：识别三种空态——菱边为 0、版心非法（宽或高非正）、压深为 0；
 * 每种空态绑定稳定文案键与一句建议；命中多项时合并为复合空态。本包不引用其他 host 包。
 */

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property key 命中的文案键；无空态时为空串哨兵，不做 null 兜底。
 * @property suggestion 对应建议文案。
 * @property hitCount 本次命中的空态项数。
 * @property nowMs 调用方传入的时间戳毫秒，宿主不读取系统时钟。
 */
data class BlankLayout(
    val key: String,
    val suggestion: String,
    val hitCount: Int,
    val nowMs: Long,
)

/** 事件封闭集合：视觉侧发动作，空态规则收口在 [LatticeblankHost]。 */
sealed interface BlankEvent {
    /** 检查菱边、版心宽高与压深；nowMs 由调用方注入。 */
    data class Check(val edge: Int, val width: Int, val height: Int, val depth: Int, val nowMs: Long) : BlankEvent

    /** 状态装载失败，落 Failed。 */
    data class Fault(val reason: String, val nowMs: Long) : BlankEvent

    /** 复位：清空空态结果。 */
    data object Reset : BlankEvent
}

/** 本包内收口标记。[PLAIN] 无空态；[BLANK] 单项空态；[COMPOUND] 多项并存；[INVALID] 请求非法。 */
enum class BlankVerdict { PLAIN, BLANK, COMPOUND, INVALID }

/**
 * 宿主四态：[Ready] 无空态；[Degraded] 多项空态并存；[Empty] 单项空态；[Failed] 装载失败。
 */
enum class BlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
