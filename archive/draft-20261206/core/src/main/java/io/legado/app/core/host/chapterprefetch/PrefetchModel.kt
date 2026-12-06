package io.legado.app.core.host.chapterprefetch

/**
 * 章节预取调度模型（W565 · 纯 JVM 纯数据）。
 *
 * 解决什么：阅读停在某一章时，调度层需要给出「提前拉哪几章」的确定性候选清单；
 * 本件只收口候选条目、触发原因与前后窗口口径，不接触网络、磁盘、UI、协程与系统时钟。
 *
 * 边界口径：下标一律为全量章节下标；越界章节由 Host 剔除，Model 不做校验。
 */

/**
 * 一条预取候选。
 *
 * @property chapterIndex 待预取章节的全量下标。
 * @property priority 调度优先级；常规翻页由近及远 1..n，数值越小越先拉；跳跃重建统一归 0。
 * @property reason 触发来源：向前翻 / 向后翻 / 跳章 / 预热。
 */
data class PrefetchRequest(
    val chapterIndex: Int,
    val priority: Int,
    val reason: PrefetchReason,
)

/** 预取触发原因封闭集合；[Warmup] 为冷启动预热预留，本层 Host 暂不派发。 */
enum class PrefetchReason {
    /** 向后阅读方向（当前章之后）。 */
    Forward,

    /** 向前回读方向（当前章之前）。 */
    Backward,

    /** 目录跳转后重建窗口。 */
    Jump,

    /** 冷启动 / 进场预热。 */
    Warmup,
}

/**
 * 预取窗口：以当前章为中心，向前回看 [behind] 章、向后预取 [ahead] 章。
 *
 * @property behind 回看窗口大小（当前章之前）。
 * @property ahead 前瞻窗口大小（当前章之后）。
 */
data class PrefetchWindow(
    val behind: Int,
    val ahead: Int,
)

/**
 * 默认窗口：回看 1 章、前瞻 3 章。
 * 为什么取 3：阅读方向是主路径，前瞻多留以覆盖连续翻页；回看仅补一章防短暂回退。
 */
fun defaultWindow(): PrefetchWindow = PrefetchWindow(behind = 1, ahead = 3)
