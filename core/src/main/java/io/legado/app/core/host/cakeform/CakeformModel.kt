package io.legado.app.core.host.cakeform

import kotlin.math.PI

/**
 * 饼形注记模型：把一只圆饼的径、厚、模纹数折算成体积、受热面积与模具效率。
 *
 * 口径说明：
 * - 几何近似取正圆柱：饼在压模后视为上下平行的圆饼，边缘圆角与鼓肚忽略不计；
 *   适用条件是直径、厚度均为有限正数，一旦越界，派生量一律归零并由 code 标注原因。
 * - 面积单位与直径单位保持一致（内部按毫米口径），体积为立方口径；本类只做器物注记，
 *   不绑定任何烹饪流程。
 */
data class CakeformModel(
    val diameter: Double,
    val thickness: Double,
    val patternCount: Int,
    val radius: Double,
    val topArea: Double,
    val sideArea: Double,
    val heatedArea: Double,
    val volume: Double,
    val patternArea: Double,
    val efficiency: Double,
    val code: Int,
    val note: String
) {

    /** 派生量是否全部有效：code 为 0 才允许把本模型的几何值送入批次统计。 */
    val isValid: Boolean
        get() = code == CODE_OK

    companion object {
        // 错误码口径：0 为有效；非 0 按位段区分越界维度，便于上层分别归因而不抛异常。
        const val CODE_OK = 0
        const val CODE_DIAMETER = 1
        const val CODE_THICKNESS = 2
        const val CODE_PATTERN = 3

        // 直径上限（毫米）：超过即视为器物尺寸越界，不参与几何折算；
        // 为什么取 500：常规单饼直径远小于此，留足家用与商用餐器的余量。
        const val MAX_DIAMETER = 500.0

        // 厚度上限（毫米）：厚饼超过此值已不属于“饼”的扁平器物口径。
        const val MAX_THICKNESS = 100.0

        // 模纹数上限：纹数过密在压模工艺上无意义，封顶防止除权时被极值拉偏。
        const val MAX_PATTERN = 1000

        // 单纹平均压痕面积（平方毫米）：经验常数，用于把纹数折算成顶面覆盖比例；
        // 适用条件是纹型为常规点状/短线状压纹，特殊深雕纹需另行标定。
        const val PATTERN_AREA = 4.0

        // 有效下限：小于该值视为退化零尺寸，避免除零与亚毫米噪声进入面积比。
        const val EPS = 1e-9

        /** 全零兜底模型：任何非法入口都先落到这里，再由 Host 填具体错误码。 */
        fun fallback(code: Int, note: String): CakeformModel = CakeformModel(
            diameter = 0.0,
            thickness = 0.0,
            patternCount = 0,
            radius = 0.0,
            topArea = 0.0,
            sideArea = 0.0,
            heatedArea = 0.0,
            volume = 0.0,
            patternArea = 0.0,
            efficiency = 0.0,
            code = code,
            note = note
        )

        /** 几何常数导出：顶面面积按 πr²，单独暴露便于 Stats 做占比分解。 */
        fun topAreaOf(radius: Double): Double = PI * radius * radius
    }
}
