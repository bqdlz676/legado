package io.legado.app.core.host.dyestep

/**
 * dyestep 包：把染色深度切成五阶——素 / 浅 / 中 / 深 / 浓。
 * 阶边界与等值归属在本包写死，渲染层只取阶名，不自行插值判定。
 */

/** 五阶枚举；index 与落阶序号一致，便于统计分布。 */
enum class DyeStepLevel(val label: String) {
    PLAIN("素"),
    LIGHT("浅"),
    MIDDLE("中"),
    DEEP("深"),
    RICH("浓");
}

/** 单条判定输入：depth 为 0..1 的染色深度，越界由 Host 给错误码，不抛异常。 */
data class DyeStepInput(val depth: Double)

/**
 * 判定结果：level 为落阶；lower/upper 为该阶的闭开区间边界；errorCode 非 0 时 level 给 PLAIN 占位。
 * 记录边界是为了让调试与测试能核对“等值归高阶”这一口径。
 */
data class DyeStepOutcome(
    val depth: Double,
    val level: DyeStepLevel,
    val lower: Double,
    val upper: Double,
    val errorCode: Int
)

/** 批量分布：五阶计数与占比，供底纹按阶调配色浓度。 */
data class DyeStepDistribution(
    val total: Int,
    val counts: Map<DyeStepLevel, Int>,
    val ratios: Map<DyeStepLevel, Double>
)

/** 错误码：与 Host 同源，测试按码断言，不依赖文案。 */
object DyeStepCode {
    const val OK = 0
    const val ERR_NAN = 1
    const val ERR_NEGATIVE = 2
    const val ERR_TOO_DEEP = 3
}

/** 批次画像：一批落阶结果的整体深浅倾向与阶位跨度，供底纹配色批量取用。 */
data class DyeBatchProfile(
    val total: Int,
    val dominant: DyeStepLevel?,
    val averageOrdinal: Double,
    val ordinalSpread: Int,
    val heavy: Boolean
)

/** 阶间关系表：记录相邻阶的序号差，翻阶动画按此表取档位，不在算法里硬凑方向。 */
object DyeStepRule {
    /** 阶宽：五阶等宽，每阶占 0.2；边界值归高阶的口径在 Host 的 place 方法写死。 */
    const val LEVEL_SPAN = 0.2
    const val MIN_DEPTH = 0.0
    const val MAX_DEPTH = 1.0
}

/** 色带描述：某一阶的名称、区间与宽度，供图例与阶内取色一次性读出。 */
data class DyeStepBand(
    val level: DyeStepLevel,
    val lower: Double,
    val upper: Double,
    val width: Double
)

/** 阶类归并：轻阶（素、浅）、中阶、重阶（深、浓）三族，批量配色时按族取相近色。 */
enum class DyeToneFamily(val label: String) {
    LIGHT("浅族"),
    MIDDLE("中族"),
    HEAVY("重族")
}
