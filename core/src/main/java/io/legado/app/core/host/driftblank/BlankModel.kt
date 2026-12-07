package io.legado.app.core.host.driftblank

/**
 * 陀螺仪视差漂移 · 空态模型（纯 JVM 纯数据，不持有任何 UI / 平台类型）。
 *
 * 本包独立声明自己的空态分类与状态封闭集合，不引用其他 host 包。
 * 只产出文案键与处置建议，不触碰 UI 类型与系统时钟。
 */

/** 空态分类：倾角缺失 / 最大位移为零 / 阻尼非法 / 未识别。 */
enum class BlankKind {
    ANGLE_MISSING,
    MAX_ZERO,
    DAMPING_ILLEGAL,
    UNKNOWN,
}

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property kind 空态分类。
 * @property textKey 文案键，供资源层取展示文案；无可用文案时为空串。
 * @property suggestion 面向用户的处置建议。
 * @property detail 附加诊断明细（如非法阻尼取值）；无明细时为空串。
 */
data class BlankState(
    val kind: BlankKind,
    val textKey: String,
    val suggestion: String,
    val detail: String,
)

/**
 * 事件封闭集合：视觉侧推入空态来源，收口规则全部落在 [BlankHost]。
 * 时间一律由调用方以 [nowMs] 入参带入，宿主内部不读系统时钟。
 */
sealed interface BlankEvent {

    /** 倾角读数缺失（传感器未回正或采样丢失）。 */
    data class AngleMissing(val nowMs: Long) : BlankEvent

    /** 最大位移配置为 0，画面无可漂移。 */
    data class MaxZero(val nowMs: Long) : BlankEvent

    /** 阻尼取值非法（负千分比或超量程）。 */
    data class DampingIllegal(val damping: Int, val nowMs: Long) : BlankEvent

    /** 通用解析通道：按分类与明细落态，便于其他来源接入。 */
    data class Resolve(
        val kind: BlankKind,
        val detail: String,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空空态结果。 */
    data object Reset : BlankEvent
}

/** 处置标记：[PLAIN] 原样采纳；[CLAMPED] 取值越界已钳制；[INVALID] 未识别分类；[DEGRADED] 附带降级明细。 */
enum class BlankVerdict { PLAIN, CLAMPED, INVALID, DEGRADED }

/**
 * 宿主四态封闭集合：
 * [Ready] 尚未判定任何空态的初始态；
 * [Degraded] 已知空态但附带降级明细；
 * [Empty] 命中三种已知空态之一；
 * [Failed] 分类未识别，无法出文案。
 */
sealed interface BlankStage {
    data object Ready : BlankStage
    data object Degraded : BlankStage
    data object Empty : BlankStage
    data object Failed : BlankStage
}
