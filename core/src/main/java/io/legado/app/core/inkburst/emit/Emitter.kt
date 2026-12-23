package io.legado.app.core.inkburst.emit

import kotlin.math.cos
import kotlin.math.sin

/**
 * 墨爆发射器：按规格在发射锥内分配初速，超上限截断并留痕。
 *
 * 〔为什么需要本件〕锥角张开、速率分化、上限截断三处口径收口在一处：
 * 调用侧只给出生点与请求粒数，得到确定性批次；截断掉了多少粒、是否触顶，写进回执。
 *
 * 〔分工边界〕本件只产初始快照；不积分位移、不判寿命、不入粒子池。
 * 既有对照 FQN：core.motion.particle.ParticleSpawn 是索引×种子哈希的无状态初速函数；
 * 本件持规格与批次截断留痕，两者按 FQN 隔离，互不引用。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机源；同 (spec, origin, requested, batchSeq, dtMs)
 * 两次发射必得同一批。
 */
class Emitter(private val spec: EmitterSpec) {

    /**
     * 一批发射结果。
     *
     * @property particles 实际产出的粒子（按 id 升序）
     * @property requested 请求粒数（截断前）
     * @property emitted 实际产出粒数
     * @property dropped 因上限截断丢弃的粒数
     * @property capped 是否触到 [EmitterSpec.maxCount] 上限
     */
    data class EmitResult(
        val particles: List<EmitParticle>,
        val requested: Int,
        val emitted: Int,
        val dropped: Int,
        val capped: Boolean,
    ) {
        init {
            // 回执计数自洽：产出 + 丢弃 = 请求；请求非负，供调用侧核对留痕。
            check(emitted + dropped == requested) { "回执计数不自洽" }
            check(requested >= 0) { "请求粒数不可为负" }
        }
    }

    /**
     * 执行一批发射。
     *
     * @param ox 出生点 x（px）
     * @param oy 出生点 y（px）
     * @param requested 请求粒数；<0 收敛为 0
     * @param batchSeq 批次序号：混入种子，区分同规格连续两批
     * @param dtMs 帧步长（ms）：发射批本身不积分，入参保留帧节奏口径；≤0 不改变截断
     */
    fun emit(
        ox: Double,
        oy: Double,
        requested: Int,
        batchSeq: Int,
        dtMs: Long,
    ): EmitResult {
        // 请求数夹到非负：负请求属于坏输入，按空批处理而不是抛异常阻断爆发。
        val want = requested.coerceAtLeast(0)
        // 上限截断：只取前 maxCount 粒；被截部分计入 dropped 留痕，供掉帧降档回放核对。
        val emittedCount = minOf(want, spec.maxCount)
        val dropped = want - emittedCount
        val rng = LcgSequence(spec.seed xor batchSeq)
        val particles = ArrayList<EmitParticle>(emittedCount)
        for (id in 0 until emittedCount) {
            // 锥角：基准角 ± 半宽内按确定性序列张开；半宽为 0 时全粒同向。
            val angle = spec.baseAngle + rng.nextSigned(spec.safeSpread)
            // 速率：基准速率乘 [0.5, 1.0] 活力分化；活力 0.5 兜底避免静止粒贴在出生点。
            val vigor = 0.5 + 0.5 * rng.nextUnit()
            val speed = spec.baseSpeed * vigor
            particles.add(
                EmitParticle(
                    id = id,
                    x = ox,
                    y = oy,
                    vx = speed * cos(angle),
                    vy = speed * sin(angle),
                    angle = angle,
                    speed = speed,
                    energy = vigor,
                ),
            )
        }
        return EmitResult(
            particles = particles,
            requested = want,
            emitted = emittedCount,
            dropped = dropped,
            capped = want > spec.maxCount,
        )
    }
}
