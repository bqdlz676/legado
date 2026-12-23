package io.legado.app.ui.config.diag.bridge

import io.legado.app.core.host.reviewthread.ReviewthreadEvent
import io.legado.app.core.host.reviewthread.ReviewthreadHost
import io.legado.app.core.host.reviewthread.ThreadMark
import io.legado.app.core.host.reviewthread.ThreadPost
import io.legado.app.ui.config.diag.DiagBlock

/**
 * 楼层还原 app ↔ core 接线桥（纯 JVM）。
 *
 * 职责：把扁平帖子列表与折叠阈值翻译成 core [ReviewthreadHost.dispatch] 建楼事件；
 * 深度递推 / 孤根落位 / 重复剔除 / 环链打断收口在 core，本桥只回读森林快照与统计。
 */
class ReviewthreadBridge(
    private val host: ReviewthreadHost = ReviewthreadHost(),
) {

    /** 按引用关系整批还原楼层；foldThreshold 为折叠深度阈值。 */
    fun build(posts: List<ThreadPost>, foldThreshold: Int, nowMs: Long) {
        host.dispatch(ReviewthreadEvent.Build(posts, foldThreshold, nowMs))
    }

    /** 复位：清空森林，累计统计不清零。 */
    fun reset() {
        host.dispatch(ReviewthreadEvent.Reset)
    }

    /** 当前 core 显式状态名。 */
    fun stageName(): String = host.stage.name

    /** 本包无独立 reason 字段；异常标记经 lastMark 回读，空态返回空串。 */
    fun reason(): String = when (host.lastMark) {
        ThreadMark.DUPLICATE -> "存在重复 id 已剔除"
        ThreadMark.DEGRADED -> "存在孤根或环引用"
        else -> ""
    }

    /** 最近一次处置标记。 */
    fun lastMark(): String = host.lastMark.name

    /** 累计统计只读快照。 */
    fun stats(): Map<String, Long> =
        host.stats.snapshot().mapValues { it.value.toLong() }

    /** 收口为面板只读视图模型。 */
    fun diag(): DiagBlock {
        val forest = host.state
        val summary = if (forest.nodes.isEmpty()) {
            "尚未建楼"
        } else {
            "节点 ${forest.nodes.size} · 最深 ${forest.maxDepth} · 根 ${forest.rootCount} · 折叠 ${forest.foldedCount}"
        }
        return DiagBlock(
            hostKey = "reviewthread",
            title = "楼层还原",
            stage = stageName(),
            reason = reason(),
            summary = summary,
            stats = stats(),
        )
    }
}
