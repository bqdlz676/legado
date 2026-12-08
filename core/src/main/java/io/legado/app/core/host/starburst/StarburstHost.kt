package io.legado.app.core.host.starburst

/**
 * 角芒宿主（纯 JVM 整数几何参数，不做渲染；为什么这样做：事件进、快照出，角数 / 半径的
 * 钳位与均分角、顶点整数表收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不取随机、不碰平台类型，时间一律由调用方入参）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 角数 spikes 钳到 [SPIKE_MIN, SPIKE_MAX]，越界计 clamped。
 * - ② 半径 radius 钳到 [RADIUS_MIN, RADIUS_MAX]，越界计 clamped。
 * - ③ 角数 / 半径为负落 Failed；其余非法走软区间钳位。
 * - ④ 角度均分表：angle_i = (i × 360) / spikes，整数度，mod 360。
 * - ⑤ 顶点坐标：x / y 走整数三角函数近似表；尖角角宽 = 360 / spikes（整除）。
 * - ⑥ 角数 > 24 标记 trimNeeded；四态 Ready / Degraded / Empty / Failed。
 */
class StarburstHost {

    private companion object {
        /** 角数下限（判据①）。 */
        const val SPIKE_MIN = 3

        /** 角数上限（判据①）。 */
        const val SPIKE_MAX = 32

        /** 半径下限（判据②）。 */
        const val RADIUS_MIN = 8

        /** 半径上限（判据②）。 */
        const val RADIUS_MAX = 2000

        /** 减角阈值：角数超过该值即需减角（判据⑥）。 */
        const val TRIM_LIMIT = 24

        /** 正弦近似表（×1000），0 / 15 / 30 / 45 / 60 / 75 / 90 度（判据⑤）。 */
        val SIN15 = intArrayOf(0, 259, 500, 707, 866, 966, 1000)

        /** 余弦近似表（×1000），0 / 15 / 30 / 45 / 60 / 75 / 90 度（判据⑤）。 */
        val COS15 = intArrayOf(1000, 966, 866, 707, 500, 259, 0)
    }

    /** 当前角芒快照（不可变，外部只读）。 */
    var state: BurstState = BurstState(
        spec = BurstSpec(spikes = 0, radius = 0),
        vertices = emptyList(),
        spikeWidthDeg = 0,
        trimNeeded = false,
        clamped = false,
        idempotent = false,
        lastMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: StarburstStage = StarburstStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StarburstMark = StarburstMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: StarburstStats = StarburstStats.Empty
        private set

    /** 是否已提交过角芒；未提交落 Empty（判据⑥）。 */
    private var hasBurst: Boolean = false

    /** 降级置位：发生过 clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一条原始输入；用于判据幂等比对。 */
    private var hasLast: Boolean = false
    private var lastSpikes: Int = 0
    private var lastRadius: Int = 0

    /** 当前钳位后规格与顶点表。 */
    private var safeSpec: BurstSpec = BurstSpec(spikes = 0, radius = 0)
    private var vertices: List<BurstVertex> = emptyList()
    private var safeWidth: Int = 0
    private var safeTrim: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: StarburstEvent): BurstState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StarburstEvent.SetBurst -> onSetBurst(event.spikes, event.radius, event.nowMs)
            StarburstEvent.Reset -> onReset()
        }
    }

    private fun onSetBurst(spikes: Int, radius: Int, nowMs: Long): BurstState {
        if (stage == StarburstStage.Failed) {
            return reject()
        }
        if (spikes < 0 || radius < 0) {
            return fail("角数或半径为负：spikes=$spikes radius=$radius")
        }

        val spikesClamped = spikes < SPIKE_MIN || spikes > SPIKE_MAX
        val radiusClamped = radius < RADIUS_MIN || radius > RADIUS_MAX
        val clamped = spikesClamped || radiusClamped

        val safeSpikes = spikes.coerceIn(SPIKE_MIN, SPIKE_MAX)
        val safeRadius = radius.coerceIn(RADIUS_MIN, RADIUS_MAX)

        val idempotent = hasLast && lastSpikes == spikes && lastRadius == radius
        hasLast = true
        lastSpikes = spikes
        lastRadius = radius

        safeSpec = BurstSpec(spikes = safeSpikes, radius = safeRadius)
        vertices = buildVertices(safeSpikes, safeRadius)
        safeWidth = 360 / safeSpikes
        safeTrim = safeSpikes > TRIM_LIMIT
        hasBurst = true
        degraded = degraded || clamped

        when {
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = StarburstMark.IDEMPOTENT
            }
            clamped -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = StarburstMark.CLAMPED
            }
            else -> lastMark = StarburstMark.PLAIN
        }
        stats = stats.copy(
            successCount = stats.successCount + 1,
            vertexTotal = stats.vertexTotal + vertices.size,
        )
        refreshStage()
        return publish(clamped = clamped, idempotent = idempotent, nowMs = nowMs)
    }

    private fun onReset(): BurstState {
        hasBurst = false
        degraded = false
        hasLast = false
        vertices = emptyList()
        safeSpec = BurstSpec(spikes = 0, radius = 0)
        safeWidth = 0
        safeTrim = false
        stage = StarburstStage.Empty
        reason = ""
        lastMark = StarburstMark.PLAIN
        return publish(clamped = false, idempotent = false, nowMs = state.lastMs)
    }

    /** 按均分角表与整数三角函数近似表生成顶点表（判据④⑤）。 */
    private fun buildVertices(spikes: Int, radius: Int): List<BurstVertex> {
        val out = ArrayList<BurstVertex>(spikes)
        for (i in 0 until spikes) {
            val angle = ((i * 360) / spikes) % 360
            val (cos, sin) = trig(angle)
            val x = radius * cos / 1000
            val y = radius * sin / 1000
            out.add(BurstVertex(index = i, angleDeg = angle, x = x, y = y))
        }
        return out
    }

    /** 整数三角函数近似：先按象限折到 0–90 度，再走 15 度步长表就近取值（判据⑤）。 */
    private fun trig(angleDeg: Int): Pair<Int, Int> {
        val a = ((angleDeg % 360) + 360) % 360
        val quadrant = a / 90
        val rem = a % 90
        val idx = ((rem + 7) / 15).coerceIn(0, 6)
        val sin = SIN15[idx]
        val cos = COS15[idx]
        return when (quadrant) {
            0 -> cos to sin
            1 -> -sin to cos
            2 -> -cos to -sin
            else -> sin to -cos
        }
    }

    private fun refreshStage() {
        if (stage == StarburstStage.Failed) {
            return
        }
        stage = when {
            !hasBurst -> StarburstStage.Empty
            degraded -> StarburstStage.Degraded
            else -> StarburstStage.Ready
        }
    }

    private fun reject(): BurstState {
        lastMark = StarburstMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(clamped = false, idempotent = false, nowMs = state.lastMs)
    }

    private fun fail(message: String): BurstState {
        stage = StarburstStage.Failed
        reason = message
        lastMark = StarburstMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(clamped = false, idempotent = false, nowMs = state.lastMs)
    }

    private fun publish(clamped: Boolean, idempotent: Boolean, nowMs: Long): BurstState {
        state = BurstState(
            spec = safeSpec,
            vertices = vertices,
            spikeWidthDeg = safeWidth,
            trimNeeded = safeTrim,
            clamped = clamped,
            idempotent = idempotent,
            lastMs = nowMs,
        )
        return state
    }
}
