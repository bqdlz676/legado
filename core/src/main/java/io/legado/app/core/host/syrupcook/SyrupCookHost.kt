package io.legado.app.core.host.syrupcook

/**
 * 糖煮分阶宿主（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：糖度（Brix）先做有限性与 0..100 区间校验，越界返回带错误码的确定对象，不抛异常；
 * 四道边界 15 / 30 / 45 / 60 写死归低一阶——恰等于边界值不升入下一阶。
 * nowMs 仅入参透传，不取系统时钟。
 */
class SyrupCookHost {

    /** 当前落阶结论（不可变，外部只读）。 */
    var state: CookResolution = CookResolution(
        reason = CookReason.CLASSIFIED,
        messageKey = "",
        stage = CookStage.SELECT,
        stageOrder = 0,
        stageLabel = "",
        brix = 0.0,
        lowerBound = 0.0,
        upperBound = 0.0,
        onBoundary = false,
        classified = false,
        boundaryNote = "",
        nextOrder = 0,
        nextLabel = "",
        stageAdvice = "",
    )
        private set

    /** 宿主显式三态：Ready / Empty / Failed。 */
    var stage: CookStageHost = CookStageHost.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CookMark = CookMark.CLASSIFIED
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SyrupCookStats = SyrupCookStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: CookEvent): CookResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CookEvent.Classify -> onClassify(event)
            CookEvent.Reset -> onReset()
        }
    }

    private fun onClassify(e: CookEvent.Classify): CookResolution {
        // 先查有限性：NaN 与 ±Infinity 无法参与区间比较，单独归因，避免落进错误工序。
        if (!e.brix.isFinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1, nanCount = stats.nanCount + 1)
            return fail(
                reason = CookReason.B_NAN,
                mark = CookMark.NAN,
                code = CODE_NAN,
                hint = "syrupcook-nan-input",
                brix = e.brix,
            )
        }
        // 糖度合法区间 0..100：负值或超 100 说明录入错误，不做隐式换算。
        if (e.brix < BRIX_MIN || e.brix > BRIX_MAX) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return fail(
                reason = CookReason.B_OUT_OF_RANGE,
                mark = CookMark.OUT_OF_RANGE,
                code = CODE_OUT_OF_RANGE,
                hint = "syrupcook-brix-range",
                brix = e.brix,
            )
        }
        // 边界归属写死归低阶：判等用 ≤，恰等于 15/30/45/60 时留在当前阶。
        // 理由：糖度压在上边界即本阶收尾浓度，尚未越过边界；升入下一阶要求严格高于边界，
        // 这样同一段糖度不会在两阶之间悬空，复测时归属唯一。
        val cookStage = when {
            e.brix <= BOUND_FRUIT -> CookStage.SELECT
            e.brix <= BOUND_PEEL -> CookStage.PEEL
            e.brix <= BOUND_MACERATE -> CookStage.MACERATE
            e.brix <= BOUND_BOIL -> CookStage.BOIL
            else -> CookStage.DRY
        }
        val onBoundary = e.brix == BOUND_FRUIT ||
            e.brix == BOUND_PEEL ||
            e.brix == BOUND_MACERATE ||
            e.brix == BOUND_BOIL
        val note = if (onBoundary) {
            "边界值 ${e.brix} 归低阶：未越过边界仍按本阶收尾，复测归属唯一。"
        } else {
            "区间内落阶：${cookStage.label} 覆盖 ${cookStage.lowerBound}–${cookStage.upperBound} Brix。"
        }
        // 下一工序提示：末阶之后为出缸；序号与工序名同步给出，便于壳层直接排程。
        val nextOrder = if (cookStage.order < CookStage.entries.size) cookStage.order + 1 else 0
        val nextLabel = if (cookStage.order < CookStage.entries.size) {
            CookStage.entries[cookStage.order].label
        } else {
            "出缸"
        }
        val advice = adviceFor(cookStage)
        stats = stats.copy(
            classifiedCount = stats.classifiedCount + 1,
            boundaryCount = stats.boundaryCount + if (onBoundary) 1 else 0,
            selectCount = stats.selectCount + if (cookStage == CookStage.SELECT) 1 else 0,
            peelCount = stats.peelCount + if (cookStage == CookStage.PEEL) 1 else 0,
            macerateCount = stats.macerateCount + if (cookStage == CookStage.MACERATE) 1 else 0,
            boilCount = stats.boilCount + if (cookStage == CookStage.BOIL) 1 else 0,
            dryCount = stats.dryCount + if (cookStage == CookStage.DRY) 1 else 0,
        )
        lastMark = CookMark.CLASSIFIED
        lastHint = ""
        reasonCode = 0
        state = CookResolution(
            reason = CookReason.CLASSIFIED,
            messageKey = "syrupcook-classified",
            stage = cookStage,
            stageOrder = cookStage.order,
            stageLabel = cookStage.label,
            brix = e.brix,
            lowerBound = cookStage.lowerBound,
            upperBound = cookStage.upperBound,
            onBoundary = onBoundary,
            classified = true,
            boundaryNote = note,
            nextOrder = nextOrder,
            nextLabel = nextLabel,
            stageAdvice = advice,
        )
        this.stage = CookStageHost.Ready
        return state
    }

    private fun fail(
        reason: CookReason,
        mark: CookMark,
        code: Int,
        hint: String,
        brix: Double,
    ): CookResolution {
        lastMark = mark
        lastHint = hint
        reasonCode = code
        state = CookResolution(
            reason = reason,
            messageKey = hint,
            stage = CookStage.SELECT,
            stageOrder = 0,
            stageLabel = "",
            brix = brix,
            lowerBound = 0.0,
            upperBound = 0.0,
            onBoundary = false,
            classified = false,
            boundaryNote = "入参非法，未落阶。",
            nextOrder = 0,
            nextLabel = "",
            stageAdvice = "",
        )
        stage = CookStageHost.Failed
        return state
    }

    /** 各工序处置提示：按工序给出一句工艺要点，供壳层随落阶结论展示。 */
    private fun adviceFor(stage: CookStage): String = when (stage) {
        CookStage.SELECT -> "剔除伤果裂果，按大小分批。"
        CookStage.PEEL -> "削皮去核，保持果块完整。"
        CookStage.MACERATE -> "层糖腌渍，定期翻缸回糖。"
        CookStage.BOIL -> "旺火短煮，糖度达边界即出锅。"
        CookStage.DRY -> "低温烘干至柔韧不粘手。"
    }

    private fun onReset(): CookResolution {
        state = CookResolution(
            reason = CookReason.CLASSIFIED,
            messageKey = "",
            stage = CookStage.SELECT,
            stageOrder = 0,
            stageLabel = "",
            brix = 0.0,
            lowerBound = 0.0,
            upperBound = 0.0,
            onBoundary = false,
            classified = false,
            boundaryNote = "",
            nextOrder = 0,
            nextLabel = "",
            stageAdvice = "",
        )
        stage = CookStageHost.Empty
        reasonCode = 0
        lastMark = CookMark.CLASSIFIED
        lastHint = ""
        return state
    }

    companion object {
        /** 错误码：糖度越界。 */
        const val CODE_OUT_OF_RANGE = 1

        /** 错误码：非有限值。 */
        const val CODE_NAN = 2

        /** 糖度合法区间下界（Brix）。 */
        const val BRIX_MIN = 0.0

        /** 糖度合法区间上界（Brix）。 */
        const val BRIX_MAX = 100.0

        /** 边界 1：选果 / 削皮分界，归选果。 */
        const val BOUND_FRUIT = 15.0

        /** 边界 2：削皮 / 糖渍分界，归削皮。 */
        const val BOUND_PEEL = 30.0

        /** 边界 3：糖渍 / 糖煮分界，归糖渍。 */
        const val BOUND_MACERATE = 45.0

        /** 边界 4：糖煮 / 烘干分界，归糖煮。 */
        const val BOUND_BOIL = 60.0

        /** 四道边界值清单，供壳层画刻度与复测对照。 */
        fun boundaryValues(): List<Double> = listOf(BOUND_FRUIT, BOUND_PEEL, BOUND_MACERATE, BOUND_BOIL)

        /** 边界归属说明清单：每条写明分界两侧工序与归属侧。 */
        fun describeBoundaries(): List<String> = listOf(
            "15.0 Brix：选果/削皮分界，归选果。",
            "30.0 Brix：削皮/糖渍分界，归削皮。",
            "45.0 Brix：糖渍/糖煮分界，归糖渍。",
            "60.0 Brix：糖煮/烘干分界，归糖煮。",
        )
    }
}
