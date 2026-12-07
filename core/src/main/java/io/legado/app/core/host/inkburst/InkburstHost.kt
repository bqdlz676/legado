package io.legado.app.core.host.inkburst

import kotlin.math.abs

/**
 * 墨点爆发宿主（纯 JVM 整数物理参数，不做渲染；为什么这样做：事件进、快照出，中心坐标 /
 * 强度 / 粒子数的钳位与等分角、初速整数表收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不取随机、不碰平台类型，时间一律由调用方入参）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 粒子数 count 钳到 [COUNT_MIN, COUNT_MAX]，越界计 clamped。
 * - ② 强度 strength 钳到 [STRENGTH_MIN, STRENGTH_MAX]，越界计 clamped。
 * - ③ 中心点 cx / cy 钳到 [COORD_MIN, COORD_MAX]，越界计 clamped；超出硬边界落 Failed。
 * - ④ 角度等分表：angle_i = (i × 360) / count，整数度，mod 360。
 * - ⑤ 初速：speed_i = strength × 环带因子 / 1000；vx / vy 走整数三角函数近似表。
 * - ⑥ 四态 Ready / Degraded（clamped）/ Empty（未提交爆发）/ Failed（硬边界非法）。
 */
class InkburstHost {

    private companion object {
        /** 粒子数下限（判据①）。 */
        const val COUNT_MIN = 1

        /** 粒子数上限（判据①）。 */
        const val COUNT_MAX = 64

        /** 强度下限（判据②）。 */
        const val STRENGTH_MIN = 1

        /** 强度上限（判据②）。 */
        const val STRENGTH_MAX = 1000

        /** 中心坐标软区间下限（判据③）。 */
        const val COORD_MIN = -4096

        /** 中心坐标软区间上限（判据③）。 */
        const val COORD_MAX = 4096

        /** 中心坐标硬边界：超出即 Failed（判据⑥）。 */
        const val HARD_COORD = 200_000

        /** 环带因子表（千分比）：外圈 / 内圈 / 中圈轮换（判据⑤）。 */
        val RING_FACTORS = intArrayOf(1000, 720, 860)

        /** 正弦近似表（×1000），0 / 15 / 30 / 45 / 60 / 75 / 90 度（判据⑤）。 */
        val SIN15 = intArrayOf(0, 259, 500, 707, 866, 966, 1000)

        /** 余弦近似表（×1000），0 / 15 / 30 / 45 / 60 / 75 / 90 度（判据⑤）。 */
        val COS15 = intArrayOf(1000, 966, 866, 707, 500, 259, 0)
    }

    /** 当前爆发快照（不可变，外部只读）。 */
    var state: BurstState = BurstState(
        spec = BurstSpec(cx = 0, cy = 0, strength = 0, count = 0),
        particles = emptyList(),
        clamped = false,
        idempotent = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkburstStage = InkburstStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkburstMark = InkburstMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkburstStats = InkburstStats.Empty
        private set

    /** 是否已提交过爆发；未提交落 Empty（判据⑥）。 */
    private var hasBurst: Boolean = false

    /** 降级置位：发生过 clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一条原始输入；用于判据幂等比对。 */
    private var hasLast: Boolean = false
    private var lastCx: Int = 0
    private var lastCy: Int = 0
    private var lastStrength: Int = 0
    private var lastCount: Int = 0

    /** 当前钳位后规格与粒子表。 */
    private var safeSpec: BurstSpec = BurstSpec(cx = 0, cy = 0, strength = 0, count = 0)
    private var particles: List<BurstParticle> = emptyList()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkburstEvent): BurstState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkburstEvent.SetBurst -> onSetBurst(event.cx, event.cy, event.strength, event.count)
            InkburstEvent.Reset -> onReset()
        }
    }

    private fun onSetBurst(cx: Int, cy: Int, strength: Int, count: Int): BurstState {
        if (stage == InkburstStage.Failed) {
            return reject()
        }
        if (abs(cx) > HARD_COORD || abs(cy) > HARD_COORD) {
            return fail("中心坐标超出硬边界：($cx, $cy)")
        }

        val coordClamped = cx < COORD_MIN || cx > COORD_MAX || cy < COORD_MIN || cy > COORD_MAX
        val strengthClamped = strength < STRENGTH_MIN || strength > STRENGTH_MAX
        val countClamped = count < COUNT_MIN || count > COUNT_MAX
        val clamped = coordClamped || strengthClamped || countClamped

        val safeCx = cx.coerceIn(COORD_MIN, COORD_MAX)
        val safeCy = cy.coerceIn(COORD_MIN, COORD_MAX)
        val safeStrength = strength.coerceIn(STRENGTH_MIN, STRENGTH_MAX)
        val safeCount = count.coerceIn(COUNT_MIN, COUNT_MAX)

        val idempotent = hasLast && lastCx == cx && lastCy == cy &&
            lastStrength == strength && lastCount == count
        hasLast = true
        lastCx = cx
        lastCy = cy
        lastStrength = strength
        lastCount = count

        safeSpec = BurstSpec(cx = safeCx, cy = safeCy, strength = safeStrength, count = safeCount)
        particles = buildParticles(safeCount, safeStrength)
        hasBurst = true
        degraded = degraded || clamped

        when {
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkburstMark.IDEMPOTENT
            }
            clamped -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkburstMark.CLAMPED
            }
            else -> lastMark = InkburstMark.PLAIN
        }
        stats = stats.copy(
            successCount = stats.successCount + 1,
            particleTotal = stats.particleTotal + particles.size,
        )
        refreshStage()
        return publish(clamped = clamped, idempotent = idempotent)
    }

    private fun onReset(): BurstState {
        hasBurst = false
        degraded = false
        hasLast = false
        particles = emptyList()
        safeSpec = BurstSpec(cx = 0, cy = 0, strength = 0, count = 0)
        stage = InkburstStage.Empty
        reason = ""
        lastMark = InkburstMark.PLAIN
        return publish(clamped = false, idempotent = false)
    }

    /** 按等分角表与整数三角函数近似表生成粒子初速表（判据④⑤）。 */
    private fun buildParticles(count: Int, strength: Int): List<BurstParticle> {
        val out = ArrayList<BurstParticle>(count)
        for (i in 0 until count) {
            val angle = ((i * 360) / count) % 360
            val factor = RING_FACTORS[i % RING_FACTORS.size]
            val speed = (strength * factor / 1000).coerceIn(STRENGTH_MIN, STRENGTH_MAX)
            val (cos, sin) = trig(angle)
            val vx = speed * cos / 1000
            val vy = speed * sin / 1000
            out.add(BurstParticle(index = i, angleDeg = angle, speed = speed, vx = vx, vy = vy))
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
        if (stage == InkburstStage.Failed) {
            return
        }
        stage = when {
            !hasBurst -> InkburstStage.Empty
            degraded -> InkburstStage.Degraded
            else -> InkburstStage.Ready
        }
    }

    private fun reject(): BurstState {
        lastMark = InkburstMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(clamped = false, idempotent = false)
    }

    private fun fail(message: String): BurstState {
        stage = InkburstStage.Failed
        reason = message
        lastMark = InkburstMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(clamped = false, idempotent = false)
    }

    private fun publish(clamped: Boolean, idempotent: Boolean): BurstState {
        state = BurstState(
            spec = safeSpec,
            particles = particles,
            clamped = clamped,
            idempotent = idempotent,
        )
        return state
    }
}
