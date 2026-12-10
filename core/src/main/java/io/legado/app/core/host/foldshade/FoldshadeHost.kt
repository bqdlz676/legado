package io.legado.app.core.host.foldshade

/**
 * 折面明暗 · 亮度迁移器（纯 JVM，可单测；为什么这样做：事件进、整数亮度快照出，
 * 明暗与高光规则收口在本类；适用条件：不渲染、不取系统钟、不碰平台类型，全整数运算）。
 *
 * 口径要点：
 * - ① 方向 0..7 环形编码，与左上折角（7）的环向差 0..4；顺光差 0 给最大抬升。
 * - ② 折面亮度 = 基准 + 顺光抬升 − 边长步长损耗，夹紧到 0..1000。
 * - ③ 背面亮度 = 折面亮度 × 背面占比 / 100；除数 100 为常量非零。
 * - ④ 高光仅在顺光且折边达到高光阈值时点亮。
 * - ⑤ 折边为 0 落 Empty；方向越界 / 边长为负进 Failed；空态下动作被拒。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class FoldshadeHost {

    private companion object {
        /** 方向环长（判据①）。 */
        const val DIR_COUNT = 8

        /** 折角所在方向：左上（判据①④）。 */
        const val CORNER_DIR = 7

        /** 折面亮度基准。 */
        const val BRIGHT_BASE = 620

        /** 亮度上限（判据②）。 */
        const val BRIGHT_MAX = 1000

        /** 亮度下限（判据②）。 */
        const val BRIGHT_MIN = 0

        /** 背面亮度占折面百分比（判据③）。 */
        const val BACK_RATIO = 55

        /** 每 px 折边损耗的亮度。 */
        const val SIDE_STEP = 2

        /** 高光点亮的最小折边 px（判据④）。 */
        const val HIGHLIGHT_MIN = 24

        /** 边长夹紧上限 px。 */
        const val MAX_SIDE = 1000

        /** 幂等哨兵：尚未携入输入时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前明暗快照（不可变，外部只读）。 */
    var state: ShadeResult = ShadeResult(
        side = 0,
        lightDir = 0,
        faceBright = 0,
        backBright = 0,
        highlight = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FoldshadeStage = FoldshadeStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FoldshadeMark = FoldshadeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FoldshadeStats = FoldshadeStats.Empty
        private set

    /** 当前生效折边 px。 */
    private var side: Int = 0

    /** 当前光照方向编码。 */
    private var lightDir: Int = 0

    /** 是否已携入折边（判据⑤ Empty 口径）。 */
    private var sideKnown: Boolean = false

    /** 上一条原始折边；幂等比对用，哨兵 −1。 */
    private var lastRawSide: Int = RAW_NONE

    /** 上一条原始方向；幂等比对用，哨兵 −1。 */
    private var lastRawDir: Int = RAW_NONE

    /** 降级置位：发生过夹紧即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FoldshadeEvent): ShadeResult {
        if (event !is FoldshadeEvent.Reset) {
            stats = stats.copy(eventTotal = stats.eventTotal + 1)
        }
        return when (event) {
            is FoldshadeEvent.SetSide -> onSetSide(event.side, event.nowMs)
            is FoldshadeEvent.SetLight -> onSetLight(event.dir, event.nowMs)
            is FoldshadeEvent.Reset -> onReset()
        }
    }

    private fun onSetSide(rawSide: Int, nowMs: Long): ShadeResult {
        if (stage == FoldshadeStage.Failed) {
            return reject()
        }
        if (rawSide < 0) {
            fail("折边边长非法：$rawSide")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawSide == 0) {
            side = 0
            sideKnown = false
            lastRawSide = RAW_NONE
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FoldshadeMark.EMPTY
            refreshStage()
            return publish()
        }

        sideKnown = true
        if (rawSide == lastRawSide) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FoldshadeMark.IDEMPOTENT
            return publish()
        }
        lastRawSide = rawSide

        val clamped = rawSide > MAX_SIDE
        val eff = if (clamped) MAX_SIDE else rawSide
        side = eff

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) FoldshadeMark.CLAMPED else FoldshadeMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLight(dir: Int, nowMs: Long): ShadeResult {
        if (stage == FoldshadeStage.Failed) {
            return reject()
        }
        if (!sideKnown) {
            lastMark = FoldshadeMark.EMPTY
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return publish()
        }
        if (dir < 0 || dir >= DIR_COUNT) {
            fail("光照方向非法：$dir")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (dir == lastRawDir) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FoldshadeMark.IDEMPOTENT
            return publish()
        }
        lastRawDir = dir
        lightDir = dir
        lastMark = FoldshadeMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ShadeResult {
        side = 0
        lightDir = 0
        sideKnown = false
        lastRawSide = RAW_NONE
        lastRawDir = RAW_NONE
        degraded = false
        stage = FoldshadeStage.Empty
        reason = ""
        lastMark = FoldshadeMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == FoldshadeStage.Failed) {
            return
        }
        stage = when {
            !sideKnown -> FoldshadeStage.Empty
            degraded -> FoldshadeStage.Degraded
            else -> FoldshadeStage.Ready
        }
    }

    private fun reject(): ShadeResult {
        lastMark = FoldshadeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FoldshadeStage.Failed
        lastMark = FoldshadeMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    /** 环向差：与折角方向的最短环距 0..4（判据①）。 */
    private fun ringDiff(dir: Int): Int {
        val plain = if (dir > CORNER_DIR) dir - CORNER_DIR else CORNER_DIR - dir
        val around = DIR_COUNT - plain
        return if (around < plain) around else plain
    }

    private fun publish(): ShadeResult {
        if (!sideKnown) {
            state = ShadeResult(
                side = 0,
                lightDir = lightDir,
                faceBright = 0,
                backBright = 0,
                highlight = false,
            )
            return state
        }
        val diff = ringDiff(lightDir)
        val lift = (DIR_COUNT / 2 - diff) * 100
        val raw = BRIGHT_BASE + lift - side * SIDE_STEP
        val face = when {
            raw > BRIGHT_MAX -> BRIGHT_MAX
            raw < BRIGHT_MIN -> BRIGHT_MIN
            else -> raw
        }
        val back = face * BACK_RATIO / 100
        val highlight = diff == 0 && side >= HIGHLIGHT_MIN
        state = ShadeResult(
            side = side,
            lightDir = lightDir,
            faceBright = face,
            backBright = back,
            highlight = highlight,
        )
        return state
    }
}
