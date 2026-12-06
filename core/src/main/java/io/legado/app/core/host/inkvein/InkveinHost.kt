package io.legado.app.core.host.inkvein

import io.legado.app.core.host.inkvein.InkveinEvent
import io.legado.app.core.host.inkvein.InkveinMark
import io.legado.app.core.host.inkvein.InkveinStage
import io.legado.app.core.host.inkvein.InkveinState
import io.legado.app.core.host.inkvein.InkveinStats
import io.legado.app.core.host.inkvein.Vein

/**
 * 墨脉状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，种子归一与脉线生成
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seed < 0 取绝对值计 wrapped；seed 为 0 按 1 处理计 invalid。
 * - ② density 钳到 [1, 12]（脉线根数），越界计 clamped。
 * - ③ veins 的 branch 从 0 递增、恒小于 density。
 * - ④ length 钳到 [0.1, 1]，越界计 clamped。
 * - ⑤ 同一 seed + density 重复生成结果幂等。
 * - ⑥ 四态 Ready / Degraded（有 wrapped / invalid / clamped）/ Empty（未设种子）/ Failed。
 */
class InkveinHost {

    private companion object {
        /** 密度下限（判据②）。 */
        const val DENSITY_MIN = 1

        /** 密度上限（判据②）。 */
        const val DENSITY_MAX = 12

        /** 脉长下限（判据④）。 */
        const val LENGTH_MIN = 0.1f

        /** 脉长上限（判据④）。 */
        const val LENGTH_MAX = 1f

        /** 未设种子的内部标记值。 */
        const val SEED_UNSET = 0

        /** 零种子回落值（判据①）。 */
        const val SEED_FALLBACK = 1

        /** 缺省密度：未显式设密度时的脉线根数。 */
        const val DEFAULT_DENSITY = 6

        /** 伪随机乘子一（仅用于确定性脉长，非加密随机）。 */
        const val HASH_A = 9301

        /** 伪随机乘子二（仅用于确定性脉长，非加密随机）。 */
        const val HASH_B = 49297

        /** 伪随机加数（仅用于确定性脉长，非加密随机）。 */
        const val HASH_C = 233280
    }

    /** 当前墨脉快照（不可变，外部只读）。 */
    var state: InkveinState = InkveinState(veins = emptyList(), seed = SEED_UNSET)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkveinStage = InkveinStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkveinMark = InkveinMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkveinStats = InkveinStats.Empty
        private set

    /** 生效种子；0 表示未设种子。 */
    private var seed: Int = SEED_UNSET

    /** 当前密度（脉线根数）。 */
    private var density: Int = DEFAULT_DENSITY

    /** 当前脉序列。 */
    private var veins: List<Vein> = emptyList()

    /** 降级置位：发生过 wrapped / invalid / clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkveinEvent): InkveinState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkveinEvent.SetSeed -> onSetSeed(event.seed)
            is InkveinEvent.SetDensity -> onSetDensity(event.density)
            is InkveinEvent.Reset -> onReset()
        }
    }

    private fun onSetSeed(rawSeed: Int): InkveinState {
        if (stage == InkveinStage.Failed) {
            return reject()
        }

        var wrapped = false
        var invalid = false
        val effective = when {
            rawSeed < 0 -> {
                wrapped = true
                -rawSeed
            }
            rawSeed == SEED_UNSET -> {
                invalid = true
                SEED_FALLBACK
            }
            else -> rawSeed
        }
        seed = effective
        regenerate()

        if (wrapped) {
            degraded = true
            stats = stats.copy(wrappedCount = stats.wrappedCount + 1)
        }
        if (invalid) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        lastMark = when {
            wrapped -> InkveinMark.WRAPPED
            invalid -> InkveinMark.INVALID
            else -> InkveinMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDensity(rawDensity: Int): InkveinState {
        if (stage == InkveinStage.Failed) {
            return reject()
        }

        val clamped = rawDensity < DENSITY_MIN || rawDensity > DENSITY_MAX
        density = rawDensity.coerceIn(DENSITY_MIN, DENSITY_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkveinMark.CLAMPED
        } else {
            lastMark = InkveinMark.PLAIN
        }
        if (seed != SEED_UNSET) {
            regenerate()
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun regenerate() {
        var lengthClamped = 0
        val built = ArrayList<Vein>(density)
        for (branch in 0 until density) {
            val rawLength = rawLength(seed, branch)
            val isClamped = rawLength < LENGTH_MIN || rawLength > LENGTH_MAX
            if (isClamped) {
                lengthClamped += 1
            }
            val length = rawLength.coerceIn(LENGTH_MIN, LENGTH_MAX)
            built.add(Vein(branch = branch, length = length, seed = seed))
        }
        veins = built
        if (lengthClamped > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + lengthClamped)
        }
    }

    /** 确定性脉长：同一 seed + branch 恒得同一原值，保证重复生成幂等（判据⑤）。 */
    private fun rawLength(seedValue: Int, branch: Int): Float {
        val hash = (seedValue * HASH_A + branch * HASH_B + branch * branch + HASH_C) and 0x7fffffff
        val scaled = hash % 1000
        return scaled.toFloat() / 1000f
    }

    private fun onReset(): InkveinState {
        seed = SEED_UNSET
        density = DEFAULT_DENSITY
        veins = emptyList()
        degraded = false
        stage = InkveinStage.Empty
        reason = null
        lastMark = InkveinMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkveinStage.Failed) {
            return
        }
        stage = when {
            veins.isEmpty() -> InkveinStage.Empty
            degraded -> InkveinStage.Degraded
            else -> InkveinStage.Ready
        }
    }

    private fun reject(): InkveinState {
        lastMark = InkveinMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): InkveinState {
        state = InkveinState(veins = veins, seed = seed)
        return state
    }
}
