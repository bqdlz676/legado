package io.legado.app.core.host.readpos

/**
 * 阅读位置与翻页步进状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的标记与状态枚举，不引用 readprogress / readrestore 两包（siblingFree）。
 */

/**
 * 位置快照。
 *
 * @property chapterIndex 当前章节下标；-1 表示尚未设章节（Empty 态）。
 * @property pageInChapter 章内页下标，合法域 [0, pageCount - 1]。
 * @property pageCount 本章总页数；>0 为已知；<0 为页数缺失（退化按 1 处理）；0 为非法空章。
 */
data class PosState(
    val chapterIndex: Int,
    val pageInChapter: Int,
    val pageCount: Int,
)

/** 事件封闭集合：阅读侧发动作，迁移规则收口在 [ReadPosHost]。 */
sealed interface PosEvent {
    /** 切到指定章节并给出本章页数；页数缺失 / 非法的判定见 Host。 */
    data class SetChapter(val index: Int, val pageCount: Int) : PosEvent

    /** 向后翻一页；章末不自动跨章（跨章由上层决定）。 */
    data object NextPage : PosEvent

    /** 向前翻一页；章首不向跨章方向回退。 */
    data object PrevPage : PosEvent

    /** 直接跳到章内指定页；非法页不动作。 */
    data class JumpPage(val page: Int) : PosEvent

    /** 数据源报缺 / 报错，携带原因。 */
    data class DataMissing(val reason: String) : PosEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规步进；[CLAMPED] 位置越界被钳在边界内；[INVALID] 非法输入 / 空态翻页不动作。
 */
enum class PosMark { PLAIN, CLAMPED, INVALID }

/** 宿主四态：Ready / Degraded（页数缺失已按 1 处理）/ Empty（未设章节）/ Failed（携带 reason）。 */
enum class PosStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
