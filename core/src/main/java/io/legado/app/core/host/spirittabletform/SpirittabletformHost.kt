package io.legado.app.core.host.spirittabletform

/**
 * 庙室形制注记宿主（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：面阔、进深为正实数，龛位为非负整数；NaN / 无穷大先于正负判定，
 * 因为 NaN 参与比较恒为假，若先判正负会把 NaN 误放进合法分支。
 * 越界一律回错误码并落 Failed/Empty，不抛异常；nowMs 仅透传，不取系统时钟。
 */
class SpirittabletformHost {

    /** 当前形制结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        width = 0.0,
        depth = 0.0,
        alcoveCount = 0,
        roomArea = 0.0,
        singleAlcoveArea = 0.0,
        depthWidthRatio = 0.0,
        capacityByAlcove = 0,
        capacityByArea = 0,
        capacity = 0,
        errCode = FormErrCode.OK,
    )
        private set

    /** 宿主显式三态：Ready / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SpirittabletformStats = SpirittabletformStats.Empty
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
        val width = e.width
        val depth = e.depth
        val alcove = e.alcoveCount

        // 第一闸：NaN 度量。NaN 不参与大小比较，必须先于正负与上限判定，否则会漏网；
        // 龛位是 Int 无 NaN 形态，故只查两个 double 度量。
        if (width.isNaN() || depth.isNaN()) {
            return fail(
                code = FormErrCode.NAN_INPUT,
                mark = FormMark.NAN_INPUT,
                width = width,
                depth = depth,
                alcove = alcove,
                nan = true,
            )
        }
        // 第二闸：无穷大。极巨留到上限闸细分，无穷大本身不是可丈量的实数。
        if (width.isInfinite() || depth.isInfinite()) {
            return fail(
                code = FormErrCode.INF_INPUT,
                mark = FormMark.INF_INPUT,
                width = width,
                depth = depth,
                alcove = alcove,
                inf = true,
            )
        }
        // 第三闸：面阔非正。面阔为负是墙基反向，为零是无开间，同归 INVALID_WIDTH。
        if (width <= 0.0) {
            return fail(
                code = FormErrCode.INVALID_WIDTH,
                mark = FormMark.INVALID_WIDTH,
                width = width,
                depth = depth,
                alcove = alcove,
            )
        }
        // 第四闸：进深非正。进深决定龛位落地纵深，为负为零皆不成室。
        if (depth <= 0.0) {
            return fail(
                code = FormErrCode.INVALID_DEPTH,
                mark = FormMark.INVALID_DEPTH,
                width = width,
                depth = depth,
                alcove = alcove,
            )
        }
        // 第五闸：龛位为负。龛位是尊数，欠龛在礼制上不成立。
        if (alcove < 0) {
            return fail(
                code = FormErrCode.INVALID_ALCOVE,
                mark = FormMark.INVALID_ALCOVE,
                width = width,
                depth = depth,
                alcove = alcove,
            )
        }
        // 第六闸：极巨上限。超过 MAX_DIM 的殿宇超出本注记模型的丈量域，回 OVERSIZE 不裁剪。
        if (width > MAX_DIM || depth > MAX_DIM) {
            return fail(
                code = FormErrCode.OVERSIZE,
                mark = FormMark.OVERSIZE,
                width = width,
                depth = depth,
                alcove = alcove,
                oversize = true,
            )
        }
        // 第七闸：龛位为零。这是空室待祔的常态，落 Empty 而非 Failed，统计分账到 emptyCount。
        if (alcove == 0) {
            val area = width * depth
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                alcoveZeroCount = stats.alcoveZeroCount + 1,
            )
            lastMark = FormMark.ALCOVE_ZERO
            lastHint = "spirittabletform-alcove-zero"
            stage = FormStage.Empty
            state = FormResolution(
                reason = FormReason.EMPTY,
                messageKey = "spirittabletform-alcove-zero",
                adviceKey = "spirittabletform-advice-set-alcove",
                resolved = false,
                width = width,
                depth = depth,
                alcoveCount = 0,
                roomArea = area,
                singleAlcoveArea = 0.0,
                depthWidthRatio = depth / width,
                capacityByAlcove = 0,
                capacityByArea = Math.floor(area / AREA_PER_DEITY).toInt(),
                capacity = 0,
                errCode = FormErrCode.ALCOVE_ZERO,
            )
            return state
        }

        // 合法分支：室面积、单龛面积、进深比、两段容主数依次算出。
        val roomArea = width * depth
        val singleAlcoveArea = roomArea / alcove
        val depthWidthRatio = depth / width
        val capacityByAlcove = alcove * DEITY_PER_ALCOVE
        val capacityByArea = Math.floor(roomArea / AREA_PER_DEITY).toInt()
        // 取两段口径较小值：龛位口径保神主有位，面积口径保立足之地，互校防虚容。
        val capacity = minOf(capacityByAlcove, capacityByArea)

        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        stage = FormStage.Ready
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "spirittabletform-ready",
            adviceKey = "spirittabletform-advice-none",
            resolved = true,
            width = width,
            depth = depth,
            alcoveCount = alcove,
            roomArea = roomArea,
            singleAlcoveArea = singleAlcoveArea,
            depthWidthRatio = depthWidthRatio,
            capacityByAlcove = capacityByAlcove,
            capacityByArea = capacityByArea,
            capacity = capacity,
            errCode = FormErrCode.OK,
        )
        return state
    }

    /** 失败分支收口：按错误码分账统计，数值项回 0 哨兵，绝不在结论里塞 null。 */
    private fun fail(
        code: FormErrCode,
        mark: FormMark,
        width: Double,
        depth: Double,
        alcove: Int,
        nan: Boolean = false,
        inf: Boolean = false,
        oversize: Boolean = false,
    ): FormResolution {
        stats = stats.copy(
            invalidCount = stats.invalidCount + 1,
            nanCount = stats.nanCount + if (nan) 1 else 0,
            infCount = stats.infCount + if (inf) 1 else 0,
            oversizeCount = stats.oversizeCount + if (oversize) 1 else 0,
        )
        lastMark = mark
        lastHint = "spirittabletform-${code.name.lowercase()}"
        stage = FormStage.Failed
        state = FormResolution(
            reason = FormReason.INVALID,
            messageKey = lastHint,
            adviceKey = "spirittabletform-advice-check-input",
            resolved = false,
            width = width,
            depth = depth,
            alcoveCount = alcove,
            roomArea = 0.0,
            singleAlcoveArea = 0.0,
            depthWidthRatio = 0.0,
            capacityByAlcove = 0,
            capacityByArea = 0,
            capacity = 0,
            errCode = code,
        )
        return state
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            width = 0.0,
            depth = 0.0,
            alcoveCount = 0,
            roomArea = 0.0,
            singleAlcoveArea = 0.0,
            depthWidthRatio = 0.0,
            capacityByAlcove = 0,
            capacityByArea = 0,
            capacity = 0,
            errCode = FormErrCode.OK,
        )
        stage = FormStage.Empty
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    companion object {
        /** 极巨上限：面阔或进深超过此丈数即判 OVERSIZE，取值覆盖太庙量级而不溢出双精度。 */
        const val MAX_DIM = 100000.0

        /** 每龛祔位数：正位一、祔位二，共三主；昭穆附祔按此口径推算。 */
        const val DEITY_PER_ALCOVE = 3

        /** 每神主占地基准（平方丈）：容主数按面积反推时的除数，先判室面积为正再除。 */
        const val AREA_PER_DEITY = 0.5
    }
}
