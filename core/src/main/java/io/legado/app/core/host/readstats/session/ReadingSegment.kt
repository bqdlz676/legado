package io.legado.app.core.host.readstats.session

/**
 * 会话段类型封闭集合：为什么用 sealed 而不是普通枚举字符串——段性质只有三种合法取值，
 * 收口在编译期，上层不可能拼出第四个标签；分段器出口与速度估计入参共用同一组取值。
 */
sealed interface SegmentKind {

    /** 段内事件同章、相邻间隔均不超过停顿阈值：连续阅读段。 */
    data object Continuous : SegmentKind

    /** 段间间隔超过停顿阈值（切后台 / 放下手机）：停顿断开后新开的段。 */
    data object Paused : SegmentKind

    /** 落点章号发生变化：章节切换断开后新开的段。 */
    data object ChapterSwitch : SegmentKind
}

/**
 * 一段切好的阅读会话（不可变纯数据）：为什么需要它——分段器把事件流切成段后，速度估计、
 * 时长汇总、里程碑都要按段取进度；段内字段一次算死，外部改不动内部列表。
 *
 * @param order 段序，从 0 起按事件到达顺序编号。
 * @param startMs 段首事件时刻（epoch 毫秒，入参注入）。
 * @param endMs 段末事件时刻；单事件段首尾相同。
 * @param netMs 段内净时长 = endMs - startMs；单事件段为 0，不取负。
 * @param charsRead 段内前进字数；回读（偏移倒退）不计入前进，只记正向差值之和。
 * @param chapterIndex 段内主章号；章节切换段记录新章号。
 * @param kind 本段性质；首段恒为 [SegmentKind.Continuous]。
 */
data class ReadingSegment(
    val order: Int,
    val startMs: Long,
    val endMs: Long,
    val netMs: Long,
    val charsRead: Int,
    val chapterIndex: Int,
    val kind: SegmentKind,
)
