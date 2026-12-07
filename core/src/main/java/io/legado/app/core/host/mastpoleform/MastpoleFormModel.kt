package io.legado.app.core.host.mastpoleform

/**
 * 桅帆注记模型：承载一次「桅高 / 帆面积 / 受风角」的原始输入与推算结果。
 * 适用条件：只做舟具静力学注记，不接入实时风场；所有派生量均为折算后的注记量，
 * 不替代造船计算。越界与非数值输入不抛异常，改写进 [errorCode] 由调用方判别。
 */
data class MastpoleFormModel(
    val mastHeight: Double,
    val sailArea: Double,
    val windAngleDeg: Double,
    val projectedArea: Double,
    val thrust: Double,
    val heelMoment: Double,
    val rightingMoment: Double,
    val stabilityMargin: Double,
    val efficiency: Double,
    val errorCode: Int,
    val errorMessage: String
) {
    /** 有效判别：错误码为 0 即注记成立；派生量在错误时保持 0，避免下游读到 NaN。 */
    val isValid: Boolean
        get() = errorCode == 0

    /** 稳度告急：余量低于警戒线即视为易倾侧，供展示层标红。 */
    val isMarginLow: Boolean
        get() = isValid && stabilityMargin < MARGIN_WARN

    companion object {
        // 错误码约定：0 有效；1 桅高越界或非数值；2 帆面积越界或非数值；3 受风角越界或非数值。
        const val CODE_OK = 0
        const val CODE_MAST_HEIGHT = 1
        const val CODE_SAIL_AREA = 2
        const val CODE_WIND_ANGLE = 3

        // 桅高上下限（米）：低于下限桅体不足以张帆，高于上限超出本注记表的折算经验范围。
        const val MAST_HEIGHT_MIN = 0.5
        const val MAST_HEIGHT_MAX = 60.0
        // 帆面积上下限（平方米）：0 为收帆态，仍属合法输入；超过上限视为巨型帆，本表不折算。
        const val SAIL_AREA_MIN = 0.0
        const val SAIL_AREA_MAX = 400.0
        // 受风角上下限（度）：0 与 180 为帆面顺风向（投影为零），负值表示舷侧吃风方向非法。
        const val ANGLE_MIN = 0.0
        const val ANGLE_MAX = 180.0

        // 稳度余量警戒线：低于此值说明倾覆力矩已逼近回正基线，注记上须提示收帆或减角。
        const val MARGIN_WARN = 0.15
        // 帆面效率上限参照：用于把推进力折算成 0..1 的相对效率，仅作横比。
        const val EFFICIENCY_REF_THRUST = 3000.0
    }
}
