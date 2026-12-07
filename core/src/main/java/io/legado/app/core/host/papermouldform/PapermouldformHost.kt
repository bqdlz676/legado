package io.legado.app.core.host.papermouldform

/**
 * 纸模形制状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：幅宽、帘条、帘目 ≥0 且 ≤MAX_INPUT 合法，负值落 INVALID，超上限落 OVER_SIZE；
 * 幅宽为零落 WIDTH_ZERO，帘条为零落 STRIP_ZERO（同时避开条距除零），帘目为零落 MESH_ZERO；
 * 单张面积 = 幅宽 × 帘条；滤水率与截留率按条隙、帘目在条目总和中占比折千分率；
 * 截留率低于 LOW_RETENTION 落 Degraded 提示加密帘目，其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class PapermouldformHost {

    /** 当前形制结论（不可变，外部只读）。 */
    var state: MoldResolution = emptyResolution(
        reason = FormReason.WIDTH_ZERO,
        messageKey = "",
        width = 0,
        strip = 0,
        mesh = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: MoldStage = MoldStage.Empty
        private set

    /** 失败原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PapermouldformStats = PapermouldformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: MoldEvent): MoldResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is MoldEvent.Inspect -> onInspect(event)
            MoldEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: MoldEvent.Inspect): MoldResolution {
        // 负值在纸模上无物理意义：先拦负值，避免后续比较把 -0 与 0 混判。
        if (e.widthCm < 0 || e.stripCount < 0 || e.meshCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "papermouldform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = MoldStage.Failed
            return state
        }
        // 超上限一并落错误码：既防面积乘法溢出，也拒绝脱离常用帘幅的离谱输入，不抛异常。
        if (e.widthCm > MAX_INPUT || e.stripCount > MAX_INPUT || e.meshCount > MAX_INPUT) {
            stats = stats.copy(overSizeCount = stats.overSizeCount + 1)
            lastMark = FormMark.OVER_SIZE
            lastHint = "papermouldform-over-size"
            reasonCode = CODE_OVER_SIZE
            stage = MoldStage.Failed
            return state
        }
        if (e.widthCm == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, widthZeroCount = stats.widthZeroCount + 1)
            lastMark = FormMark.WIDTH_ZERO
            lastHint = "papermouldform-width-zero"
            reasonCode = 0
            state = emptyResolution(
                reason = FormReason.WIDTH_ZERO,
                messageKey = "papermouldform-width-zero",
                width = e.widthCm,
                strip = e.stripCount,
                mesh = e.meshCount,
            )
            configured = true
            stage = MoldStage.Empty
            return state
        }
        if (e.stripCount == 0) {
            // 帘条为零时条距、面积都无法定义，必须在除法之前返回，保证零除不发生。
            stats = stats.copy(emptyCount = stats.emptyCount + 1, stripZeroCount = stats.stripZeroCount + 1)
            lastMark = FormMark.STRIP_ZERO
            lastHint = "papermouldform-strip-zero"
            reasonCode = 0
            state = emptyResolution(
                reason = FormReason.STRIP_ZERO,
                messageKey = "papermouldform-strip-zero",
                width = e.widthCm,
                strip = e.stripCount,
                mesh = e.meshCount,
            )
            configured = true
            stage = MoldStage.Empty
            return state
        }
        if (e.meshCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, meshZeroCount = stats.meshZeroCount + 1)
            lastMark = FormMark.MESH_ZERO
            lastHint = "papermouldform-mesh-zero"
            reasonCode = 0
            state = emptyResolution(
                reason = FormReason.MESH_ZERO,
                messageKey = "papermouldform-mesh-zero",
                width = e.widthCm,
                strip = e.stripCount,
                mesh = e.meshCount,
            )
            configured = true
            stage = MoldStage.Empty
            return state
        }
        val area = e.widthCm * e.stripCount
        val total = e.stripCount + e.meshCount
        // total 已被上面两道零值闸保证 ≥2，分母安全；千分率整数商，截断误差留在弃缝项。
        val drain = e.stripCount * PER_MILLE / total
        val retention = e.meshCount * PER_MILLE / total
        val remainder = PER_MILLE - drain - retention
        val stripGap = e.widthCm / e.stripCount
        val lowRetention = retention < LOW_RETENTION
        if (lowRetention) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                lowRetentionCount = stats.lowRetentionCount + 1,
            )
            lastMark = FormMark.READY
            lastHint = "papermouldform-low-retention"
            reasonCode = 0
            state = MoldResolution(
                reason = FormReason.READY,
                messageKey = "papermouldform-low-retention",
                adviceKey = "papermouldform-advice-densify-mesh",
                resolved = false,
                widthCm = e.widthCm,
                stripCount = e.stripCount,
                meshCount = e.meshCount,
                areaCm2 = area,
                drainPerMille = drain,
                retentionPerMille = retention,
                stripGapMm = stripGap,
                remainderPerMille = remainder,
                advisedMesh = DEFAULT_MESH,
                lowRetention = true,
            )
            configured = true
            stage = MoldStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = MoldResolution(
            reason = FormReason.READY,
            messageKey = "papermouldform-ready",
            adviceKey = "papermouldform-advice-none",
            resolved = true,
            widthCm = e.widthCm,
            stripCount = e.stripCount,
            meshCount = e.meshCount,
            areaCm2 = area,
            drainPerMille = drain,
            retentionPerMille = retention,
            stripGapMm = stripGap,
            remainderPerMille = remainder,
            advisedMesh = e.meshCount,
            lowRetention = false,
        )
        configured = true
        stage = MoldStage.Ready
        return state
    }

    private fun onReset(): MoldResolution {
        state = emptyResolution(
            reason = FormReason.WIDTH_ZERO,
            messageKey = "",
            width = 0,
            strip = 0,
            mesh = 0,
        )
        configured = false
        stage = MoldStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    /** 空态结论：比率与面积一律归零，建议目数回落默认值，避免空态吐出除零脏值。 */
    private fun emptyResolution(
        reason: FormReason,
        messageKey: String,
        width: Int,
        strip: Int,
        mesh: Int,
    ): MoldResolution = MoldResolution(
        reason = reason,
        messageKey = messageKey,
        adviceKey = "papermouldform-advice-set-mold",
        resolved = false,
        widthCm = width,
        stripCount = strip,
        meshCount = mesh,
        areaCm2 = 0,
        drainPerMille = 0,
        retentionPerMille = 0,
        stripGapMm = 0,
        remainderPerMille = PER_MILLE,
        advisedMesh = DEFAULT_MESH,
        lowRetention = false,
    )

    companion object {
        /** 千分率基准：比率折算到 0–1000 整数档。 */
        const val PER_MILLE = 1000

        /** 单项输入上限：超过即判超上限；同时保证幅宽×帘条不越过 Int 正区间。 */
        const val MAX_INPUT = 20_000

        /** 默认帘目：空态或截留偏低时的建议值，取常用细帘目档。 */
        const val DEFAULT_MESH = 24

        /** 低留阈值（千分率）：截留低于此值判帘目偏疏，提示加密。 */
        const val LOW_RETENTION = 150

        const val CODE_INVALID_INPUT = 1
        const val CODE_OVER_SIZE = 2
    }
}
