package io.legado.app.core.map3d.terrain

/**
 * 地形 LOD 档位（纯 JVM 枚举，不可变）。
 * - [NEAR] 近档：细分格最多，山脊细节完整。
 * - [MID] 中档：折中细分。
 * - [FAR] 远档：粗格，只保留大势隆起。
 */
enum class LodTier { NEAR, MID, FAR }

/**
 * 按镜头距离与屏幕高度选档（纯函数，无状态）。
 *
 * 档位口径（阈值含等号边界）：
 *  - 距离 ≤ [nearDistance]，或屏幕高度 ≥ [nearScreenPx] → [LodTier.NEAR]；
 *  - 距离 ≥ [farDistance]，或屏幕高度 ≤ [farScreenPx] → [LodTier.FAR]；
 *  - 其余落 [LodTier.MID]。
 *  - 非有限输入（NaN / 无穷）按最远保守档 [LodTier.FAR] 处理，不抛异常、不返 null。
 *
 * 距离与屏幕高度任一命中近 / 远条件即归档：近条件优先判定，避免近大物体被距离误判成远档。
 */
class TerrainLod(
    val nearDistance: Double,
    val farDistance: Double,
    val nearScreenPx: Double,
    val farScreenPx: Double,
) {

    fun pick(distance: Double, screenHeight: Double): LodTier {
        if (!distance.isFinite() || !screenHeight.isFinite()) return LodTier.FAR
        val d = distance.coerceAtLeast(0.0)
        val h = screenHeight.coerceAtLeast(0.0)

        if (d <= nearDistance || h >= nearScreenPx) return LodTier.NEAR
        if (d >= farDistance || h <= farScreenPx) return LodTier.FAR
        return LodTier.MID
    }

    companion object {

        /** 默认阈值：距离 300 内近档、1200 外远档；屏幕高 240px 以上近档、80px 以下远档。 */
        val DEFAULT: TerrainLod = TerrainLod(
            nearDistance = 300.0,
            farDistance = 1200.0,
            nearScreenPx = 240.0,
            farScreenPx = 80.0,
        )
    }
}
