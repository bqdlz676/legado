package io.legado.app.core.host.bracketblank

/**
 * 书档托架 · 空态模型（纯 JVM 纯数据，不持有 UI / 平台类型，不引用其他 host 包）。
 *
 * 主题口径：书厚为 0 / 档距非法 / 书高为 0 三种空态 → 文案键 + 建议。
 * 本包独立声明自己的空态分类与状态封闭集合；时间由事件入参 nowMs 带入，宿主不读系统时钟。
 */

/** 空态分类：书厚为零 / 档距非法 / 书高为零 / 未识别。 */
enum class BlankKind {
    THICKNESS_ZERO,
    GAP_ILLEGAL,
    HEIGHT_ZERO,
    UNKNOWN,
}

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property kind 空态分类。
 * @property textKey 文案键，供资源层取展示文案；无可用文案时为空串。
 * @property suggestion 面向用户的处置建议。
 * @property detail 附加诊断明细（如非法档距取值）；无明细时为空串。
 */
data class BlankState(
    val kind: BlankKind,
    val textKey: String,
    val suggestion: String,
    val detail: String,
)

/**
 * 事件封闭集合：托架侧推入空态来源，收口规则全部落在 [BlankHost]。
 * 时间一律由调用方以 [nowMs] 入参带入，宿主内部不读系统时钟。
 */
sealed interface BlankEvent {

    /** 书厚为零（量厚读数缺失或书脊厚度为 0）。 */
    data class ThicknessZero(val nowMs: Long) : BlankEvent

    /** 档距非法（≤0 或超出有效量程）。 */
    data class GapIllegal(val gap: Int, val nowMs: Long) : BlankEvent

    /** 书高为零（量高读数缺失或书脊高度为 0）。 */
    data class HeightZero(val nowMs: Long) : BlankEvent

    /** 通用解析通道：按分类与明细落态，便于其他来源接入。 */
    data class Resolve(
        val kind: BlankKind,
        val detail: String,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空空态结果。 */
    data object Reset : BlankEvent
}

/** 处置标记：[PLAIN] 原样采纳；[INVALID] 非法输入；[DEGRADED] 附带降级明细。 */
enum class BlankVerdict { PLAIN, INVALID, DEGRADED }

/**
 * 宿主四态封闭集合：
 * [Ready] 尚未判定任何空态的初始态；[Degraded] 已知空态但附带降级明细；
 * [Empty] 命中三种已知空态之一；[Failed] 分类未识别，无法出文案。
 */
sealed interface BlankStage {
    data object Ready : BlankStage
    data object Degraded : BlankStage
    data object Empty : BlankStage
    data object Failed : BlankStage
}
