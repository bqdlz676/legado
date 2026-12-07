package io.legado.app.core.chapcache.window

/**
 * 前后章预取窗口规划器（纯函数内核，纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：「当前章贴几章邻居、到卷首卷末收多少、目录大跳转后窗口要不要先收窄」是由
 * 锚点拓扑 + 上一轮窗口位置推出的规则判定；本件只出章号清单与留痕标记，不读时钟、不读网络、
 * 不真正发起预取，也不持有缓存实例。件内不 import `android.*`、`androidx.*`、`java.io.*`、
 * `java.time.*`、`kotlinx.coroutines.*`，不记日志、不取随机数。
 *
 * 〔规划口径〕
 * - 到卷末收缩：前侧章号 < 0 截到 0，后侧章号 ≥ 总章数截到末章；越界章不列入清单。
 * - 窗口跳变限制：与上一轮中心章距离 > [maxJump] 时，本轮钳制为两侧各 1 章的窄窗并留痕；
 *   依据是目录跳章 / 长距离回退后读者落点未稳，先贴当前章少量邻居，避免一次性预取一长串
 *   造成流量与内存尖峰；下一轮位置稳定后窗口再放宽。
 * - 确定性：前后侧列表均按章号升序回传；同输入两次规划逐序一致，不依赖哈希表迭代序。
 *
 * 〔集合口径〕只用 `List` 做区间展开与累加，不引入映射表；标准库列表在此处仅作有序容器。
 */
object WindowPlanner {

    /** 跳变超限钳制后的窄窗单侧章数：贴当前章各留 1 章。 */
    const val CLAMPED_NEIGHBORS: Int = 1

    /**
     * 展开一轮窗口；[prev] 为上一轮窗口快照（首轮传 `null`），[maxJump] 为允许的中心章
     * 单轮最大跳变距离（章），负值走拒绝分支。
     */
    fun plan(anchor: WindowAnchor, prev: WindowSpan?, maxJump: Int): WindowVerdict {
        // ① 锚点拓扑非法：总章数非正 / 当前章越界 / 两侧计数为负，窗口无从展开。
        if (!anchor.valid) {
            return WindowVerdict.Rejected(
                "锚点非法：current=${anchor.currentChapter} total=${anchor.totalChapters} " +
                    "before=${anchor.beforeCount} after=${anchor.afterCount}",
            )
        }
        // ② 跳变限制为负：距离阈值无意义；0 是合法的「不允许跨章跳变」。
        if (maxJump < 0) {
            return WindowVerdict.Rejected("跳变限制为负：$maxJump")
        }

        val current = anchor.currentChapter
        val total = anchor.totalChapters

        // 中心跳变距离：首轮无上一轮记 0；距离取绝对值，前后向跳变同口径。
        val centerJump = if (prev == null) 0 else abs(current - prev.currentChapter)
        val jumpClipped = prev != null && centerJump > maxJump

        // 钳制窄窗：两侧各留 [CLAMPED_NEIGHBORS] 章；未超限按请求计数展开。
        val beforeEff = if (jumpClipped) {
            minOf(anchor.beforeCount, CLAMPED_NEIGHBORS)
        } else {
            anchor.beforeCount
        }
        val afterEff = if (jumpClipped) {
            minOf(anchor.afterCount, CLAMPED_NEIGHBORS)
        } else {
            anchor.afterCount
        }

        // 前侧收缩：下界截到 0；请求上邻越出卷首即留 clippedHead。
        val headLo = maxOf(0, current - beforeEff)
        val before = (headLo until current).toList()
        val clippedHead = current - beforeEff < 0

        // 后侧收缩：上界截到末章；请求下邻越出卷末即留 clippedTail。
        val tailHi = minOf(total - 1, current + afterEff)
        val after = ((current + 1)..tailHi).toList()
        val clippedTail = current + afterEff >= total

        return WindowVerdict.Planned(
            span = WindowSpan(currentChapter = current, before = before, after = after),
            clippedHead = clippedHead,
            clippedTail = clippedTail,
            jumpClipped = jumpClipped,
            centerJump = centerJump,
        )
    }

    /** 章号距离绝对值；内联避免在比较处引入额外开销。 */
    private fun abs(value: Int): Int = if (value < 0) -value else value
}
