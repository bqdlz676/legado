package io.legado.app.core.host.inkarchil

import io.legado.app.core.host.inkarchil.FiberSample
import io.legado.app.core.host.inkarchil.InkarchilEvent
import io.legado.app.core.host.inkarchil.InkarchilMark
import io.legado.app.core.host.inkarchil.InkarchilStage
import io.legado.app.core.host.inkarchil.InkarchilState
import io.legado.app.core.host.inkarchil.InkarchilStats

/**
 * 纤维取样迁移器（纯 JVM，可单测）：随机仅来自包内自写线性同余，不读系统时钟。
 * 判据①种子坐标经两轮 LCG 混合，同输入必同结果；②强度恒落 0–1；③坐标扰动强度变化；
 * ④换种子强度变化；⑤超容量裁最旧；⑥Ready/Degraded/Empty/Failed 四态分流。
 */
class InkarchilHost {

    /** 当前取样快照（不可变，外部只读）。 */
    var state: InkarchilState = InkarchilState(
        samples = emptyList(),
        lastStrength = 0f,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkarchilStage = InkarchilStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkarchilMark = InkarchilMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkarchilStats = InkarchilStats.Empty
        private set

    /** 是否出现过 trimmed；一旦出现持续保持 Degraded。 */
    private var degradedSeen: Boolean = false

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: InkarchilEvent): InkarchilState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkarchilEvent.Sample -> onSample(event.seed, event.x, event.y)
            is InkarchilEvent.Reset -> onReset()
        }
    }

    private fun onSample(seed: Long, x: Int, y: Int): InkarchilState {
        // 非法路径：坐标超出织网范围拒绝，不写入取样序列。
        if (x < COORD_LIMIT_NEG || x > COORD_LIMIT || y < COORD_LIMIT_NEG || y > COORD_LIMIT) {
            lastMark = InkarchilMark.REJECTED
            degradedSeen = true
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        val strength = strength(seed = seed, x = x, y = y)
        val kept = state.samples.toMutableList()
        kept.add(FiberSample(seed = seed, x = x, y = y, strength = strength))
        var trimmed = false
        // 判据⑤：超容量裁最旧。
        if (kept.size > MAX_SAMPLES) {
            kept.removeAt(0)
            trimmed = true
            degradedSeen = true
        }
        state = state.copy(samples = kept, lastStrength = strength)
        lastMark = if (trimmed) InkarchilMark.TRIMMED else InkarchilMark.PLAIN
        if (trimmed) {
            stats = stats.copy(trimmedCount = stats.trimmedCount + 1)
        }
        stats = stats.copy(sampledCount = stats.sampledCount + 1)
        refreshStage()
        return state
    }

    private fun onReset(): InkarchilState {
        state = InkarchilState(samples = emptyList(), lastStrength = 0f)
        lastMark = InkarchilMark.CLEARED
        refreshStage()
        return state
    }

    /**
     * 包内可复算的强度函数：两轮线性同余混合，取高 32 位归一到 0–1。
     * 纯函数无副作用，测试可跨 Host 实例比对。
     */
    fun strength(seed: Long, x: Int, y: Int): Float {
        val bits = (hash(seed, x, y) ushr 32) and 0xffffffffL
        return bits / UINT32_SCALE
    }

    /** 种子与坐标混合：先异或坐标分量，再两轮 LCG 推移。 */
    private fun hash(seed: Long, x: Int, y: Int): Long {
        var s = seed xor (x.toLong() * MUL_X) xor (y.toLong() * MUL_Y)
        s = s * LCG_MUL + LCG_INC
        s = s * LCG_MUL + LCG_INC
        return s
    }

    /** 按取样状态与降级标记落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            degradedSeen -> InkarchilStage.Degraded
            state.samples.isEmpty() -> InkarchilStage.Empty
            else -> InkarchilStage.Ready
        }
    }

    companion object {
        /** LCG 乘子与增量（Numerical Recipes / 全周期常量）。 */
        const val LCG_MUL: Long = 6364136223846793005L
        const val LCG_INC: Long = 1442695040888963407L

        /** 坐标分量混入乘子，拉开 x / y 两个方向的差异。 */
        const val MUL_X: Long = 374761393L
        const val MUL_Y: Long = 668265263L

        /** 判据⑤：取样序列容量上界，超出即丢最旧。 */
        const val MAX_SAMPLES: Int = 64

        /** 坐标合法区间（对称 ±2^20），越界拒绝。 */
        const val COORD_LIMIT: Int = 1 shl 20
        const val COORD_LIMIT_NEG: Int = -(1 shl 20)

        /** 32 位无符号整数最大值，用于强度归一。 */
        const val UINT32_SCALE: Float = 4294967295f
    }
}
