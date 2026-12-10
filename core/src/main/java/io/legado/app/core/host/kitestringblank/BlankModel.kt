package io.legado.app.core.host.kitestringblank

/**
 * 风筝扎制工艺注记——六种兜底（kitestringblank）。
 *
 * 口径：空骨架、零翼展、负迎风角、参数全 NaN、极巨（超上限）、极微（低于下限）
 * 六种异常入参各返回一个确定对象：不返回 null、不抛异常、字段全部有兜底值。
 * 本包只做兜底分流，不做形制推算；推算口径归 kiteframeform。
 */

/** 错误码：入参正常，走常规路径。 */
const val BLANK_CODE_OK = 0

/** 错误码：空骨架（没有任何构件参数）。 */
const val BLANK_CODE_EMPTY = 10

/** 错误码：翼展为零。 */
const val BLANK_CODE_ZERO_WING = 11

/** 错误码：迎风角为负。 */
const val BLANK_CODE_NEG_ANGLE = 12

/** 错误码：参数全 NaN。 */
const val BLANK_CODE_ALL_NAN = 13

/** 错误码：极巨，翼展超过上限。 */
const val BLANK_CODE_OVERSIZE = 14

/** 错误码：极微，翼展低于下限。 */
const val BLANK_CODE_UNDERSIZE = 15

/** 翼展兜底上限（米）：与形制包口径一致，超出按极巨处理。 */
const val BLANK_WINGSPAN_MAX = 30.0

/** 翼展兜底下限（米）：低于此值按极微处理。 */
const val BLANK_WINGSPAN_MIN = 0.05

/**
 * 兜底入参。
 * @param wingspanM 翼展，单位米。
 * @param ribCount 骨数；Int 不可为 NaN，只做正否校验。
 * @param angleDeg 迎风角，单位度。
 * @param present 是否有骨架构件；false 直接判空骨架。
 */
data class BlankParams(
    val wingspanM: Double,
    val ribCount: Int,
    val angleDeg: Double,
    val present: Boolean
)

/**
 * 兜底类别。
 */
enum class BlankKind(val label: String) {
    /** 空骨架：无构件。 */
    EMPTY_SKELETON("空骨架"),

    /** 零翼展。 */
    ZERO_WINGSPAN("零翼展"),

    /** 负迎风角。 */
    NEG_ANGLE("负迎风角"),

    /** 参数全 NaN。 */
    ALL_NAN("参数全NaN"),

    /** 极巨：超上限。 */
    OVERSIZE("极巨"),

    /** 极微：低于下限。 */
    UNDERSIZE("极微"),

    /** 正常路径，非兜底类别。 */
    NONE("正常")
}

/**
 * 兜底结果。
 * @param handled 是否被兜底链路接住；六种异常恒为 true，正常路径也为 true。
 * @param kind 命中的兜底类别；正常路径为 [BlankKind.NONE]。
 * @param code 错误码，取值见 BLANK_CODE_* 常量。
 * @param message 人读说明，中文留痕。
 * @param fallbackArea 兜底受风面积（平方米）；不可信口径下恒为确定值，不保留脏值。
 * @param fallbackLineM 兜底提线长度（米）。
 */
data class BlankResult(
    val handled: Boolean,
    val kind: BlankKind,
    val code: Int,
    val message: String,
    val fallbackArea: Double,
    val fallbackLineM: Double
) {
    companion object {
        /** 统一兜底工厂：所有字段显式给出，杜绝 null 与默认脏值。 */
        fun of(kind: BlankKind, code: Int, message: String, area: Double, lineM: Double): BlankResult =
            BlankResult(
                handled = true,
                kind = kind,
                code = code,
                message = message,
                fallbackArea = area,
                fallbackLineM = lineM
            )

        /** 正常路径结果。 */
        fun normal(area: Double, lineM: Double): BlankResult =
            BlankResult(
                handled = true,
                kind = BlankKind.NONE,
                code = BLANK_CODE_OK,
                message = "参数正常",
                fallbackArea = area,
                fallbackLineM = lineM
            )
    }
}
