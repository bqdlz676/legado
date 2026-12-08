package io.legado.app.core.motiontiming.curve

/**
 * 预设缓动曲线：控制点数固化在枚举内，避免调用方手填失控。
 * 节奏对齐 Material 运动体系：标准 / 减速 / 加速 / 尖锐。
 */
enum class CurvePreset {
    /** 标准：先快后稳，通用入场与位移。 */
    STANDARD,

    /** 减速：快速起步后柔和收束，常用于退场落位。 */
    DECELERATE,

    /** 加速：缓起急收，常用于退场消失。 */
    ACCELERATE,

    /** 尖锐：起收都快，强调短距离切换。 */
    SHARP
}

/** 预设求值门面：把枚举映射到固化控制点，再交贝塞尔求解。 */
object CurvePresetResolver {

    /** 控制点四元组：x1,y1,x2,y2；x 分量保证 0f..1f 单调。 */
    private data class Control(val x1: Float, val y1: Float, val x2: Float, val y2: Float)

    private fun control(p: CurvePreset): Control = when (p) {
        CurvePreset.STANDARD -> Control(0.2f, 0f, 0f, 1f)
        CurvePreset.DECELERATE -> Control(0f, 0f, 0f, 1f)
        CurvePreset.ACCELERATE -> Control(0.3f, 0f, 1f, 1f)
        CurvePreset.SHARP -> Control(0.4f, 0f, 0.6f, 1f)
    }

    /** 求预设曲线在进度 t 处的值，t 越界由 CubicBezier 夹紧。 */
    fun eval(p: CurvePreset, t: Float): Float {
        val c = control(p)
        return CubicBezier.eval(t, c.x1, c.y1, c.x2, c.y2)
    }
}
