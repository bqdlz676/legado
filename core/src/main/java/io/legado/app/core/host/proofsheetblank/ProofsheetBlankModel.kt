package io.legado.app.core.host.proofsheetblank

/**
 * 校样兜底（blank）数据模型。
 * 口径：六种病态输入各返回确定对象，安全值钳到有限口径；结果永不 null、永不抛异常。
 */

/** 兜底类别：正常之外六类，code 与台账留痕顺序一致。 */
enum class BlankKind(val code: Int, val label: String) {
    NORMAL(0, "正常"),
    EMPTY_FRAME(1, "空版框"),
    ZERO_ROWS(2, "零行数"),
    NEG_WIDTH(3, "负版宽"),
    ALL_NAN(4, "参数全NaN"),
    OVERSIZED(5, "极巨超限"),
    TINY(6, "极微下限")
}

/** 批量体检结论：计数与最严重类别，供上层判断整批版片的兜底压力。 */
data class BlankAudit(
    val total: Int,
    val normalCount: Int,
    val fallbackCount: Int,
    val restoredCount: Int,
    val clampCount: Int,
    val defaultCount: Int,
    val worstKind: String
)

/**
 * 兜底结果。几何量为纠正后的安全口径；restored 表示是否经过兜底修复，
 * message 说明命中的类别与处置方式，便于回执追溯。
 */
data class ProofsheetBlankResult(
    val kind: BlankKind,
    val frameHeight: Double,
    val frameWidth: Double,
    val rowCount: Int,
    val charsPerLine: Int,
    val restored: Boolean,
    val message: String
)
