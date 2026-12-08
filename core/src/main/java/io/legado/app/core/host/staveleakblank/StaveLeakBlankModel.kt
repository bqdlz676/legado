package io.legado.app.core.host.staveleakblank

/**
 * 六种兜底形态。
 * 为什么枚举带码值与文案：兜底链路要逐条记录“是哪一类坏输入被救回”，
 * 枚举可直接遍历统计，测试也能按种类逐条断言，避免码值与文案两处维护。
 */
enum class BlankKind(val code: Int, val label: String) {
    /** 输入正常，未触发兜底。 */
    NONE(0, "正常"),

    /** 空桶身：口径、底径、桶高全为零，等于没有桶身。 */
    EMPTY_BODY(1, "空桶身"),

    /** 零板厚：板厚为零，拼缝无实体可合。 */
    ZERO_THICKNESS(2, "零板厚"),

    /** 负桶高：高度为负，桶身方向倒挂。 */
    NEGATIVE_HEIGHT(3, "负桶高"),

    /** 参数全 NaN：四个数值全部不是实数。 */
    ALL_NAN(4, "参数全 NaN"),

    /** 极巨：任一有限值超出工艺上限。 */
    OVER_SIZE(5, "极巨超上限"),

    /** 极微：任一有限正值低于工艺下限。 */
    UNDER_SIZE(6, "极微低于下限"),
}

/** 兜底入参：口径/底径/桶高/板厚，板厚单位厘米；坏形态由 Host 识别并修复。 */
data class BlankInput(
    val topDiameter: Double,
    val bottomDiameter: Double,
    val height: Double,
    val staveThickness: Double,
)

/**
 * 兜底产出：命中的兜底种类、修复后的安全数值、是否救回与说明。
 * 铁律：任何坏输入都返回本确定对象，禁止 null、禁止抛异常。
 */
data class BlankResult(
    val kind: BlankKind,
    val recoveredTop: Double,
    val recoveredBottom: Double,
    val recoveredHeight: Double,
    val recoveredThickness: Double,
    val recovered: Boolean,
    val note: String,
)

/** 兜底修复所用的安全边界与默认值，集中登记便于调参。 */
object BlankLimits {
    /** 可接受的最大尺寸（厘米），超出按极巨兜底。 */
    const val MAX_SIZE = 300.0

    /** 可接受的最小尺寸（厘米），低于此正值按极微兜底。 */
    const val MIN_SIZE = 1.0

    /** 可接受的最小板厚（厘米）。 */
    const val MIN_THICKNESS = 0.5

    /** 正常参数缺失时回退的默认口径（厘米）。 */
    const val DEFAULT_DIAMETER = 30.0

    /** 正常参数缺失时回退的默认桶高（厘米）。 */
    const val DEFAULT_HEIGHT = 30.0

    /** 正常参数缺失时回退的默认板厚（厘米）。 */
    const val DEFAULT_THICKNESS = 2.0
}
