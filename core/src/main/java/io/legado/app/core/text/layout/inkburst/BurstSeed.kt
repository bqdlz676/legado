package io.legado.app.core.text.layout.inkburst

import io.legado.app.core.random.DeterministicRng
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 墨爆播种：从触点按显式 [DeterministicRng] 撒出一批初始粒子。
 *
 * 确定性口径：角度、速度、寿命、回显种子全部由传入的 [random] 按固定次序派生；
 * 同一个子序列用两个新的同种子 [DeterministicRng] 各跑一遍，逐字段相等，供截图 / 回放钉帧。
 *
 * 边界口径：
 *  - [count] ≤ 0 返回空列表，不抛；
 *  - [spreadPx] < 0 钳到 0 并在 [BurstSeedResult.clamped] 标 `clamped`；
 *  - 出生位置钉在原点，初速沿全周均匀散出，速度量级随散布半径；先猛后缓的衰减在 Decay 做。
 */
object BurstSeed {

    /** 寿命区间（毫秒）：墨点先浓后散，差异由随机摊开，避免整批同生同灭。 */
    private const val LIFE_MIN_MS: Long = 400L
    private const val LIFE_MAX_MS: Long = 1200L

    /** 全周角；播种只做全向爆墨，定向张角归接线层二次过滤。 */
    private const val TWO_PI: Double = 2.0 * PI

    /**
     * 播种一批粒子。
     *
     * @param count 粒数；≤0 返回空。
     * @param originX 爆墨原点 x。
     * @param originY 爆墨原点 y。
     * @param spreadPx 散布半径（坐标单位）；<0 钳到 0。
     * @param random 显式随机源；同种子两次跑结果逐字段相等。
     */
    fun seed(
        count: Int,
        originX: Double,
        originY: Double,
        spreadPx: Double,
        random: DeterministicRng,
    ): BurstSeedResult {
        val clamped = spreadPx < 0.0
        val spread = if (clamped) 0.0 else spreadPx
        if (count <= 0) {
            return BurstSeedResult(emptyList(), clamped)
        }

        val particles = ArrayList<InkParticle>(count)
        repeat(count) { index ->
            val angle = random.nextDouble() * TWO_PI
            // 强度取 0.35..1.0：留出头档墨点最猛的一截，余下由阻尼逐步泄掉。
            val speed = spread * (0.35 + 0.65 * random.nextDouble())
            val lifeMs = LIFE_MIN_MS + random.nextLong(LIFE_MAX_MS - LIFE_MIN_MS + 1L)
            particles.add(
                InkParticle(
                    id = index.toLong(),
                    x = originX,
                    y = originY,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    lifeMs = lifeMs,
                    ageMs = 0L,
                    seed = random.nextLong(),
                )
            )
        }
        return BurstSeedResult(particles, clamped)
    }
}

/**
 * 单次播种回执：粒子快照 + 本次是否发生过参数钳制。
 *
 * @param particles 初始粒子；空批次为空列表。
 * @param clamped 散布半径为负被钳到 0 时为真。
 */
data class BurstSeedResult(
    val particles: List<InkParticle>,
    val clamped: Boolean,
)
