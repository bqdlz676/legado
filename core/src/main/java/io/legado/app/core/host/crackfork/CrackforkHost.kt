package io.legado.app.core.host.crackfork

/**
 * 冰裂纹分叉 · 迁移器（纯 JVM，可单测；为什么这样做：事件进、整数分叉快照出，
 * 分叉间距、点数、分段与限深规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 分叉间距 = 30 + 分叉角 / 6；分叉点 = 主裂长 / 间距；每段长 = 主裂长 /（分叉点 + 1），除数恒正。
 * - ② 限深 = 主裂长 > 180 且分叉角 > 100；大角长裂易穿坯，需限深。
 * - ③ 主裂长为 0 落 Empty；主裂长 < 0 或分叉角越出 0–180 进 Failed；空态 / Failed 下动作被拒。
 * - ④ 角 0–9 度过窄记 NARROW；主裂落不下分叉点记 SPARSE；二者均为 Degraded。
 * - ⑤ 连续相同主裂长与分叉角幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class CrackforkHost {

    private companion object {
        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1

        /** 限深触发主裂长下限（毫米）：长于此值且角过大易穿坯。 */
        const val DEPTH_LIMIT_LEN = 180

        /** 限深触发分叉角下限（度）：长裂且角过大需限深。 */
        const val DEPTH_LIMIT_ANGLE = 100
    }

    /** 当前分叉快照（不可变，外部只读）。 */
    var state: CrackforkResult = CrackforkResult(
        mainLen = 0,
        forkAngle = 0,
        spacing = 0,
        forkPoints = 0,
        segmentLen = 0,
        needDepthLimit = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: CrackforkStage = CrackforkStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CrackforkMark = CrackforkMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CrackforkStats = CrackforkStats.Empty
        private set

    /** 当前主裂纹长。 */
    private var mainLen: Int = 0

    /** 当前分叉角（度）。 */
    private var forkAngle: Int = 0

    /** 是否已携入规格（判据③ Empty 口径）。 */
    private var forkKnown: Boolean = false

    /** 上一条原始主裂长；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawLen: Int = RAW_NONE

    /** 上一条原始分叉角；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawAngle: Int = RAW_NONE

    /** 降级置位：发生过角窄或无分叉即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CrackforkEvent): CrackforkResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CrackforkEvent.ForkSet -> onForkSet(event.mainLen, event.forkAngle, event.nowMs)
            is CrackforkEvent.Reset -> onReset()
        }
    }

    private fun onForkSet(rawLen: Int, rawAngle: Int, nowMs: Long): CrackforkResult {
        if (stage == CrackforkStage.Failed) {
            return reject()
        }
        if (rawLen < 0 || rawAngle < 0 || rawAngle > 180) {
            fail("分叉规格非法：mainLen=$rawLen forkAngle=$rawAngle")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawLen == lastRawLen && rawAngle == lastRawAngle) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = CrackforkMark.IDEMPOTENT
            return publish()
        }
        lastRawLen = rawLen
        lastRawAngle = rawAngle
        forkKnown = true
        mainLen = rawLen
        forkAngle = rawAngle

        if (rawLen == 0) {
            degraded = false
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = CrackforkMark.EMPTY
            refreshStage()
            return publish()
        }

        val narrow = rawAngle <= 9
        val spacing = 30 + rawAngle / 6
        val points = rawLen / spacing
        val sparse = points == 0
        degraded = narrow || sparse
        when {
            narrow -> {
                lastMark = CrackforkMark.NARROW
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
            }
            sparse -> {
                lastMark = CrackforkMark.SPARSE
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
            }
            else -> {
                lastMark = CrackforkMark.PLAIN
                stats = stats.copy(successCount = stats.successCount + 1)
            }
        }
        if (rawLen > DEPTH_LIMIT_LEN && rawAngle > DEPTH_LIMIT_ANGLE) {
            stats = stats.copy(limitedCount = stats.limitedCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): CrackforkResult {
        mainLen = 0
        forkAngle = 0
        forkKnown = false
        lastRawLen = RAW_NONE
        lastRawAngle = RAW_NONE
        degraded = false
        stage = CrackforkStage.Empty
        reason = ""
        lastMark = CrackforkMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == CrackforkStage.Failed) {
            return
        }
        stage = when {
            !forkKnown || mainLen == 0 -> CrackforkStage.Empty
            degraded -> CrackforkStage.Degraded
            else -> CrackforkStage.Ready
        }
    }

    private fun reject(): CrackforkResult {
        lastMark = CrackforkMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = CrackforkStage.Failed
        lastMark = CrackforkMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): CrackforkResult {
        val curSpacing = if (forkAngle >= 0) 30 + forkAngle / 6 else 0
        val points = if (curSpacing > 0 && mainLen > 0) mainLen / curSpacing else 0
        val segment = if (points + 1 > 0) mainLen / (points + 1) else 0
        val limit = mainLen > DEPTH_LIMIT_LEN && forkAngle > DEPTH_LIMIT_ANGLE
        val result = CrackforkResult(
            mainLen = mainLen,
            forkAngle = forkAngle,
            spacing = curSpacing,
            forkPoints = points,
            segmentLen = segment,
            needDepthLimit = limit,
        )
        state = result
        return result
    }
}
