package io.legado.app.core.host.osmanthform

/**
 * 桂花纹簇形排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：簇数、粒径 ≥0 合法，粒径必须 >0，负值落 Failed；簇数为零落 Empty；
 * 行数 r = ceil√N，列数 c = ceil(N/r)；簇径 = 粒径 × 2；
 * 横步距 = 粒径 × r / c，纵步距 = 粒径 × c / r（整数商，除法前先判行列为零）；
 * 任一步距 < 粒径判需减粒，落 Degraded；其余落 Ready。nowMs 仅入参透传，不取系统时钟。
 */
class OsmanthformHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        clusterCount = 0,
        grainSize = 0,
        rows = 0,
        cols = 0,
        clusterDiameter = 0,
        hStep = 0,
        vStep = 0,
        reduceGrains = false,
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
    var stats: OsmanthformStats = OsmanthformStats.Empty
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
        if (e.clusterCount < 0 || e.grainSize < 0 || e.grainSize == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "osmanthform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.clusterCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FormMark.CLUSTER_ZERO
            lastHint = "osmanthform-cluster-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.CLUSTER_ZERO,
                messageKey = "osmanthform-cluster-zero",
                adviceKey = "osmanthform-advice-add-cluster",
                resolved = false,
                clusterCount = 0,
                grainSize = e.grainSize,
                rows = 0,
                cols = 0,
                clusterDiameter = 0,
                hStep = 0,
                vStep = 0,
                reduceGrains = false,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val rows = ceilSqrt(e.clusterCount)
        val cols = if (rows == 0) 0 else (e.clusterCount + rows - 1) / rows
        val clusterDiameter = e.grainSize * TWO
        val hStep = if (cols == 0) 0 else (e.grainSize.toLong() * rows / cols).toInt()
        val vStep = if (rows == 0) 0 else (e.grainSize.toLong() * cols / rows).toInt()
        val reduceGrains = hStep < e.grainSize || vStep < e.grainSize
        if (reduceGrains) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                reduceCount = stats.reduceCount + 1,
            )
            lastMark = FormMark.REDUCE
            lastHint = "osmanthform-reduce-grains"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.REDUCE,
                messageKey = "osmanthform-reduce-grains",
                adviceKey = "osmanthform-advice-cut-cluster",
                resolved = false,
                clusterCount = e.clusterCount,
                grainSize = e.grainSize,
                rows = rows,
                cols = cols,
                clusterDiameter = clusterDiameter,
                hStep = hStep,
                vStep = vStep,
                reduceGrains = true,
            )
            configured = true
            stage = FormStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "osmanthform-ready",
            adviceKey = "osmanthform-advice-none",
            resolved = true,
            clusterCount = e.clusterCount,
            grainSize = e.grainSize,
            rows = rows,
            cols = cols,
            clusterDiameter = clusterDiameter,
            hStep = hStep,
            vStep = vStep,
            reduceGrains = false,
        )
        configured = true
        stage = FormStage.Ready
        return state
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            clusterCount = 0,
            grainSize = 0,
            rows = 0,
            cols = 0,
            clusterDiameter = 0,
            hStep = 0,
            vStep = 0,
            reduceGrains = false,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    /** 整数向上开平方：最小 r 满足 r² ≥ n；调用处已保证 n > 0。 */
    private fun ceilSqrt(n: Int): Int {
        var r = 1
        while (r * r < n) {
            r += 1
        }
        return r
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val TWO = 2
    }
}
