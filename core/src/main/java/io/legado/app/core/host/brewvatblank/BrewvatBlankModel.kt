package io.legado.app.core.host.brewvatblank

/**
 * brewvatblank 包：六种残缺 / 越界输入的兜底修复注记。
 * 空酒器、零口径、负腹径、全 NaN、极巨、极微各返回确定兜底对象，
 * 禁止 null、禁止抛异常；修复后的量纲仍落在器物合理区间内。
 */

/** 输入来源归类：标明兜底对象由哪一类残缺输入修复而来，便于事后回源。 */
enum class BrewvatBlankSource(val label: String) {
    /** 正常输入，未触发兜底。 */
    NORMAL("正常"),

    /** 空酒器：三件径高量全为零。 */
    EMPTY("空酒器"),

    /** 零口径：口径为零，其余有限。 */
    ZERO_MOUTH("零口径"),

    /** 负腹径：腹径为负。 */
    NEG_BELLY("负腹径"),

    /** 参数全 NaN：三件径高量均非有限。 */
    ALL_NAN("全NaN"),

    /** 极巨：任一量超过上限。 */
    EXTREME_HIGH("极巨"),

    /** 极微：任一量低于下限或含局部非有限数，按下限修复。 */
    EXTREME_LOW("极微")
}

/** 兜底错误码：与来源一一对应，正常时为 OK。 */
enum class BrewvatBlankErrorCode {
    OK,
    EMPTY_INPUT,
    ZERO_MOUTH,
    NEGATIVE_BELLY,
    ALL_NAN,
    OVER_LIMIT,
    UNDER_LIMIT
}

/** 兜底标本：保留原始量不可得时以修复值承载，附来源、是否修复与注记。 */
data class BrewvatBlankFallback(
    val heightCm: Double,
    val mouthDiameterCm: Double,
    val bellyDiameterCm: Double,
    val source: BrewvatBlankSource,
    /** true 表示至少有一项入参被修复到默认值或边界值。 */
    val repaired: Boolean,
    val errorCode: BrewvatBlankErrorCode,
    val note: String
) {
    companion object {
        // 有效区间与 form 包一致：器高 (0,100]、口径 (0,50]、腹径 (0,100]，单位厘米。
        const val HEIGHT_MAX: Double = 100.0
        const val MOUTH_MAX: Double = 50.0
        const val BELLY_MAX: Double = 100.0

        // 修复默认值：取日常酒盏量级，保证兜底对象本身就是一件可注记的器物。
        const val DEFAULT_HEIGHT: Double = 12.0
        const val DEFAULT_MOUTH: Double = 6.0
        const val DEFAULT_BELLY: Double = 9.0
    }
}

/** 单字段修复记录：保留原值、修复值与是否改动，便于审计每一项被谁拉回区间。 */
data class BrewvatRepairField(
    val label: String,
    val original: Double,
    val repaired: Double,
    val changed: Boolean
)

/** 修复报告：兜底标本 + 三件径高量逐项修复记录，Stats 据此出审计表。 */
data class BrewvatBlankReport(
    val fallback: BrewvatBlankFallback,
    val heightField: BrewvatRepairField,
    val mouthField: BrewvatRepairField,
    val bellyField: BrewvatRepairField
)

/** 修复去向：标明字段是回落默认值、压回上限，还是原样保留。 */
enum class BrewvatRepairDest(val label: String) {
    /** 非有限或非正，回落默认盏型值。 */
    DEFAULT("回落默认值"),

    /** 超上限，压回上限。 */
    CLAMP_MAX("压回上限"),

    /** 原值有效，未改动。 */
    KEPT("原样保留")
}
