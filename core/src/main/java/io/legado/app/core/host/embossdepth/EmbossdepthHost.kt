package io.legado.app.core.host.embossdepth

/**
 * 压花深度与光照方向状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：深度 0–10 合法，小于 0 落 Failed，大于 10 夹紧到 10 并记 Degraded；
 * 方向 0–7 八方位，越界落 Failed；高光宽 / 暗边宽按方位分组系数放大后夹紧 0–100；
 * 深度达到 [HURT_THRESHOLD] 判伤纸，伤纸余量 = 夹紧后深度 - 阈值。
 */
class EmbossdepthHost {

    /** 当前装配结果（不可变，外部只读）。 */
    var state: DepthResult = DepthResult(highlightTop = 0, shadowBottom = 0, paperHurt = false, hurtMargin = 0, sector = 0)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: DepthStage = DepthStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DepthMark = DepthMark.PLAIN
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 最近一次事件时间戳；未装配为 0。 */
    var lastEventMs: Long = 0L
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: EmbossdepthStats = EmbossdepthStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再分派到装配判定或复位分支。
     * 先计总量是为了让观测打点连同非法与复位事件一起覆盖，不漏统计被拒收的入参。
     */
    fun dispatch(event: DepthEvent): DepthResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DepthEvent.Define -> onDefine(event)
            DepthEvent.Reset -> onReset()
        }
    }

    private fun onDefine(e: DepthEvent.Define): DepthResult {
        if (e.depth < DEPTH_MIN || e.direction < DIR_MIN || e.direction > DIR_MAX) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = DepthMark.INVALID
            lastHint = "invalid-emboss-depth"
            reasonCode = CODE_INVALID_INPUT
            stage = DepthStage.Failed
            lastEventMs = e.nowMs
            return state
        }
        val depthClamped: Boolean
        val depthAdj: Int
        if (e.depth > DEPTH_MAX) {
            depthClamped = true
            depthAdj = DEPTH_MAX
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastHint = "depth-clamped"
        } else {
            depthClamped = false
            depthAdj = e.depth
            lastHint = ""
        }
        val sector = sectorOf(e.direction)
        val hlFactor = hlFactorOf(sector)
        val shFactor = shFactorOf(sector)
        val highlightTop = (depthAdj * hlFactor).coerceIn(0, WIDTH_MAX)
        val shadowBottom = (depthAdj * shFactor).coerceIn(0, WIDTH_MAX)
        val paperHurt = depthAdj >= HURT_THRESHOLD
        val hurtMargin = if (paperHurt) depthAdj - HURT_THRESHOLD else 0
        state = DepthResult(
            highlightTop = highlightTop,
            shadowBottom = shadowBottom,
            paperHurt = paperHurt,
            hurtMargin = hurtMargin,
            sector = sector,
        )
        configured = true
        reasonCode = 0
        lastEventMs = e.nowMs
        val bandMark = when {
            paperHurt -> {
                stats = stats.copy(hurtCount = stats.hurtCount + 1)
                DepthMark.HURT
            }
            depthAdj == 0 -> {
                stats = stats.copy(plainCount = stats.plainCount + 1)
                DepthMark.PLAIN
            }
            depthAdj <= SHALLOW_MAX -> {
                stats = stats.copy(shallowCount = stats.shallowCount + 1)
                DepthMark.SHALLOW
            }
            depthAdj <= MEDIUM_MAX -> {
                stats = stats.copy(deepCount = stats.deepCount + 1)
                DepthMark.MEDIUM
            }
            else -> {
                stats = stats.copy(deepCount = stats.deepCount + 1)
                DepthMark.DEEP
            }
        }
        if (sector == DepthSector.TOP.code) {
            stats = stats.copy(topSectorCount = stats.topSectorCount + 1)
        }
        lastMark = if (depthClamped) DepthMark.DEPTH_CLAMP else bandMark
        refreshStage()
        return state
    }

    /** 方位分组：0/1/7 顶光，2/6 侧光，3/4/5 底光。 */
    private fun sectorOf(direction: Int): Int = when (direction) {
        0, 1, 7 -> DepthSector.TOP.code
        2, 6 -> DepthSector.SIDE.code
        else -> DepthSector.BOTTOM.code
    }

    private fun hlFactorOf(sector: Int): Int = when (sector) {
        DepthSector.TOP.code -> TOP_HL
        DepthSector.BOTTOM.code -> BOTTOM_HL
        else -> SIDE_FACTOR
    }

    private fun shFactorOf(sector: Int): Int = when (sector) {
        DepthSector.TOP.code -> TOP_SH
        DepthSector.BOTTOM.code -> BOTTOM_SH
        else -> SIDE_FACTOR
    }

    private fun onReset(): DepthResult {
        state = DepthResult(highlightTop = 0, shadowBottom = 0, paperHurt = false, hurtMargin = 0, sector = 0)
        configured = false
        stage = DepthStage.Empty
        reasonCode = 0
        lastMark = DepthMark.PLAIN
        lastHint = ""
        lastEventMs = 0L
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == DepthStage.Failed) return
        stage = when {
            !configured -> DepthStage.Empty
            stats.clampedCount > 0 -> DepthStage.Degraded
            else -> DepthStage.Ready
        }
    }

    companion object {
        const val DEPTH_MIN = 0
        const val DEPTH_MAX = 10
        const val DIR_MIN = 0
        const val DIR_MAX = 7
        const val HURT_THRESHOLD = 9
        const val SHALLOW_MAX = 3
        const val MEDIUM_MAX = 6
        const val WIDTH_MAX = 100
        const val TOP_HL = 12
        const val TOP_SH = 8
        const val SIDE_FACTOR = 10
        const val BOTTOM_HL = 8
        const val BOTTOM_SH = 12
        const val CODE_INVALID_INPUT = 1
    }
}
