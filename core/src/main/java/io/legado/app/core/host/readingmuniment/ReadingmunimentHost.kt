package io.legado.app.core.host.readingmuniment

import kotlin.math.min

/**
 * 阅读契券库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，契箱数与等级
 * 钳制、防护严密折算与锈蚀判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① chestCount 钳到 [1, 80]，越界计 clamped。
 * - ② securityGrade 钳到 [0, 5]，越界计 clamped。
 * - ③ protection = min(1, 契箱/80×0.4 + 等级/5×0.6)，钳到 [0, 1]。
 * - ④ 等级 ≤ 1 且契箱 > 40 时 corroded=true，计 corroded。
 * - ⑤ 同箱同级重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / corroded）/ Empty（未设契箱）/ Failed。
 */
class ReadingmunimentHost {

    private companion object {
        /** 契箱下限（判据①）。 */
        const val CHEST_MIN = 1

        /** 契箱上限（判据①）。 */
        const val CHEST_MAX = 80

        /** 等级下限（判据②）。 */
        const val GRADE_MIN = 0

        /** 等级上限（判据②）。 */
        const val GRADE_MAX = 5

        /** 契箱折算分母：满防护对应契箱 80（判据③）。 */
        const val CHEST_BASE = 80f

        /** 等级折算分母：满防护对应等级 5（判据③）。 */
        const val GRADE_BASE = 5f

        /** 契箱权重（判据③）。 */
        const val CHEST_WEIGHT = 0.4f

        /** 等级权重（判据③）。 */
        const val GRADE_WEIGHT = 0.6f

        /** 防护归一上限（判据③）。 */
        const val PROTECTION_MAX = 1f

        /** 锈蚀等级闸门：等级 ≤ 该值参与锈蚀判定（判据④，含等号）。 */
        const val CORRODE_GRADE_GATE = 1

        /** 锈蚀契箱闸门：契箱严格大于该值参与锈蚀判定（判据④）。 */
        const val CORRODE_CHEST_GATE = 40
    }

    /** 当前契券库快照（不可变，外部只读）。 */
    var state: MunimentState = MunimentState(
        spec = MunimentSpec(chestCount = CHEST_MIN, securityGrade = GRADE_MIN),
        protection = 0f,
        corroded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingmunimentStage = ReadingmunimentStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingmunimentMark = ReadingmunimentMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingmunimentStats = ReadingmunimentStats.Empty
        private set

    /** 当前契箱数（已钳制）。 */
    private var chests: Int = CHEST_MIN

    /** 当前保险等级（已钳制）。 */
    private var grade: Int = GRADE_MIN

    /** 是否已设契箱数（判据⑥ Empty 口径）。 */
    private var chestKnown: Boolean = false

    /** 当前锈蚀标记（快照回读）。 */
    private var corroded: Boolean = false

    /** 当前防护严密（快照回读）。 */
    private var protection: Float = 0f

    /** 上一条原始契箱数；用于判据⑤幂等比对。 */
    private var rawChests: Int? = null

    /** 上一条原始等级；用于判据⑤幂等比对。 */
    private var rawGrade: Int? = null

    /** 降级置位：发生过 clamped / corroded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingmunimentEvent): MunimentState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingmunimentEvent.SetChests -> onSetChests(event.n)
            is ReadingmunimentEvent.SetGrade -> onSetGrade(event.g)
            ReadingmunimentEvent.Reset -> onReset()
        }
    }

    private fun onSetChests(n: Int): MunimentState {
        if (stage == ReadingmunimentStage.Failed) {
            return reject()
        }

        val clamped = n < CHEST_MIN || n > CHEST_MAX
        chests = n.coerceIn(CHEST_MIN, CHEST_MAX)
        val idempotent = rawChests != null && rawGrade != null && rawChests == n && rawGrade == grade
        rawChests = n
        chestKnown = true

        recomputeProtection()
        corroded = isCorroded()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingmunimentMark.CLAMPED
            }
            corroded -> {
                // 锈蚀归属等级维度：契箱事件只回读标记，不重复累计 corrodedCount。
                degraded = true
                lastMark = ReadingmunimentMark.CORRODED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingmunimentMark.IDEMPOTENT
            }
            else -> lastMark = ReadingmunimentMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGrade(g: Int): MunimentState {
        if (stage == ReadingmunimentStage.Failed) {
            return reject()
        }
        // 判据⑥：未设契箱时等级上报被拒，快照保持 Empty。
        if (!chestKnown) {
            return reject()
        }

        val clamped = g < GRADE_MIN || g > GRADE_MAX
        grade = g.coerceIn(GRADE_MIN, GRADE_MAX)
        val idempotent = rawChests != null && rawGrade != null && rawGrade == g && rawChests == chests
        rawGrade = g

        recomputeProtection()
        corroded = isCorroded()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingmunimentMark.CLAMPED
            }
            corroded -> {
                degraded = true
                stats = stats.copy(corrodedCount = stats.corrodedCount + 1)
                lastMark = ReadingmunimentMark.CORRODED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingmunimentMark.IDEMPOTENT
            }
            else -> lastMark = ReadingmunimentMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): MunimentState {
        chests = CHEST_MIN
        grade = GRADE_MIN
        chestKnown = false
        corroded = false
        protection = 0f
        rawChests = null
        rawGrade = null
        degraded = false
        stage = ReadingmunimentStage.Empty
        reason = null
        lastMark = ReadingmunimentMark.PLAIN
        return publish()
    }

    /** 判据③：防护 = min(1, 契箱/80×0.4 + 等级/5×0.6)，再钳到 [0, 1]。 */
    private fun recomputeProtection() {
        val chestRatio = chests.toFloat() / CHEST_BASE
        val gradeRatio = grade.toFloat() / GRADE_BASE
        val raw = chestRatio * CHEST_WEIGHT + gradeRatio * GRADE_WEIGHT
        protection = min(PROTECTION_MAX, raw.coerceIn(0f, PROTECTION_MAX))
    }

    /** 判据④：等级 ≤ 1 且契箱 > 40 判锈蚀；取值已钳制，不会越界。 */
    private fun isCorroded(): Boolean {
        return grade <= CORRODE_GRADE_GATE && chests > CORRODE_CHEST_GATE
    }

    private fun refreshStage() {
        if (stage == ReadingmunimentStage.Failed) {
            return
        }
        stage = when {
            !chestKnown -> ReadingmunimentStage.Empty
            degraded -> ReadingmunimentStage.Degraded
            else -> ReadingmunimentStage.Ready
        }
    }

    private fun reject(): MunimentState {
        lastMark = ReadingmunimentMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingmunimentStage.Failed
        lastMark = ReadingmunimentMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): MunimentState {
        state = MunimentState(
            spec = MunimentSpec(chestCount = chests, securityGrade = grade),
            protection = protection,
            corroded = corroded,
        )
        return state
    }
}
