package io.legado.app.core.inkburst.field

import io.legado.app.core.inkburst.step.BurstParticle
import kotlin.math.hypot

/**
 * 互斥速度增量：某粒子应被推开的方向与幅值。
 */
data class RepelDelta(val id: Int, val dx: Double, val dy: Double)

/**
 * 粒子互斥近似：近距离两两推开，避免墨粒粘成一团。
 *
 * 〔为什么是近似〕墨爆同屏粒子数十粒量级，全对扫描 O(n²) 成本可接受，
 * 不建空间网格（网格维护与空闲槽清理对小批量反而是负担）；只对半径内的近邻算排斥。
 *
 * 〔确定性〕配对按下标升序两两组合，距离为 0 时按 id 序定方向，不依赖遍历哈希序；
 * 无随机源，同输入两次计算必得同一增量表。
 *
 * 〔分工边界〕本件只算排斥增量；不直接改粒子，叠加由 FieldHost 收口。
 */
object Repulsion {

    /**
     * 计算每粒的排斥增量。
     *
     * @param particles 在场粒子
     * @param radius 排斥半径（px）；≤0 或非有限返回空增量表
     * @param strength 排斥强度（0..1）：重叠越深推得越猛
     */
    fun compute(
        particles: List<BurstParticle>,
        radius: Double,
        strength: Double,
    ): List<RepelDelta> {
        if (radius <= 0.0 || !radius.isFinite()) return emptyList()
        val safeStrength = strength.coerceIn(0.0, 1.0)
        val deltas = HashMap<Int, DoubleArray>()
        for (p in particles) deltas[p.id] = DoubleArray(2)

        for (i in particles.indices) {
            for (j in i + 1 until particles.size) {
                val a = particles[i]
                val b = particles[j]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val dist = hypot(dx, dy)
                if (dist == 0.0) {
                    // 零距离退化：按 id 序给一个稳定水平方向，避免除零与每帧抖动。
                    if (safeStrength > 0.0) {
                        push(deltas, a.id, -1.0, 0.0, radius * safeStrength)
                        push(deltas, b.id, 1.0, 0.0, radius * safeStrength)
                    }
                    continue
                }
                // 距离在半径外不算近邻；重叠深度 = 1 - 距离 / 半径。
                if (dist >= radius) continue
                val overlap = (radius - dist) / radius
                val fx = dx / dist
                val fy = dy / dist
                val mag = overlap * radius * safeStrength
                // a 被推向 -f，b 被推向 +f；作用力对称，总增量和为零。
                push(deltas, a.id, -fx, -fy, mag)
                push(deltas, b.id, fx, fy, mag)
            }
        }
        return deltas.map { (id, v) -> RepelDelta(id, v[0], v[1]) }.sortedBy { it.id }
    }

    private fun push(
        deltas: HashMap<Int, DoubleArray>,
        id: Int,
        fx: Double,
        fy: Double,
        mag: Double,
    ) {
        val v = deltas[id] ?: return
        v[0] += fx * mag
        v[1] += fy * mag
    }
}
