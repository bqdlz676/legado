package io.legado.app.core.host.wisterform

/**
 * 紫藤纹压印·花串垂距状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：串数、串长 ≥0 合法，负值落 Failed；串数为零落 Empty（CLUSTER_ZERO）；
 * 串长为零或超 [MAX_LENGTH] 落 Empty（LENGTH_INVALID）；垂距 = 串长 / 串数（串数已先判零，除数安全）；
 * 串内朵距 = 串长 / [FLOWERS_PER_CLUSTER]；过密 = 垂距严格小于朵径 [FLOWER_DIAMETER]，落 Degraded；
 * 建议串数 = 串长 / 朵径，下限 [ADVISED_FLOOR]。nowMs 仅入参透传；包间互不 import。
 */
class WisterformHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        clusterCount = 0,
        clusterLength = 0,
        flowerDiameter = 0,
        hangDropPerCluster = 0,
        intraFlowerGap = 0,
        overDense = false,
        advisedClusterCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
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
    var stats: WisterformStats = WisterformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        if (e.clusterCount < 0 || e.clusterLength < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "wisterform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.clusterCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FormMark.CLUSTER_ZERO
            lastHint = "wisterform-cluster-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.CLUSTER_ZERO,
                messageKey = "wisterform-cluster-zero",
                adviceKey = "wisterform-advice-set-clusters",
                resolved = false,
                clusterCount = 0,
                clusterLength = e.clusterLength,
                flowerDiameter = FLOWER_DIAMETER,
                hangDropPerCluster = 0,
                intraFlowerGap = 0,
                overDense = false,
                advisedClusterCount = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.clusterLength == 0 || e.clusterLength > MAX_LENGTH) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FormMark.LENGTH_INVALID
            lastHint = "wisterform-length-invalid"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.LENGTH_INVALID,
                messageKey = "wisterform-length-invalid",
                adviceKey = "wisterform-advice-set-length",
                resolved = false,
                clusterCount = e.clusterCount,
                clusterLength = e.clusterLength,
                flowerDiameter = FLOWER_DIAMETER,
                hangDropPerCluster = 0,
                intraFlowerGap = 0,
                overDense = false,
                advisedClusterCount = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val hangDropPerCluster = e.clusterLength / e.clusterCount
        val intraFlowerGap = e.clusterLength / FLOWERS_PER_CLUSTER
        val overDense = hangDropPerCluster < FLOWER_DIAMETER
        val advisedRaw = e.clusterLength / FLOWER_DIAMETER
        val advisedClusterCount = if (advisedRaw < ADVISED_FLOOR) ADVISED_FLOOR else advisedRaw
        state = FormResolution(
            reason = if (overDense) FormReason.DENSE else FormReason.READY,
            messageKey = if (overDense) "wisterform-dense" else "wisterform-ready",
            adviceKey = if (overDense) "wisterform-advice-cut-clusters" else "wisterform-advice-none",
            resolved = !overDense,
            clusterCount = e.clusterCount,
            clusterLength = e.clusterLength,
            flowerDiameter = FLOWER_DIAMETER,
            hangDropPerCluster = hangDropPerCluster,
            intraFlowerGap = intraFlowerGap,
            overDense = overDense,
            advisedClusterCount = advisedClusterCount,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            denseCount = stats.denseCount + if (overDense) 1 else 0,
            clusterTotal = stats.clusterTotal + e.clusterCount,
            lengthTotal = stats.lengthTotal + e.clusterLength,
            dropTotal = stats.dropTotal + hangDropPerCluster,
        )
        lastMark = if (overDense) FormMark.DENSE else FormMark.READY
        lastHint = if (overDense) "wisterform-over-dense" else ""
        refreshStage(overDense)
        return state
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            clusterCount = 0,
            clusterLength = 0,
            flowerDiameter = 0,
            hangDropPerCluster = 0,
            intraFlowerGap = 0,
            overDense = false,
            advisedClusterCount = 0,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(dense: Boolean) {
        if (stage == FormStage.Failed) return
        stage = when {
            !configured -> FormStage.Empty
            dense -> FormStage.Degraded
            else -> FormStage.Ready
        }
    }

    companion object {
        /** 朵径基准：垂距不足此值判过密。 */
        const val FLOWER_DIAMETER = 12

        /** 每串朵数：串内朵距按此均分串长。 */
        const val FLOWERS_PER_CLUSTER = 5

        /** 串长合法上限：超此值判非法空态。 */
        const val MAX_LENGTH = 1000

        /** 建议串数下限：串形再疏也至少保留一串。 */
        const val ADVISED_FLOOR = 1

        const val CODE_INVALID_INPUT = 1
    }
}
