package io.legado.app.core.host.audioresume

/**
 * 有声书续听点计算模型：纯 JVM 纯数据，不持有 UI / 平台类型；
 * 本包独立声明记录、快照、事件与四态，不引用其他 host 包。
 *
 * 裁决口径：给定上次位置、章节长度与已播时长算出恢复点；
 * 位置越界钳制到章内；本章读完跳到下一章起点。
 */

/** 续听上下文：全册章节数与单章时长。 */
data class ResumeContext(
    val chapterCount: Int,
    val chapterLengthMs: Long,
)

/**
 * 续听落点（不可变，外部只读）。
 *
 * @property advanced 是否因本章读完而跳到下一章起点。
 */
data class ResumePoint(
    val chapterIndex: Int,
    val offsetMs: Long,
    val advanced: Boolean,
)

/** 宿主快照（不可变，外部只读）；未载上下文时为零值占位。 */
data class ResumeState(
    val point: ResumePoint,
    val chapterCount: Int,
    val chapterLengthMs: Long,
    val loaded: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [AudioresumeHost]。 */
sealed interface ResumeEvent {
    /** 载入章节上下文；非法计数落 Failed，不抛异常。 */
    data class LoadContext(
        val chapterCount: Int,
        val chapterLengthMs: Long,
    ) : ResumeEvent

    /** 计算一次续听落点；给出章下标、上次位置与已播时长。 */
    data class Resume(
        val chapterIndex: Int,
        val lastPositionMs: Long,
        val playedMs: Long,
    ) : ResumeEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : ResumeEvent
}

/** 收口标记：PLAIN 常规；CLAMPED 越界钳制；ADVANCED 读完跳下一章；INVALID 非法；EMPTY 未载上下文。 */
enum class ResumeMark {
    PLAIN,
    CLAMPED,
    ADVANCED,
    INVALID,
    EMPTY,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 发生过钳制；[Empty] 未载上下文；[Failed] 参数非法。
 */
sealed interface ResumeStage {

    data object Ready : ResumeStage

    data object Degraded : ResumeStage

    data object Empty : ResumeStage

    data object Failed : ResumeStage
}
