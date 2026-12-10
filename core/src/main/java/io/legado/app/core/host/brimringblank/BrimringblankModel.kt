package io.legado.app.core.host.brimringblank

/**
 * 六种兜底场景（brimringblank）数据模型。
 * 本模块只做"坏输入也必须落出确定对象"的兜底注记：
 * 空笠面、零笠径、负竹骨数、全 NaN、极巨、极微六类，
 * 每类都返回带安全默认值的 [BlankOutcome]，禁止 null、禁止抛异常。
 */

/** 六类兜底场景：code 与产物里的 fallbackCode 对应，label 供日志与卡片展示。 */
enum class BlankKind(val code: String, val label: String) {
    EMPTY_SURFACE("empty_surface", "空笠面"),
    ZERO_DIAMETER("zero_diameter", "零笠径"),
    NEGATIVE_RIBS("negative_ribs", "负竹骨数"),
    ALL_NAN("all_nan", "参数全NaN"),
    OVERSIZED("oversized", "极巨超上限"),
    UNDERSIZED("undersized", "极微低于下限");

    companion object {
        /** 按名取场景；未知名按空笠面兜底，保证枚举解析不抛异常。 */
        fun byName(name: String?): BlankKind {
            return values().firstOrNull { it.code == name } ?: EMPTY_SURFACE
        }
    }
}

/** 兜底请求：kind 标明场景，原值随请求带入，便于产物里对照原值与安全值。 */
data class BlankRequest(
    val kind: BlankKind,
    val diameter: Double,
    val height: Double,
    val ribs: Int
)

/** 兜底产物：handled 恒为 true，安全值落字段，note 写明兜底理由；无任何可空字段。 */
data class BlankOutcome(
    val handled: Boolean,
    val fallbackCode: Int,
    val kindLabel: String,
    val note: String,
    val safeDiameter: Double,
    val safeHeight: Double,
    val safeRibs: Int
)

/** 单类兜底的安全注记：场景名、兜底码与折算口径，供验收清单逐项核对。 */
data class BlankSafetyCard(
    val kindCode: String,
    val label: String,
    val fallbackCode: Int,
    val policy: String
)

/** 六类兜底口径查表：与 Host 的分派分支一一对应，改口径时两处同改。 */
object BlankSafetyTable {

    /** 逐类列出折算策略，policy 写明是回默认还是压边界。 */
    fun cards(): List<BlankSafetyCard> {
        return listOf(
            BlankSafetyCard(BlankKind.EMPTY_SURFACE.code, BlankKind.EMPTY_SURFACE.label, BlankLimits.CODE_EMPTY, "整体回中性默认"),
            BlankSafetyCard(BlankKind.ZERO_DIAMETER.code, BlankKind.ZERO_DIAMETER.label, BlankLimits.CODE_ZERO_DIAMETER, "笠径压下限，其余沿用钳制"),
            BlankSafetyCard(BlankKind.NEGATIVE_RIBS.code, BlankKind.NEGATIVE_RIBS.label, BlankLimits.CODE_NEGATIVE_RIBS, "骨数压下限，径高沿用钳制"),
            BlankSafetyCard(BlankKind.ALL_NAN.code, BlankKind.ALL_NAN.label, BlankLimits.CODE_ALL_NAN, "整体回中性默认"),
            BlankSafetyCard(BlankKind.OVERSIZED.code, BlankKind.OVERSIZED.label, BlankLimits.CODE_OVERSIZED, "三项分别压上限"),
            BlankSafetyCard(BlankKind.UNDERSIZED.code, BlankKind.UNDERSIZED.label, BlankLimits.CODE_UNDERSIZED, "三项分别压下限")
        )
    }

    /** 场景总数：恒为六，供测试核对兜底没有漏类。 */
    fun kindCount(): Int = 6
}

/** 兜底所用的中性默认值与区间限值，集中一处，Host/Stats 共用。 */
object BlankLimits {
    // 中性笠面默认值：常规头戴斗笠的居中尺寸，兜底展示用。
    const val DEFAULT_DIAMETER: Double = 42.0
    const val DEFAULT_HEIGHT: Double = 18.0
    const val DEFAULT_RIBS: Int = 16

    // 与形制模块同口径的区间限值；越界样本向最近边界钳制。
    const val DIAMETER_MIN: Double = 10.0
    const val DIAMETER_MAX: Double = 200.0
    const val HEIGHT_MIN: Double = 2.0
    const val HEIGHT_MAX: Double = 60.0
    const val RIBS_MIN: Int = 4
    const val RIBS_MAX: Int = 64

    // 六类兜底码：1 空笠面；2 零笠径；3 负竹骨；4 全 NaN；5 极巨；6 极微。
    const val CODE_EMPTY: Int = 1
    const val CODE_ZERO_DIAMETER: Int = 2
    const val CODE_NEGATIVE_RIBS: Int = 3
    const val CODE_ALL_NAN: Int = 4
    const val CODE_OVERSIZED: Int = 5
    const val CODE_UNDERSIZED: Int = 6
}
