package io.legado.app.core.host.framebreakblank

/**
 * 六种兜底注记（framebreakblank）：形制输入出现异常时，
 * 一律返回确定的回落对象，禁止 null、禁止抛异常。
 * 兜底口径只服务灯筐形制，不串相邻工艺包的缺省值。
 */

/** 兜底缺省骨架径（cm）：取常规小灯筐量级，保证后续几何推算可跑。 */
const val BLANK_DEFAULT_DIAMETER = 12.0

/** 兜底缺省灯高（cm）：与缺省径配比约 2:1，成筐比例匀称。 */
const val BLANK_DEFAULT_HEIGHT = 24.0

/** 兜底缺省灯面数：六面是常见宫灯形制，结构稳定。 */
const val BLANK_DEFAULT_FACES = 6

/** 骨架径/灯高上限，与形制包标定口径一致，超此为极巨。 */
const val BLANK_MAX_VALUE = 300.0

/** 骨架径/灯高下限，低于此为极微。 */
const val BLANK_MIN_VALUE = 1.0

/**
 * 六种异常入参类别，外加正常态。
 * code 对外稳定，便于验收逐条对照。
 */
enum class BlankKind(val code: Int, val label: String) {
    NORMAL(0, "正常"),
    EMPTY_BASKET(1, "空灯筐"),
    ZERO_DIAMETER(2, "零骨架径"),
    NEGATIVE_HEIGHT(3, "负灯高"),
    ALL_NAN(4, "参数全 NaN"),
    OVERSIZE(5, "极巨"),
    UNDERSIZE(6, "极微");

    companion object {
        /** 按编号反查，未知编号回落 NORMAL，不抛异常。 */
        fun byCode(code: Int): BlankKind = entries.firstOrNull { it.code == code } ?: NORMAL
    }
}

/**
 * 兜底结果。
 *
 * @param kind 异常类别。
 * @param recoveredDiameter 回落或归一后的骨架径；正常时回带原值。
 * @param recoveredHeight 回落或归一后的灯高。
 * @param recoveredFaces 回落或归一后的灯面数。
 * @param fallback 是否经过缺省值兜底；正常态为 false。
 * @param note 处置说明，写明触发原因与回落口径。
 */
data class BlankResult(
    val kind: BlankKind,
    val recoveredDiameter: Double,
    val recoveredHeight: Double,
    val recoveredFaces: Int,
    val fallback: Boolean,
    val note: String
) {
    companion object {
        /** 缺省回落对象工厂：所有异常类别共用同一组缺省值，保证口径一致。 */
        fun fallback(kind: BlankKind, note: String): BlankResult {
            return BlankResult(
                kind = kind,
                recoveredDiameter = BLANK_DEFAULT_DIAMETER,
                recoveredHeight = BLANK_DEFAULT_HEIGHT,
                recoveredFaces = BLANK_DEFAULT_FACES,
                fallback = true,
                note = note
            )
        }
    }
}

/**
 * 异常严重度：正常 / 可恢复 / 严重异常。
 * 可恢复指尺寸类偏差，夹紧或取缺省即可继续；严重指数值本身不可用（NaN、空筐）。
 */
enum class BlankSeverity(val label: String) {
    OK("正常"),
    RECOVERABLE("可恢复"),
    SEVERE("严重异常")
}

/**
 * 审计条目：把兜底结果与严重度、区间复核结论并列，便于批量出审计表。
 */
data class AuditEntry(
    val kind: BlankKind,
    val severity: BlankSeverity,
    val inRange: Boolean,
    val note: String
)

/** 面数标定区间下限，与形制包口径一致。 */
const val BLANK_FACES_MIN = 3

/** 面数标定区间上限。 */
const val BLANK_FACES_MAX = 24

/**
 * 兜底策略：缺省回落取常规六面小灯筐；夹紧回落压到最近边界。
 * 两种策略只改取值，不改异常类别归属。
 */
enum class BlankStrategy(val label: String) {
    DEFAULTS("缺省回落"),
    CLAMP("夹紧边界")
}

/** 各类别是否可夹紧恢复：NaN、空筐无尺寸倾向，只能取缺省。 */
val CLAMPABLE_KINDS: Set<BlankKind> = setOf(
    BlankKind.ZERO_DIAMETER,
    BlankKind.NEGATIVE_HEIGHT,
    BlankKind.OVERSIZE,
    BlankKind.UNDERSIZE
)
