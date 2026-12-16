package io.legado.app.core.text.layout.navstack

/**
 * 导航栈统计只读快照。
 *
 * @property pushCount 压栈次数（含未入栈的重复 / 非法尝试）。
 * @property backCount 后退调用次数。
 * @property forwardCount 前进调用次数。
 * @property invalidCount 非法跳转点跳过次数。
 * @property assumedCount 口径回落次数：未知来源归 LINK、容量回落默认值。
 * @property clampedCount 负偏移钳 0 次数。
 * @property trimmedCount 超容量丢弃最旧条目次数。
 * @property dupPushCount 与栈顶相同未重复压入次数。
 * @property emptyStackCount 空栈操作返回次数。
 * @property poppedCount 后退 / 前进成功弹出次数。
 * @property selfLoopCount 后退到原处（目标与当前点相同）次数。
 * @property exhaustedCount 连续前进到空栈后再前进一次的次数。
 * @property maxDepth 历次采样总深（back + forward）最大值。
 * @property averageDepth 历次采样总深均值；无采样记 0.0。
 * @property trimmedOldestCount 被丢弃的最旧条目总数。
 */
data class NavStackStatsSnapshot(
    val pushCount: Int,
    val backCount: Int,
    val forwardCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val trimmedCount: Int,
    val dupPushCount: Int,
    val emptyStackCount: Int,
    val poppedCount: Int,
    val selfLoopCount: Int,
    val exhaustedCount: Int,
    val maxDepth: Int,
    val averageDepth: Double,
    val trimmedOldestCount: Int,
)

/**
 * 导航栈记账计数器；对外只暴露只读快照，计数不可就地回改。
 *
 * 为什么统计与裁决分离：压、退、进三处各有入口，分散自报会让口径漂移；
 * 单一计数器集中收口，供调试、回执与「后退可用层数」提示同源取数。
 */
class NavStackStats {

    private var _pushCount = 0
    private var _backCount = 0
    private var _forwardCount = 0
    private var _invalidCount = 0
    private var _assumedCount = 0
    private var _clampedCount = 0
    private var _trimmedCount = 0
    private var _dupPushCount = 0
    private var _emptyStackCount = 0
    private var _poppedCount = 0
    private var _selfLoopCount = 0
    private var _exhaustedCount = 0
    private var _trimmedOldestCount = 0

    private var _maxDepth = 0
    private var _depthSum = 0L
    private var _depthSamples = 0L

    /** 上一次前进成功弹出：用于区分首次无路可进与耗尽后再进。 */
    private var _lastForwardPopped = false

    /** 压栈调用一次。 */
    fun recordPush() { _pushCount += 1 }

    /** 后退调用一次。 */
    fun recordBack() { _backCount += 1 }

    /** 前进调用一次。 */
    fun recordForward() { _forwardCount += 1 }

    /** 非法输入跳过一次。 */
    fun recordInvalid() { _invalidCount += 1 }

    /** 口径回落一次（来源归 LINK 或容量回落默认值）。 */
    fun recordAssumed() { _assumedCount += 1 }

    /** 负偏移钳 0 一次。 */
    fun recordClamped() { _clampedCount += 1 }

    /** 超容量丢弃一条最旧；条目数并入丢弃总数。 */
    fun recordTrimmed(dropped: Int) {
        if (dropped <= 0) return
        _trimmedCount += 1
        _trimmedOldestCount += dropped
    }

    /** 重复压栈一次。 */
    fun recordDupPush() { _dupPushCount += 1 }

    /** 空栈返回一次。 */
    fun recordEmptyStack() { _emptyStackCount += 1 }

    /** 后退 / 前进成功弹出一次。 */
    fun recordPopped() { _poppedCount += 1 }

    /** 后退到原处一次。 */
    fun recordSelfLoop() { _selfLoopCount += 1 }

    /** 连续耗尽再前进一次。 */
    fun recordExhausted() { _exhaustedCount += 1 }

    /**
     * 前进落空前记账。
     * @return true 表示本次应记为 exhausted（此前刚成功前进过，路径已耗尽）。
     */
    fun noteForwardEmpty(): Boolean {
        val exhausted = _lastForwardPopped
        _lastForwardPopped = false
        return exhausted
    }

    /** 前进成功出栈，标记本轮尚有可前进路径。 */
    fun noteForwardOk() { _lastForwardPopped = true }

    /** 采样一次当前总深；供最大深与均值口径。 */
    fun sampleDepth(back: List<Stop>, forward: List<Stop>) {
        val depth = back.size + forward.size
        if (depth > _maxDepth) _maxDepth = depth
        _depthSum += depth.toLong()
        _depthSamples += 1
    }

    /** 只读快照。 */
    fun snapshot(): NavStackStatsSnapshot {
        val average = if (_depthSamples > 0) _depthSum.toDouble() / _depthSamples else 0.0
        return NavStackStatsSnapshot(
            pushCount = _pushCount,
            backCount = _backCount,
            forwardCount = _forwardCount,
            invalidCount = _invalidCount,
            assumedCount = _assumedCount,
            clampedCount = _clampedCount,
            trimmedCount = _trimmedCount,
            dupPushCount = _dupPushCount,
            emptyStackCount = _emptyStackCount,
            poppedCount = _poppedCount,
            selfLoopCount = _selfLoopCount,
            exhaustedCount = _exhaustedCount,
            maxDepth = _maxDepth,
            averageDepth = average,
            trimmedOldestCount = _trimmedOldestCount,
        )
    }
}
