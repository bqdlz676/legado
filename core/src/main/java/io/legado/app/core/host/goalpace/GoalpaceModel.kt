package io.legado.app.core.host.goalpace

/**
 * 目标配速输入：年内目标册数、已读册数、剩余天数、每册平均页数、每日常规可投页数。
 *
 * 为什么把页数口径显式成入参：配速是纯算法，不碰书架真实页数；册数换算成页数
 * 必须有一个稳定的册均页数作除数，缺了它每日页数就无从算起。
 *
 * @param goalBooks 年内目标读完册数；合法区间 [0, 500]
 * @param finishedBooks 年内已读完册数；合法区间 [0, 500]
 * @param remainingDays 距年末剩余天数；合法区间 [0, 366]
 * @param pagesPerBook 每册平均页数；合法区间 [1, 2000]
 * @param baselineDailyPages 用户每日常规可投入页数；合法区间 [0, 2000]
 */
data class PaceTarget(
    val goalBooks: Int,
    val finishedBooks: Int,
    val remainingDays: Int,
    val pagesPerBook: Int,
    val baselineDailyPages: Int,
)

/**
 * 配速只读快照：缺口册数、每日应读页数、富余册数、是否在轨。
 *
 * @param target 当前目标；null 表示尚未设定目标
 * @param needBooks 还需读完册数；已读超目标时归 0
 * @param pagesPerDay 剩余天数内摊平后的每日应读页数（向上取整）
 * @param slackBooks 富余册数：按常规日投入可读完册数减去缺口册数；正为富余，负为缺口
 * @param onTrack 是否在轨：富余册数非负
 */
data class PaceState(
    val target: PaceTarget?,
    val needBooks: Int,
    val pagesPerDay: Int,
    val slackBooks: Int,
    val onTrack: Boolean,
)

/**
 * 目标配速状态机输入事件封闭集合。
 *
 * 视觉层只把目标设定与进度刷新翻译成这些事件；换算口径全部收口在
 * [GoalpaceHost]，外部不得就地改快照。
 */
sealed interface GoalpaceEvent {

    /** 设定 / 修改配速目标；越界字段由 Host 钳制或驳回。 */
    data class SetTarget(
        val target: PaceTarget,
    ) : GoalpaceEvent

    /** 只刷新已读册数与剩余天数；未设目标时驳回。 */
    data class Refresh(
        val finishedBooks: Int,
        val remainingDays: Int,
    ) : GoalpaceEvent

    /** 复位：回到未设定目标的初始态；累计统计不清零。 */
    data object Reset : GoalpaceEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class GoalpaceMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class GoalpaceStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
