package io.legado.app.core.text.layout.scrolledge

import kotlin.math.abs
import kotlin.math.min

/**
 * 卷轴边框记账：边数、总采样点数、clamped / collapsed / none 次数、
 * 最大边缘偏移、最小可用宽高。统计只读快照，回执不得就地改计数。
 *
 * 〔记账口径〕clamped 汇总参数钳制（振幅 / 频率 / 样本数 / 内距 / 轴头包边 / 卷半径）；
 * collapsed 来自让位后版心塌陷；none 来自不卷的卷边请求；偏移极值取绝对值，
 * 可用宽高取各次让位的最小值，空记录归 0.0，不除零、不抛。
 */
class ScrollEdgeStats {

    private var _edgeCount = 0
    private var _sampleTotal = 0
    private var _clamped = 0
    private var _collapsed = 0
    private var _none = 0
    private var _maxOffset = 0.0
    private var _minUsableW = Double.POSITIVE_INFINITY
    private var _minUsableH = Double.POSITIVE_INFINITY

    /** 记一次起伏取样：钳制次数入账，最大偏移按绝对值回写。 */
    fun recordWave(offset: WaveOffset) {
        if (offset.clamped) _clamped += 1
        _maxOffset = maxOf(_maxOffset, abs(offset.offset))
    }

    /** 记一条边：边数与采样点数累加；轮廓钳制并入 clamped。 */
    fun recordProfile(profile: EdgeProfile, outline: EdgeOutline) {
        _edgeCount += 1
        _sampleTotal += profile.sampleCount
        if (outline.clamped) _clamped += 1
    }

    /** 记一次让位：塌陷入账，可用宽高取最小值；钳制并入 clamped。 */
    fun recordInsets(insets: RodInsets) {
        if (insets.collapsed) _collapsed += 1
        if (insets.clamped) _clamped += 1
        _minUsableW = min(_minUsableW, insets.usableW)
        _minUsableH = min(_minUsableH, insets.usableH)
    }

    /** 记一次卷边请求：null 记 none；成弧则半径钳制并入 clamped。 */
    fun recordCurl(arc: CurlArc?) {
        if (arc == null) {
            _none += 1
        } else if (arc.clamped) {
            _clamped += 1
        }
    }

    /** 只读快照；空记录的最小可用宽高归 0.0。 */
    fun snapshot(): ScrollEdgeStatsSnapshot =
        ScrollEdgeStatsSnapshot(
            edgeCount = _edgeCount,
            sampleTotal = _sampleTotal,
            clamped = _clamped,
            collapsed = _collapsed,
            none = _none,
            maxOffset = _maxOffset,
            minUsableW = if (_minUsableW.isFinite()) _minUsableW else 0.0,
            minUsableH = if (_minUsableH.isFinite()) _minUsableH else 0.0,
        )

    companion object {

        /** 空统计：计数归零，极值归 0.0。 */
        val Empty: ScrollEdgeStatsSnapshot =
            ScrollEdgeStatsSnapshot(
                edgeCount = 0,
                sampleTotal = 0,
                clamped = 0,
                collapsed = 0,
                none = 0,
                maxOffset = 0.0,
                minUsableW = 0.0,
                minUsableH = 0.0,
            )
    }
}

/**
 * 只读统计快照：口径与 [ScrollEdgeStats] 一一对应。
 *
 * @property edgeCount 已记账边数
 * @property sampleTotal 各边采样点数之和
 * @property clamped 参数 / 内距 / 半径被钳制次数
 * @property collapsed 让位后版心塌陷次数
 * @property none 不卷（卷深 <0）次数
 * @property maxOffset 最大边缘偏移绝对值（px）
 * @property minUsableW 各次让位最小可用宽（px）
 * @property minUsableH 各次让位最小可用高（px）
 */
data class ScrollEdgeStatsSnapshot(
    val edgeCount: Int,
    val sampleTotal: Int,
    val clamped: Int,
    val collapsed: Int,
    val none: Int,
    val maxOffset: Double,
    val minUsableW: Double,
    val minUsableH: Double,
)
