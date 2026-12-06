package io.legado.app.core.map3d.camera

/**
 * 相机位姿（不可变快照，纯 JVM 值对象）。
 *
 * 口径：
 *  - 位置 (x, y, z) 为世界坐标，单位与地图局部平面一致；
 *  - [pitchDeg] 俯仰角（度）：正为抬头仰视，负为低头俯视；
 *  - [yawDeg] 朝向角（度）：绕竖直轴的方位角，0 指向 +Z，东经向 +X 右手系；
 *  - 全部字段只读，缓动 / 夹取产出新实例，不就地改位姿。
 */
data class CamPose(
    val x: Double,
    val y: Double,
    val z: Double,
    val pitchDeg: Double,
    val yawDeg: Double,
) {

    companion object {

        /** 原点位姿：位置归零、俯仰朝向归零。 */
        val ORIGIN: CamPose = CamPose(0.0, 0.0, 0.0, 0.0, 0.0)
    }
}
