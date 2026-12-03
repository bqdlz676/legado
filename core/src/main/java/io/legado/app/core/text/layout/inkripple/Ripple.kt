package io.legado.app.core.text.layout.inkripple

/**
 * 墨滴波纹单圈快照（不可变；推进 / 衰减 / 反射由 RadiusCurve、AlphaCurve、EdgeReflect
 * 另算，不改本对象）。
 *
 * 口径：
 *  - [lifeMs] ≤ 0 视为 [invalid]：出生即非法，不参与存活判定与统计平均；
 *  - [bornMs] 为出生时刻（内核时钟毫秒），[lifeMs] 为总寿命；进度按 nowMs 归一到 0..1；
 *  - [maxRadiusPx] ≤0 或非有限值钳到 1.0 并在 [clamped] 标 `clamped`：半径不能为负或空。
 *
 * @param cx 圆心 x（内核坐标系，单位由接线层约定）。
 * @param cy 圆心 y。
 * @param bornMs 出生时刻（毫秒）。
 * @param lifeMs 总寿命（毫秒）；≤0 非法。
 * @param maxRadiusPx 最大半径（坐标单位）；≤0 钳 1。
 * @param seed 派生本波纹的随机种子回显，便于复现单帧。
 * @param clamped 构造期半径被钳制时为真。
 */
data class Ripple(
    val cx: Double,
    val cy: Double,
    val bornMs: Long,
    val lifeMs: Long,
    val maxRadiusPx: Double,
    val seed: Long,
    val clamped: Boolean = false,
) {
    /** 寿命 ≤0 即非法：负寿命语义不成立，入口先拦，不拖进曲线推进。 */
    val invalid: Boolean get() = lifeMs <= 0L

    /** 寿命进度 0..1；非法按 0 收口，nowMs 越界钳入，非法寿命不除零。 */
    fun progressAt(nowMs: Long): Double {
        if (invalid) return 0.0
        val raw = (nowMs - bornMs).toDouble() / lifeMs
        return raw.coerceIn(0.0, 1.0)
    }

    /** 存活：非非法且时刻落在 [出生, 到寿) 半开区间；到寿当帧回收，不留下一帧。 */
    fun isAliveAt(nowMs: Long): Boolean =
        !invalid && nowMs >= bornMs && nowMs < bornMs + lifeMs

    companion object {
        /**
         * 构造入口：半径 ≤0 / 非有限钳到 1.0 并留 [clamped] 痕；其余字段原样回显。
         */
        fun create(
            cx: Double,
            cy: Double,
            bornMs: Long,
            lifeMs: Long,
            maxRadiusPx: Double,
            seed: Long,
        ): Ripple {
            val bad = !maxRadiusPx.isFinite() || maxRadiusPx <= 0.0
            val radius = if (bad) 1.0 else maxRadiusPx
            return Ripple(cx, cy, bornMs, lifeMs, radius, seed, clamped = bad)
        }
    }
}
