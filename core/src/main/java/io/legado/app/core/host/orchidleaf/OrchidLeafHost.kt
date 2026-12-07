package io.legado.app.core.host.orchidleaf

/**
 * 兰叶排布测算状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：叶数、本宽 ≥0 合法，负值落 Failed；叶数为 0 或本宽为 0 落 Empty；
 * 单叶宽 = 本宽 / 叶数（整数商，除法前先判叶数非零）；交错间距 = 单叶宽 / 2；
 * 间距严格小于 3 判需减叶并落 Degraded；需减叶时建议叶数 = 本宽 / 目标间距 3，下限 1；合规时回写原叶数。
 * nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class OrchidLeafHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: LeafResult = LeafResult(
        leafCount = 0,
        pageWidth = 0,
        leafWidth = 0,
        spacing = 0,
        needTrim = false,
        advisedLeaves = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: LeafStage = LeafStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LeafMark = LeafMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: OrchidLeafStats = OrchidLeafStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: LeafEvent): LeafResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LeafEvent.Measure -> onMeasure(event)
            LeafEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(e: LeafEvent.Measure): LeafResult {
        if (e.leafCount < 0 || e.pageWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = LeafMark.INVALID
            lastHint = "orchidleaf-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = LeafStage.Failed
            return state
        }
        if (e.leafCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = LeafMark.LEAF_ZERO
            lastHint = "orchidleaf-leaf-zero"
            reasonCode = 0
            state = LeafResult(
                leafCount = 0,
                pageWidth = e.pageWidth,
                leafWidth = 0,
                spacing = 0,
                needTrim = false,
                advisedLeaves = 0,
            )
            configured = true
            stage = LeafStage.Empty
            return state
        }
        if (e.pageWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = LeafMark.WIDTH_ZERO
            lastHint = "orchidleaf-width-zero"
            reasonCode = 0
            state = LeafResult(
                leafCount = e.leafCount,
                pageWidth = 0,
                leafWidth = 0,
                spacing = 0,
                needTrim = false,
                advisedLeaves = 0,
            )
            configured = true
            stage = LeafStage.Empty
            return state
        }
        val leafWidth = e.pageWidth / e.leafCount
        val spacing = leafWidth / SPACING_HALF
        val needTrim = spacing < TRIM_BELOW
        val rawAdvised = e.pageWidth / TARGET_SPACING
        val advisedLeaves = if (needTrim) {
            if (rawAdvised < ADVISED_FLOOR) ADVISED_FLOOR else rawAdvised
        } else {
            e.leafCount
        }
        state = LeafResult(
            leafCount = e.leafCount,
            pageWidth = e.pageWidth,
            leafWidth = leafWidth,
            spacing = spacing,
            needTrim = needTrim,
            advisedLeaves = advisedLeaves,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            trimCount = stats.trimCount + if (needTrim) 1 else 0,
            leafTotal = stats.leafTotal + e.leafCount,
            widthTotal = stats.widthTotal + e.pageWidth,
        )
        lastMark = if (needTrim) LeafMark.TRIM else LeafMark.READY
        lastHint = if (needTrim) "orchidleaf-needs-trim" else ""
        refreshStage(needTrim)
        return state
    }

    private fun onReset(): LeafResult {
        state = LeafResult(
            leafCount = 0,
            pageWidth = 0,
            leafWidth = 0,
            spacing = 0,
            needTrim = false,
            advisedLeaves = 0,
        )
        configured = false
        stage = LeafStage.Empty
        reasonCode = 0
        lastMark = LeafMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(trim: Boolean) {
        if (stage == LeafStage.Failed) return
        stage = when {
            !configured -> LeafStage.Empty
            trim -> LeafStage.Degraded
            else -> LeafStage.Ready
        }
    }

    companion object {
        /** 交错系数：上下叶错半排，间距取单叶宽之半。 */
        const val SPACING_HALF = 2

        /** 减叶阈值：间距严格小于 3 判需减叶。 */
        const val TRIM_BELOW = 3

        /** 目标间距：需减叶时按每隙 3 回推建议叶数。 */
        const val TARGET_SPACING = 3

        /** 建议叶数下限：本宽很薄时也至少保留一叶。 */
        const val ADVISED_FLOOR = 1

        const val CODE_INVALID_INPUT = 1
    }
}
