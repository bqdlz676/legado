package io.legado.app.core.text.layout.tatter

import io.legado.app.core.random.DeterministicRng
import kotlin.math.hypot
import kotlin.math.min

/**
 * 单颗虫蛀孔：圆心 + 半径（不可变）。
 *
 * @param cx 圆心 x（页内坐标）。
 * @param cy 圆心 y。
 * @param radiusPx 半径（坐标单位）。
 */
data class Hole(val cx: Double, val cy: Double, val radiusPx: Double)

/**
 * 孔位场回执：确定性孔位列表 + 非法留痕。
 *
 * @property holes 按播种次序排列的孔位，便于同种子逐字段对账。
 * @property seed 派生本场的随机种子回显。
 * @property invalid 页宽 / 页高 ≤0 或非有限时为真，此时 [holes] 为空。
 */
data class HoleFieldResult(
    val holes: List<Hole>,
    val seed: Long,
    val invalid: Boolean,
)

/**
 * 按种子确定性出孔：同一页两次播种逐字段相等，翻页重绘不得跳动。
 *
 * 〔落位口径〕每孔整圆落在页内：圆心 ∈ [r, W−r] × [r, H−r]；孔间允许少量叠压，
 * 叠压比上限 [MAX_OVERLAP_RATIO]，超比例候选在重试窗内另选；重试耗尽保留最后候选，
 * 不在本层静默减孔——孔数不足由上层降 `holeCount`。
 */
object HoleField {
    /** 孔心距小于两半径和的 (1 − 本比例) 即判叠压超限；0.25 即最多叠压四分之一。 */
    const val MAX_OVERLAP_RATIO: Double = 0.25

    /** 单孔选址重试窗：窗内找不到合规位即接受最后候选，避免高密度页卡死。 */
    private const val PLACE_ATTEMPTS: Int = 24

    /** 单孔半径抖动区间下限：虫蛀孔大小不一，半径在 [0.75, 1.0] × 规格半径内派生。 */
    private const val RADIUS_FLOOR: Double = 0.75

    /**
     * @param spec 磨损规格（孔数 / 半径取钳后值）。
     * @param pageW 页宽；≤0 / 非有限判 [HoleFieldResult.invalid]。
     * @param pageH 页高；≤0 / 非有限判 invalid。
     * @param seed 随机种子；同种子结果逐字段相等。
     */
    fun holes(spec: WearSpec, pageW: Double, pageH: Double, seed: Long): HoleFieldResult {
        val invalid = !pageW.isFinite() || !pageH.isFinite() || pageW <= 0.0 || pageH <= 0.0
        if (invalid) return HoleFieldResult(emptyList(), seed, invalid = true)

        // 口径替换：显式 seed 构造确定性 LCG，孔位同种子可复算，不引 kotlin.random.Random。
        val random = DeterministicRng(seed)
        val placed = mutableListOf<Hole>()
        repeat(spec.holeCount) {
            val factor = RADIUS_FLOOR + random.nextDouble() * (1.0 - RADIUS_FLOOR)
            val radius = spec.holeRadiusPx * factor
            placed.add(placeOne(random, radius, pageW, pageH, placed))
        }
        return HoleFieldResult(holes = placed, seed = seed, invalid = false)
    }

    private fun placeOne(
        random: DeterministicRng,
        radius: Double,
        pageW: Double,
        pageH: Double,
        placed: List<Hole>,
    ): Hole {
        if (radius <= 0.0) {
            // 零半径孔退化为点：圆心在页内即可，不参与叠压避让。
            return Hole(random.nextDouble(0.0, pageW), random.nextDouble(0.0, pageH), 0.0)
        }
        val rx = min(radius, pageW / 2.0)
        val ry = min(radius, pageH / 2.0)
        var fallback: Hole? = null
        repeat(PLACE_ATTEMPTS) {
            val cx = random.nextDouble(rx, pageW - rx)
            val cy = random.nextDouble(ry, pageH - ry)
            val candidate = Hole(cx, cy, radius)
            if (placed.none { overlapsTooMuch(it, candidate) }) return candidate
            if (fallback == null) fallback = candidate
        }
        return fallback ?: Hole(rx, ry, radius)
    }

    private fun overlapsTooMuch(a: Hole, b: Hole): Boolean {
        val minCenterDistance = (a.radiusPx + b.radiusPx) * (1.0 - MAX_OVERLAP_RATIO)
        return hypot(a.cx - b.cx, a.cy - b.cy) < minCenterDistance
    }
}
