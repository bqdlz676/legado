package io.legado.app.core.motiontiming.curve

/**
 * 控制点兜底规整：x 分量必须夹到 0f..1f 保证参数单调，
 * y 分量允许越界——越界 y 正是回弹/拉伸观感的来源。
 */
object CurveGuard {

    /**
     * 规整控制点并返回四元数组 [x1, y1, x2, y2]。
     * @return 下标 0/2 为夹过的 x，下标 1/3 为原样 y
     */
    fun clampControl(x1: Float, y1: Float, x2: Float, y2: Float): FloatArray {
        // x1/x2 夹 0f..1f：x 非单调时牛顿迭代不收敛，必须先规整
        val cx1 = x1.coerceIn(0f, 1f)
        val cx2 = x2.coerceIn(0f, 1f)
        // y 不夹：夹紧会抹掉弹性越界，保留原样交给曲线
        return floatArrayOf(cx1, y1, cx2, y2)
    }
}
