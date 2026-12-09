package io.legado.app.core.text.layout.seal

import io.legado.app.core.random.DeterministicRng

/** 磨损缺角方向；未磨损格为 [NONE]。 */
enum class WearCorner {
    NONE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
}

/**
 * 单格磨损占位：是否缺墨 / 缺角方向。本件只出磨损标记，不擦除像素、不绘缺口。
 *
 * @property slot 被标记的象限格。
 * @property missing 本格是否磨损缺墨。
 * @property corner 缺角方向；[missing] 为假时恒为 [WearCorner.NONE]。
 */
data class SealWear(
    val slot: SealSlot,
    val missing: Boolean,
    val corner: WearCorner,
)

/**
 * 磨损遮罩回执：四象限磨损标记 + 强度钳制留痕。
 *
 * @property entries 按象限固定次序排列，便于同种子逐字段对账。
 * @property clamped [wearStrength] 越出 [0,1] 被钳制时为真。
 */
data class SealMaskResult(
    val entries: List<SealWear>,
    val clamped: Boolean,
)

/**
 * 按种子确定性生成印面磨损遮罩占位。
 *
 * 〔确定性口径〕缺墨与否、缺角方向全部由显式 [DeterministicRng] 按固定次序派生；同一 seed 跑两遍，
 * 逐字段相等，供截图钉帧与回放对齐——磨损不能每次盖出来都不一样。
 * 〔强度口径〕[wearStrength] ∈ [0,1]：0 全新无磨损，1 磨损概率拉到上限；越界钳制并标
 * [SealMaskResult.clamped]。概率上限锁死在 [MAX_WEAR_PROBABILITY]，强度满格也不会把印文磨没。
 */
object SealMask {

    /** 单格磨损概率上限：强度满档时单格缺墨也不超过此值，保住印文可辨。 */
    private const val MAX_WEAR_PROBABILITY: Double = 0.4

    /**
     * 生成磨损遮罩。
     *
     * @param spec 印面规格（本层只读规格，磨损不随内空尺寸改概率）。
     * @param seed 随机种子；同种子结果逐字段相等。
     * @param wearStrength 磨损强度，越 [0,1] 钳制。
     */
    fun mask(spec: SealSpec, seed: Long, wearStrength: Double): SealMaskResult {
        val clamped = wearStrength < 0.0 || wearStrength > 1.0
        val strength = wearStrength.coerceIn(0.0, 1.0)
        // 口径替换：显式 seed 构造确定性 LCG，序列同种子可复算，不引 kotlin.random.Random。
        val random = DeterministicRng(seed)

        val slots = listOf(
            SealSlot.TOP_LEFT,
            SealSlot.TOP_RIGHT,
            SealSlot.BOTTOM_LEFT,
            SealSlot.BOTTOM_RIGHT,
        )
        val entries = slots.map { slot ->
            val missing = random.nextDouble() < strength * MAX_WEAR_PROBABILITY
            val corner = if (missing) cornerOf(random.nextInt(CORNER_COUNT)) else WearCorner.NONE
            SealWear(slot = slot, missing = missing, corner = corner)
        }
        return SealMaskResult(entries = entries, clamped = clamped)
    }

    private const val CORNER_COUNT: Int = 4

    private fun cornerOf(index: Int): WearCorner = when (index) {
        0 -> WearCorner.TOP_LEFT
        1 -> WearCorner.TOP_RIGHT
        2 -> WearCorner.BOTTOM_LEFT
        else -> WearCorner.BOTTOM_RIGHT
    }
}
