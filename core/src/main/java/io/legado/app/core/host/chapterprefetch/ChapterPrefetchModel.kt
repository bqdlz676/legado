package io.legado.app.core.host.chapterprefetch

/**
 * 章节预取状态机模型（包 A）。
 *
 * 解决什么：阅读停在某一章时，阅读器需要提前把前后窗口内的章节正文拉好，翻页 / 跳章时
 * 不再等待网络与解析。本件只收口「预取哪些章、谁在飞、谁失败了、谁永久跳过」的纯数据
 * 与事件契约；不接触网络、磁盘、UI 与系统时钟，全部推进由外部事件携带的章节下标驱动。
 *
 * 口径（对齐派单判据）：
 * - 窗口前后各 [WINDOW_PREV] / [WINDOW_NEXT] 章，越界章节不入队；
 * - 队列优先级序固定为 center+1 > center-1 > center+2 > center-2，顺序确定可复现；
 * - 在飞并发上限 [MAX_INFLIGHT]，满员不取新任务；
 * - 同一章连续失败 [FAIL_LIMIT] 次后永久跳过；
 * - 已加载 / 已在队 / 在飞 / 已跳过的章不重复入队；
 * - 宿主四态：Ready / Degraded（有失败待重试）/ Empty（尚无待预取）/ Failed。
 */

/**
 * 预取状态快照（不可变，外部只读）。
 *
 * @property center 当前阅读章下标；-1 表示尚未设章（Empty 态）。
 * @property windowPrev 向前窗口大小（本包恒为 2）。
 * @property windowNext 向后窗口大小（本包恒为 2）。
 * @property queued 等待派发的章节下标，按固定优先级序排列。
 * @property loaded 已经成功加载的章节下标集合。
 * @property inflight 在飞章节数量。
 * @property failCount 各章连续失败次数；未到跳过阈值的章留在重试池。
 */
data class PrefetchState(
    val center: Int,
    val windowPrev: Int,
    val windowNext: Int,
    val queued: List<Int>,
    val loaded: Set<Int>,
    val inflight: Int,
    val failCount: Map<Int, Int>,
) {

    companion object {
        /** 空快照：未设章、无队列、无在飞。 */
        val Empty: PrefetchState = PrefetchState(
            center = -1,
            windowPrev = WINDOW_PREV,
            windowNext = WINDOW_NEXT,
            queued = emptyList(),
            loaded = emptySet(),
            inflight = 0,
            failCount = emptyMap(),
        )
    }
}

/** 预取事件封闭集合：阅读侧发动作，迁移规则收口在 [ChapterPrefetchHost]。 */
sealed interface PrefetchEvent {

    /** 切到指定章并告知总章数；总章数非法时进 Failed。 */
    data class SetCenter(val index: Int, val chapterCount: Int) : PrefetchEvent

    /** 向后翻一章：center 进一位并按新中心重建窗口。 */
    data object Next : PrefetchEvent

    /** 向前翻一章：center 退一位并按新中心重建窗口。 */
    data object Prev : PrefetchEvent

    /** 某章正文加载成功。 */
    data class Loaded(val index: Int) : PrefetchEvent

    /** 某章正文加载失败；连续失败达阈值后永久跳过。 */
    data class Failed(val index: Int) : PrefetchEvent

    /** 清空运行态回到 Empty（累计统计不回滚）。 */
    data object Reset : PrefetchEvent
}

/**
 * 宿主显式状态。
 * [Ready] 常规预取中；[Degraded] 存在失败但尚未永久跳过的章（待重试）；
 * [Empty] 尚未设章或当前无任何待预取；[Failed] 输入非法导致不可继续。
 */
enum class PrefetchStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class PrefetchMark {
    PLAIN,
    DEDUP,
    SKIPPED,
    REJECTED,
    INVALID,
}

/** 向前窗口：中心前 2 章。 */
const val WINDOW_PREV: Int = 2

/** 向后窗口：中心后 2 章。 */
const val WINDOW_NEXT: Int = 2

/** 在飞并发上限：满员时队列里的章不再派发。 */
const val MAX_INFLIGHT: Int = 2

/** 连续失败达到此次数后永久跳过该章。 */
const val FAIL_LIMIT: Int = 3
