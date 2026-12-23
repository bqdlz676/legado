package io.legado.app.ui2.fx.particle

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 墨爆粒子发射器：纯 Kotlin 物理积分，零 Compose 依赖，可在纯 JVM 单测复算。
 *
 * 物理约定（全部与帧率无关，以秒为 dt 积分）：
 *  - 重力：vy 每帧叠加 `0.6f * dt`；
 *  - 阻尼：速度乘 0.985f，按 60fps 基准折算成 dt 指数，掉帧 / 高刷屏上衰减幅度一致；
 *  - 寿命到即回收槽位，交还环形缓冲复用；
 *  - 方向、速度、寿命、尺寸全部由传入 seed 的整数哈希派生，禁止 Random。
 *
 * 粒子在场上限不由本类写死：爆发容量取构造参数，实际当帧渲染数量由预算层
 * （`ui2.fx.budget.BudgetGuard`）决定。
 */
class ParticleEmitter(val capacity: Int) {

    private val pool = ParticlePool(capacity)

    /**
     * 粒子总开关：false 时 [burst] 不再发放新粒子；在场残余仍由 [step] 按寿命自然回收。
     * 缺省 true（标准模式）。本类不读 SharedPreferences，开关值由渲染层读取偏好后
     * 镜像下来，保持物理件纯 JVM、可直接单测。
     */
    var enabled: Boolean = true

    /** 累计统计：发放 / 回收 / 满槽牺牲；只读，变更经帧循环产生。 */
    var stats: ParticleStats = ParticleStats.Zero
        private set

    /**
     * 在 (x, y) 爆发一团粒子。
     * @param count 本团目标粒数；超出容量时最老粒子被环形覆写并计入 overflow。
     * @param seed 整型种子；同 seed + 同次序必得同一团轨迹。
     */
    fun burst(x: Float, y: Float, count: Int, seed: Int) {
        if (!enabled) return
        if (count <= 0 || capacity <= 0) return
        repeat(count) { i ->
            val old = pool.acquire()
            val idx = pool.lastIndex()
            if (idx < 0) return@repeat
            if (old != null) stats = stats.bump(ParticleStats.Stat.OVERFLOW)

            val angle = hash01(seed, i) * TWO_PI
            val speed = 60f + hash01(seed, i + 1013) * 160f
            val life = 0.5f + hash01(seed, i + 2027) * 0.7f
            val size = 2f + hash01(seed, i + 3037) * 4f
            pool[idx] = Particle(
                x = x,
                y = y,
                vx = cos(angle) * speed,
                vy = sin(angle) * speed,
                life = life,
                maxLife = life,
                size = size,
                seed = seed,
            )
            stats = stats.bump(ParticleStats.Stat.EMITTED)
        }
    }

    /**
     * 推进一帧物理积分。
     * @param dt 距上一帧的秒数；dt ≤ 0 时位置与寿命一律不动，直接返回在册数。
     * @return 本帧结束后在册粒子数。
     */
    fun step(dt: Float): Int {
        if (dt <= 0f) return pool.liveCount()
        val damp = Math.pow(DAMP_BASE.toDouble(), (dt * 60f).toDouble()).toFloat()
        val gravity = GRAVITY * dt
        repeat(capacity) { i ->
            val p = pool[i] ?: return@repeat
            if (!p.alive) return@repeat
            val life = p.life - dt
            if (life <= 0f) {
                pool.release(i)
                stats = stats.bump(ParticleStats.Stat.RECYCLED)
                return@repeat
            }
            val nextVx = p.vx * damp
            val nextVy = (p.vy + gravity) * damp
            pool[i] = p.copy(
                x = p.x + p.vx * dt,
                y = p.y + p.vy * dt,
                vx = nextVx,
                vy = nextVy,
                life = life,
            )
        }
        return pool.liveCount()
    }

    /** 当前在册粒子快照（列表副本，渲染层可安全遍历）。 */
    fun snapshot(): List<Particle> {
        val out = ArrayList<Particle>(pool.liveCount())
        repeat(capacity) { i -> pool[i]?.let(out::add) }
        return out
    }

    /** 当前在册粒子数。 */
    fun liveCount(): Int = pool.liveCount()

    private companion object {
        const val DAMP_BASE = 0.985f
        const val GRAVITY = 0.6f
        val TWO_PI = (PI * 2f).toFloat()

        /** 整数哈希归一化到 0f..1f；纯位运算，不碰 Random。 */
        fun hash01(seed: Int, salt: Int): Float {
            var h = seed * 31 + salt * 17
            h = h xor (h ushr 16)
            h *= 0x45d9f3b
            h = h xor (h ushr 13)
            h *= 0x27d4eb2d
            h = h xor (h ushr 16)
            return (h and 0x7FFFFFFF).toFloat() / 2147483647f
        }
    }
}
