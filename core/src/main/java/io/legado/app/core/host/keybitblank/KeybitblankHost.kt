package io.legado.app.core.host.keybitblank

/**
 * 空锁形制归注状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 六种兜底情形与判定顺序（顺序有讲究，见各分支注释）：
 *   DIM_NAN      尺寸为 NaN；EMPTY_BODY 两维皆零；ZERO_SPRING 簧片为零；
 *   NEGATIVE_TOOTH 齿数为负；OVERSIZE 任一参数超上限；UNDERSIZE 尺寸低于下限。
 * 其余负锁体尺寸/负簧片落 INVALID。每条分支都返回确定结论，禁 null、禁抛异常。
 * nowMs 仅入参透传，不取系统时钟。
 */
class KeybitblankHost {

    /** 当前归注结论（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        bodyLength = 0.0,
        bodyWidth = 0.0,
        springCount = 0,
        toothCount = 0,
        detectedCase = "",
    )
        private set

    /** 宿主显式四态：Ready / Empty / Degraded / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: KeybitblankStats = KeybitblankStats.Empty
        private set

    /**
     * 事件入口。
     * 为什么归注分派收口在本方法：六类兜底判定与宿主态只随本入口推进，外部不就地改形制字段，
     * 保证同一输入重复归注结论一致，复位只清结论而累计台账不清零。
     */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        // NaN 最先判：NaN 与任何大小比较都为 false，放后面会被越界分支漏过，必须单独拦。
        if (e.bodyLength.isNaN() || e.bodyWidth.isNaN()) {
            stats = stats.copy(nanCount = stats.nanCount + 1)
            return settle(
                reason = BlankReason.DIM_NAN,
                mark = BlankMark.DIM_NAN,
                stage = BlankStage.Degraded,
                e = e,
                case = "尺寸为 NaN",
                messageKey = "keybitblank-dim-nan",
                adviceKey = "keybitblank-advice-check-size",
                resolved = false,
                hint = "keybitblank-dim-nan",
            )
        }
        // 负锁体尺寸、负簧片属其余非法形制；负齿数单列一种空态，故先于它判非法维度。
        if (e.bodyLength < 0.0 || e.bodyWidth < 0.0 || e.springCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "keybitblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        // 负齿数：钥匙齿位不存在负值，单列 NEGATIVE_TOOTH 供壳层提示改齿位。
        if (e.toothCount < 0) {
            stats = stats.copy(negativeToothCount = stats.negativeToothCount + 1)
            return settle(
                reason = BlankReason.NEGATIVE_TOOTH,
                mark = BlankMark.NEGATIVE_TOOTH,
                stage = BlankStage.Degraded,
                e = e,
                case = "齿数为负",
                messageKey = "keybitblank-negative-tooth",
                adviceKey = "keybitblank-advice-set-tooth",
                resolved = false,
                hint = "keybitblank-negative-tooth",
            )
        }
        // 空锁体：两维皆零，没有可容纳簧片的腔体，落 Empty。
        if (e.bodyLength == 0.0 && e.bodyWidth == 0.0) {
            stats = stats.copy(emptyBodyCount = stats.emptyBodyCount + 1)
            return settle(
                reason = BlankReason.EMPTY_BODY,
                mark = BlankMark.EMPTY_BODY,
                stage = BlankStage.Empty,
                e = e,
                case = "空锁体",
                messageKey = "keybitblank-empty-body",
                adviceKey = "keybitblank-advice-set-body",
                resolved = false,
                hint = "keybitblank-empty-body",
            )
        }
        // 零簧片：锁内无咬合分层，落 Empty。
        if (e.springCount == 0) {
            stats = stats.copy(zeroSpringCount = stats.zeroSpringCount + 1)
            return settle(
                reason = BlankReason.ZERO_SPRING,
                mark = BlankMark.ZERO_SPRING,
                stage = BlankStage.Empty,
                e = e,
                case = "零簧片",
                messageKey = "keybitblank-zero-spring",
                adviceKey = "keybitblank-advice-set-spring",
                resolved = false,
                hint = "keybitblank-zero-spring",
            )
        }
        // 极巨：任一参数超上限，注记为超形制范围，落 Degraded 而非崩溃。
        if (e.bodyLength > BODY_MAX || e.bodyWidth > BODY_MAX ||
            e.springCount > SPRING_MAX || e.toothCount > TOOTH_MAX
        ) {
            stats = stats.copy(oversizeCount = stats.oversizeCount + 1)
            return settle(
                reason = BlankReason.OVERSIZE,
                mark = BlankMark.OVERSIZE,
                stage = BlankStage.Degraded,
                e = e,
                case = "极巨超上限",
                messageKey = "keybitblank-oversize",
                adviceKey = "keybitblank-advice-shrink",
                resolved = false,
                hint = "keybitblank-oversize",
            )
        }
        // 极微：尺寸低于下限，薄于可注记的最小腔体，落 Degraded。
        if (e.bodyLength < BODY_MIN || e.bodyWidth < BODY_MIN) {
            stats = stats.copy(undersizeCount = stats.undersizeCount + 1)
            return settle(
                reason = BlankReason.UNDERSIZE,
                mark = BlankMark.UNDERSIZE,
                stage = BlankStage.Degraded,
                e = e,
                case = "极微低于下限",
                messageKey = "keybitblank-undersize",
                adviceKey = "keybitblank-advice-enlarge",
                resolved = false,
                hint = "keybitblank-undersize",
            )
        }
        // 齐备：尺寸、簧片、齿数都在合法区间内。
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return settle(
            reason = BlankReason.READY,
            mark = BlankMark.READY,
            stage = BlankStage.Ready,
            e = e,
            case = "形制齐备",
            messageKey = "keybitblank-ready",
            adviceKey = "keybitblank-advice-none",
            resolved = true,
            hint = "",
        )
    }

    /** 统一收口：组装不可变结论并同步宿主态；所有分支都走这里，保证结论字段非 null。 */
    private fun settle(
        reason: BlankReason,
        mark: BlankMark,
        stage: BlankStage,
        e: BlankEvent.Inspect,
        case: String,
        messageKey: String,
        adviceKey: String,
        resolved: Boolean,
        hint: String,
    ): BlankResolution {
        lastMark = mark
        lastHint = hint
        reasonCode = 0
        this.stage = stage
        state = BlankResolution(
            reason = reason,
            messageKey = messageKey,
            adviceKey = adviceKey,
            resolved = resolved,
            bodyLength = e.bodyLength,
            bodyWidth = e.bodyWidth,
            springCount = e.springCount,
            toothCount = e.toothCount,
            detectedCase = case,
        )
        return state
    }

    private fun onReset(): BlankResolution {
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            bodyLength = 0.0,
            bodyWidth = 0.0,
            springCount = 0,
            toothCount = 0,
            detectedCase = "",
        )
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        /** 锁体尺寸下限（毫米）：低于此值薄于可注记腔体。 */
        const val BODY_MIN = 1.0
        /** 锁体尺寸上限（毫米）：超出即极巨。 */
        const val BODY_MAX = 500.0
        /** 簧片数上限：超出即极巨。 */
        const val SPRING_MAX = 64
        /** 匙齿数上限：超出即极巨。 */
        const val TOOTH_MAX = 32
    }
}
