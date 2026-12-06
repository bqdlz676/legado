package io.legado.app.core.map3d.camera

/**
 * 缓动曲线档位（纯 JVM 枚举）。
 * - [LINEAR]：匀速插值，进度 k = t。
 * - [SMOOTHSTEP]：三次平滑阶跃 k = t²(3-2t)，起步 / 收尾柔和，中段提速。
 */
enum class EaseCurve { LINEAR, SMOOTHSTEP }

/**
 * 相机位姿缓动内核（纯函数，无状态）。
 *
 * 口径：
 *  - 进度 t 钳到 [0,1]；非有限输入按 0 处理（停在起点，不把 NaN 带进位姿）；
 *  - 起止位姿按同一曲线对位置三分量与俯仰 / 朝向做线性内插；角度不做最短环绕，
 *    调用方需保证起止角差在同一连续区间内；
 *  - t=0 恒返起点、t=1 恒返终点，端点不被曲线改写。
 */
object CamEase {

    /** 起止位姿按进度 [t] 插值；[curve] 为缓动曲线档位。 */
    fun ease(start: CamPose, end: CamPose, t: Double, curve: EaseCurve = EaseCurve.LINEAR): CamPose {
        val ct = if (t.isFinite()) t.coerceIn(0.0, 1.0) else 0.0
        val k = when (curve) {
            EaseCurve.LINEAR -> ct
            EaseCurve.SMOOTHSTEP -> ct * ct * (3.0 - 2.0 * ct)
        }
        return CamPose(
            x = start.x + (end.x - start.x) * k,
            y = start.y + (end.y - start.y) * k,
            z = start.z + (end.z - start.z) * k,
            pitchDeg = start.pitchDeg + (end.pitchDeg - start.pitchDeg) * k,
            yawDeg = start.yawDeg + (end.yawDeg - start.yawDeg) * k,
        )
    }
}
