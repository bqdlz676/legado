package io.legado.app.core.host.skinblend

import io.legado.app.core.host.skinblend.BlendEvent
import io.legado.app.core.host.skinblend.BlendMark
import io.legado.app.core.host.skinblend.BlendResult
import io.legado.app.core.host.skinblend.BlendSpec
import io.legado.app.core.host.skinblend.BlendStage
import io.legado.app.core.host.skinblend.BlendState
import io.legado.app.core.host.skinblend.SkinblendStats
import kotlin.math.roundToInt

/**
 * 皮肤混算状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，权重钳制与
 * 通道收口规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不取系统时钟、
 * 不依赖平台类型，时间一律走 nowMs 入参）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 权重 0 必须精确回原色 A，三通道逐字相等。
 * - ② 权重 1 必须精确回原色 B，三通道逐字相等。
 * - ③ 每通道输出钳到 [0, 255]，打包回 0xRRGGBB。
 * - ④ 权重越界钳回 [0, 1]，计 weightClamped。
 * - ⑤ 混算按通道线性插值，0.5 权重即两色通道均值。
 * - ⑥ 四态 Ready / Degraded（发生过钳制）/ Empty（尚无混算）/ Failed。
 */
class SkinblendHost {

    private companion object {

        /** 合法打包色值上界：0xFFFFFF。 */
        const val COLOR_MASK = 0xFFFFFF

        /** 通道上界。 */
        const val CHANNEL_MAX = 255
    }

    /** 当前混算快照（不可变，外部只读）。 */
    var state: BlendState = BlendState(entries = emptyList(), totalMixes = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BlendStage = BlendStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlendMark = BlendMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SkinblendStats = SkinblendStats.Empty
        private set

    /** 已接受的混算结果序列。 */
    private var entries: List<BlendResult> = emptyList()

    /** 降级置位：发生过权重或通道钳制即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BlendEvent): BlendState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlendEvent.Mix -> onMix(event.a, event.b, event.weight, event.nowMs)
            is BlendEvent.Reset -> onReset()
        }
    }

    private fun onMix(a: Int, b: Int, weight: Float, nowMs: Long): BlendState {
        if (stage == BlendStage.Failed) {
            return reject("已处于 Failed 态，事件拒入")
        }
        if (!weight.isFinite()) {
            stage = BlendStage.Failed
            reason = "权重为非有限（NaN 或 ±∞），无法参与混算"
            lastMark = BlendMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return publish()
        }
        if (!isPackedColor(a) || !isPackedColor(b)) {
            return reject("打包色值越界，须落在 [0, 0xFFFFFF]")
        }

        val spec = BlendSpec(a = a, b = b, weight = weight, nowMs = nowMs)
        val weightClamped = spec.weight < 0f || spec.weight > 1f
        val safeWeight = spec.weight.coerceIn(0f, 1f)

        val aChannels = decode(a)
        val bChannels = decode(b)
        val raw = IntArray(3)
        for (channel in 0 until 3) {
            raw[channel] = linearMix(aChannels[channel], bChannels[channel], safeWeight)
        }
        val channelClamped = raw.any { it < 0 || it > CHANNEL_MAX }
        val safe = raw.map { it.coerceIn(0, CHANNEL_MAX) }
        val packed = (safe[0] shl 16) or (safe[1] shl 8) or safe[2]

        val mark = when {
            weightClamped -> BlendMark.WEIGHT_CLAMPED
            channelClamped -> BlendMark.CHANNEL_CLAMPED
            else -> BlendMark.PLAIN
        }
        val result = BlendResult(
            red = safe[0],
            green = safe[1],
            blue = safe[2],
            packed = packed,
            weight = safeWeight,
            mark = mark,
        )
        entries = entries + result
        lastMark = mark

        if (weightClamped) {
            degraded = true
            stats = stats.copy(weightClampedCount = stats.weightClampedCount + 1)
        }
        if (channelClamped) {
            degraded = true
            stats = stats.copy(channelClampedCount = stats.channelClampedCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BlendState {
        entries = emptyList()
        degraded = false
        stage = BlendStage.Empty
        reason = ""
        lastMark = BlendMark.PLAIN
        return publish()
    }

    private fun linearMix(aChannel: Int, bChannel: Int, weight: Float): Int {
        if (weight == 0f) {
            return aChannel
        }
        if (weight == 1f) {
            return bChannel
        }
        val mixed = (1f - weight) * aChannel.toFloat() + weight * bChannel.toFloat()
        return mixed.roundToInt()
    }

    private fun decode(packed: Int): IntArray {
        val red = (packed ushr 16) and 0xFF
        val green = (packed ushr 8) and 0xFF
        val blue = packed and 0xFF
        return intArrayOf(red, green, blue)
    }

    private fun isPackedColor(packed: Int): Boolean = packed in 0..COLOR_MASK

    private fun refreshStage() {
        if (stage == BlendStage.Failed) {
            return
        }
        stage = when {
            entries.isEmpty() -> BlendStage.Empty
            degraded -> BlendStage.Degraded
            else -> BlendStage.Ready
        }
    }

    private fun reject(message: String): BlendState {
        reason = message
        lastMark = BlendMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        refreshStage()
        return publish()
    }

    private fun publish(): BlendState {
        state = BlendState(entries = entries, totalMixes = entries.size)
        return state
    }
}
