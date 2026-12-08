package io.legado.app.core.host.padlockform

/**
 * 锁具体形配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：尺寸、簧片、齿数 ≥0 合法，负值落 Failed；锁体任一维为零落 BODY_ZERO；
 * 簧片为零落 SPRING_ZERO；匙齿为零落 TOOTH_ZERO；齐备后按下列口径估算：
 * 组合数 = 齿数 ^ 簧片数，迭代连乘并在超过 COMBO_CAP 时截断，避免大幂次整型溢出；
 * 互开率 = 1 / 组合数（组合数为零取 0）；
 * 插入深度 = 锁体宽 × 簧片数 / (簧片数 + 1)，整数商——簧片沿锁宽逐层排布，
 *   可插入深度按已覆盖层数折算，+1 是留一层端部余量；
 * 破坏力矩 = 簧片数 × 匙齿数 × TORQUE_UNIT，触 TORQUE_CAP 截断。
 * nowMs 仅入参透传，不取系统时钟。
 */
class PadlockformHost {

    /** 当前配比结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        bodyLength = 0,
        bodyWidth = 0,
        springCount = 0,
        toothCount = 0,
        comboCount = 0,
        comboCapped = false,
        collisionRate = 0.0,
        insertionDepth = 0,
        breakTorque = 0,
    )
        private set

    /** 宿主显式三态：Ready / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PadlockformStats = PadlockformStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        // 负值先于零值判定：负尺寸/负簧片/负齿数属于非法形制，落 Failed 给错误码，不进估算。
        if (e.bodyLength < 0 || e.bodyWidth < 0 || e.springCount < 0 || e.toothCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "padlockform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        // 锁体任一维为零：没有可容纳簧片的腔体，深度与力矩无从折算，落 Empty。
        if (e.bodyLength == 0 || e.bodyWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                bodyZeroCount = stats.bodyZeroCount + 1,
            )
            lastMark = FormMark.BODY_ZERO
            lastHint = "padlockform-body-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.BODY_ZERO,
                messageKey = "padlockform-body-zero",
                adviceKey = "padlockform-advice-set-body",
                resolved = false,
                bodyLength = e.bodyLength,
                bodyWidth = e.bodyWidth,
                springCount = e.springCount,
                toothCount = e.toothCount,
                comboCount = 0,
                comboCapped = false,
                collisionRate = 0.0,
                insertionDepth = 0,
                breakTorque = 0,
            )
            stage = FormStage.Empty
            return state
        }
        // 簧片为零：锁内无咬合分层，组合数与插入深度都不成立，落 Empty。
        if (e.springCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                springZeroCount = stats.springZeroCount + 1,
            )
            lastMark = FormMark.SPRING_ZERO
            lastHint = "padlockform-spring-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.SPRING_ZERO,
                messageKey = "padlockform-spring-zero",
                adviceKey = "padlockform-advice-set-spring",
                resolved = false,
                bodyLength = e.bodyLength,
                bodyWidth = e.bodyWidth,
                springCount = 0,
                toothCount = e.toothCount,
                comboCount = 0,
                comboCapped = false,
                collisionRate = 0.0,
                insertionDepth = 0,
                breakTorque = 0,
            )
            stage = FormStage.Empty
            return state
        }
        // 匙齿为零：钥匙无齿位，组合数为零，互开率不成立，落 Empty。
        if (e.toothCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                toothZeroCount = stats.toothZeroCount + 1,
            )
            lastMark = FormMark.TOOTH_ZERO
            lastHint = "padlockform-tooth-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.TOOTH_ZERO,
                messageKey = "padlockform-tooth-zero",
                adviceKey = "padlockform-advice-set-tooth",
                resolved = false,
                bodyLength = e.bodyLength,
                bodyWidth = e.bodyWidth,
                springCount = e.springCount,
                toothCount = 0,
                comboCount = 0,
                comboCapped = false,
                collisionRate = 0.0,
                insertionDepth = 0,
                breakTorque = 0,
            )
            stage = FormStage.Empty
            return state
        }
        // 组合数迭代连乘：乘前先判是否会越过上限，越界即截断到 COMBO_CAP，杜绝 Int 溢出。
        var combo = 1
        var capped = false
        repeat(e.springCount) {
            if (combo > COMBO_CAP / e.toothCount) {
                combo = COMBO_CAP
                capped = true
            } else {
                combo *= e.toothCount
            }
        }
        // 互开率取倒数；组合数已由上游保证大于零，这里仍留零值保护。
        val rate = if (combo > 0) 1.0 / combo else 0.0
        // 插入深度：锁宽按簧片层数摊分，整数商丢弃不足一层的零头。
        val depth = (e.bodyWidth.toLong() * e.springCount / (e.springCount + 1)).toInt()
        // 破坏力矩走 Long 中间量防溢出，再触顶截断到 TORQUE_CAP。
        val torqueRaw = e.springCount.toLong() * e.toothCount * TORQUE_UNIT
        val torque = if (torqueRaw > TORQUE_CAP) TORQUE_CAP else torqueRaw.toInt()
        stats = stats.copy(
            readyCount = stats.readyCount + 1,
            cappedCount = if (capped) stats.cappedCount + 1 else stats.cappedCount,
        )
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "padlockform-ready",
            adviceKey = "padlockform-advice-none",
            resolved = true,
            bodyLength = e.bodyLength,
            bodyWidth = e.bodyWidth,
            springCount = e.springCount,
            toothCount = e.toothCount,
            comboCount = combo,
            comboCapped = capped,
            collisionRate = rate,
            insertionDepth = depth,
            breakTorque = torque,
        )
        stage = FormStage.Ready
        return state
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            bodyLength = 0,
            bodyWidth = 0,
            springCount = 0,
            toothCount = 0,
            comboCount = 0,
            comboCapped = false,
            collisionRate = 0.0,
            insertionDepth = 0,
            breakTorque = 0,
        )
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        /** 组合数上限：互开率只需要相对量级，1e6 以上差异无注记意义，截断防溢出。 */
        const val COMBO_CAP = 1_000_000
        /** 单片簧对单齿位的相对力矩当量。 */
        const val TORQUE_UNIT = 2
        /** 力矩上限：超出部分不继续放大，保持相对排序可比。 */
        const val TORQUE_CAP = 1_000
    }
}
