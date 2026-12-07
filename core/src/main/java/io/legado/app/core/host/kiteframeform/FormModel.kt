package io.legado.app.core.host.kiteframeform

/**
 * 风筝扎制工艺注记——骨架形制（kiteframeform）。
 *
 * 口径：本包只做纸鸢扎制阶段的受风量工艺推算，不接界面、不存盘、不调平台 API。
 * 输入为翼展、骨数、迎风角；输出为受风面积、需纸面积、提线长度。
 * 所有越界情形一律返回带错误码的结果对象，不抛异常、不返回 null，除零处先拦截再算。
 */

/** 错误码：一切正常。 */
const val FORM_CODE_OK = 0

/** 错误码：翼展非正（含 0、负数），几何上构不成翼面。 */
const val FORM_CODE_WINGSPAN = 1

/** 错误码：骨数非正，无法在翼展上分摊弦长，必须先拦截以避免除零。 */
const val FORM_CODE_RIB = 2

/** 错误码：迎风角越界（合法区间为闭区间 0°–90°）。 */
const val FORM_CODE_ANGLE = 3

/** 错误码：入参含 NaN，NaN 参与乘法会污染全部下游结果，故单独成码。 */
const val FORM_CODE_NAN = 4

/** 翼展合法下限（米）：小于该值视为纸片，不按风筝形制推算。 */
const val FORM_WINGSPAN_MIN = 0.05

/** 翼展合法上限（米）：超过视为超尺度巨型风筝，本注记口径不承接。 */
const val FORM_WINGSPAN_MAX = 30.0

/** 迎风角合法下限（度）：0° 时翼面与风向平行，垂直受风分量为零。 */
const val FORM_ANGLE_MIN = 0.0

/** 迎风角合法上限（度）：90° 时翼面正对来风，垂直受风分量取满。 */
const val FORM_ANGLE_MAX = 90.0

/**
 * 形制入参。
 * @param wingspanM 翼展，单位米；左右翼尖之间的横向跨度。
 * @param ribCount 纵向骨架（竹骨）根数；骨数决定弦长在翼展方向上的分摊密度。
 * @param angleDeg 迎风角，单位度；翼面与水平来风方向的夹角。
 */
data class FormParams(
    val wingspanM: Double,
    val ribCount: Int,
    val angleDeg: Double
)

/**
 * 形制推算结果。
 * @param ok 是否通过全部校验；false 时下游三个面积/长度字段按 0 兜底。
 * @param code 错误码，取值见 FORM_CODE_* 常量；OK 时为 [FORM_CODE_OK]。
 * @param message 人读说明，中文，用于工艺注记留痕；不做国际化。
 * @param wingspanM 回显翼展，便于结果追溯到原始入参。
 * @param ribCount 回显骨数。
 * @param angleDeg 回显迎风角。
 * @param windArea 受风面积（平方米）：计入迎风角垂直分量后的实际受风投影。
 * @param paperArea 需纸面积（平方米）：糊面用纸量，含折边余量。
 * @param lineLengthM 提线长度（米）：上身提线（斗线）参考长度。
 */
data class FormResult(
    val ok: Boolean,
    val code: Int,
    val message: String,
    val wingspanM: Double,
    val ribCount: Int,
    val angleDeg: Double,
    val windArea: Double,
    val paperArea: Double,
    val lineLengthM: Double
) {
    companion object {
        /**
         * 构造一个失败兜底结果。
         * 为什么单独封一个工厂：非法入参的三个推算字段必须恒为 0，
         * 避免调用方顺手读到上一次计算留下的脏值；集中兜底保证口径一致。
         */
        fun fail(code: Int, message: String, params: FormParams): FormResult =
            FormResult(
                ok = false,
                code = code,
                message = message,
                wingspanM = params.wingspanM,
                ribCount = params.ribCount,
                angleDeg = params.angleDeg,
                windArea = 0.0,
                paperArea = 0.0,
                lineLengthM = 0.0
            )

        /** 构造一个成功结果；推算字段由 Host 层填齐。 */
        fun success(
            params: FormParams,
            windArea: Double,
            paperArea: Double,
            lineLengthM: Double
        ): FormResult =
            FormResult(
                ok = true,
                code = FORM_CODE_OK,
                message = "形制推算完成",
                wingspanM = params.wingspanM,
                ribCount = params.ribCount,
                angleDeg = params.angleDeg,
                windArea = windArea,
                paperArea = paperArea,
                lineLengthM = lineLengthM
            )
    }
}
