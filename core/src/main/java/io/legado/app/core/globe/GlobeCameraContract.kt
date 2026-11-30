package io.legado.app.core.globe

/**
 * 地球仪相机状态契约 + 纯函数迁移器（纯 JVM，零平台依赖）。
 *
 * 只收口可纯计算的相机状态：方位角 yaw、俯仰 pitch、距离比 distanceRatio（相机距离 / 球半径）。
 * 旋转夹取、缩放上下限、聚焦到某点全部是纯函数 reducer；弹簧积分、惯性衰减、帧时钟
 * 归输入层 / 场景层，不在本契约内（本单不抽手感状态机，避免把渲染侧节拍依赖带进 core）。
 *
 * 旧件锚点：
 *  - 俯仰限幅 85°：`app/src/main/java/io/legado/app/ui/map/globe/input/InertiaRotator.kt:42`（pitchLimit）、
 *    `:72`（拖动夹取）、`:115`（惯性夹取）、`:130`（setPose 夹取）
 *  - 缩放上下限 0.6R / 10R：`app/src/main/java/io/legado/app/ui/map/globe/scene/GlobeScene.kt:85-90`、
 *    `:98-102`；常量 `app/src/main/java/io/legado/app/ui/map/globe/GlobeConfig.kt:105`、`:112`
 *  - 双击聚焦姿态：`app/src/main/java/io/legado/app/ui/map/globe/scene/GlobeScene.kt:93-95`（setPose(-lng, lat)）
 */
data class GlobeCameraPose(
    /** 偏航角（度，绕 Y 轴）；连续累计，不回绕。 */
    val yawDeg: Double,
    /** 俯仰角（度，绕 X 轴）；钳在 [-PITCH_LIMIT_DEG, PITCH_LIMIT_DEG]。 */
    val pitchDeg: Double,
    /** 相机距离 / 球半径；钳在 [MIN_DISTANCE_RATIO, MAX_DISTANCE_RATIO]。 */
    val distanceRatio: Float,
) {
    companion object {
        /** 默认姿态：正对 0° 经线、赤道上方、3.2R（对齐 GlobeScene.initialDistance，旧件 GlobeScene.kt:24）。 */
        val DEFAULT: GlobeCameraPose = GlobeCameraPose(0.0, 0.0, 3.2f)
    }
}

object GlobeCameraContract {

    /** 俯仰角上下限（度）：避免翻到极点之外（对齐 InertiaRotator.pitchLimit=85.0）。 */
    const val PITCH_LIMIT_DEG: Double = 85.0

    /** 最近缩放比（球半径倍数，对齐 GlobeConfig.CAMERA_MIN_DISTANCE_RATIO）。 */
    const val MIN_DISTANCE_RATIO: Float = 0.6f

    /** 最远缩放比（球半径倍数，对齐 GlobeConfig.CAMERA_MAX_DISTANCE_RATIO）。 */
    const val MAX_DISTANCE_RATIO: Float = 10.0f

    /** 俯仰角夹取；NaN / 无穷回落到 0（不产出非法姿态）。 */
    fun clampPitch(pitchDeg: Double): Double =
        if (pitchDeg.isNaN() || pitchDeg.isInfinite()) 0.0
        else pitchDeg.coerceIn(-PITCH_LIMIT_DEG, PITCH_LIMIT_DEG)

    /** 距离比夹取；非有限值回落到默认 3.2R。 */
    fun clampDistance(ratio: Float): Float =
        if (ratio.isNaN() || ratio.isInfinite()) GlobeCameraPose.DEFAULT.distanceRatio
        else ratio.coerceIn(MIN_DISTANCE_RATIO, MAX_DISTANCE_RATIO)

    /** 姿态整体夹取（俯仰 + 距离；yaw 不回绕）。 */
    fun clamp(pose: GlobeCameraPose): GlobeCameraPose =
        pose.copy(
            pitchDeg = clampPitch(pose.pitchDeg),
            distanceRatio = clampDistance(pose.distanceRatio),
        )

    /**
     * 拖动旋转迁移：yaw 连续累加；pitch 累加后夹取到 ±85°。
     * @param dyawDeg 水平拖动折算的偏航增量（度，右为正）
     * @param dpitchDeg 垂直拖动折算的俯仰增量（度，下为正）
     */
    fun rotate(pose: GlobeCameraPose, dyawDeg: Double, dpitchDeg: Double): GlobeCameraPose {
        val dyaw = if (dyawDeg.isFinite()) dyawDeg else 0.0
        val dpitch = if (dpitchDeg.isFinite()) dpitchDeg else 0.0
        return clamp(pose.copy(yawDeg = pose.yawDeg + dyaw, pitchDeg = pose.pitchDeg + dpitch))
    }

    /**
     * 捏合缩放迁移：scaleFactor >1 拉近（距离比 ÷ factor），<1 推远；结果钳到 [0.6R, 10R]。
     * factor 非正 / 非有限时保持原距离（旧件 GlobeScene.zoom:86-89 口径，防除零）。
     */
    fun zoom(pose: GlobeCameraPose, scaleFactor: Float): GlobeCameraPose {
        if (!scaleFactor.isFinite() || scaleFactor <= 0f) return clamp(pose)
        val next = pose.distanceRatio / scaleFactor
        return clamp(pose.copy(distanceRatio = next))
    }

    /**
     * 聚焦到某经纬度：姿态 yaw = -lng、pitch = lat（对齐旧 flyTo → setPose(-lng, lat)），
     * 俯仰夹取；距离比保持当前值（飞行补间时长归渲染 / 输入层，本契约只给目标姿态）。
     */
    fun focusOn(pose: GlobeCameraPose, latDeg: Double, lngDeg: Double): GlobeCameraPose {
        val safeLng = if (lngDeg.isFinite()) lngDeg else 0.0
        return clamp(
            pose.copy(
                yawDeg = -safeLng,
                pitchDeg = GlobeProjection.clampLat(latDeg),
            ),
        )
    }
}
