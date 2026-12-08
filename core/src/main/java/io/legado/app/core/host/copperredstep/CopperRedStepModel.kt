package io.legado.app.core.host.copperredstep

// 还原分阶（step）：按氧分压把窑内气氛切成五阶——氧化、轻还原、中还原、重还原、强还原。
// 为什么用氧分压而不是一氧化碳浓度：氧分压是气氛强弱的直接度量，跨窑口可比；
// CO 浓度受燃料与风量影响，口径不统一。单位统一为 kPa。
// 适用条件：只做气氛落阶判定，不推算烧成温度；输入为单点氧分压读数。

/** 五阶气氛。顺序从高氧到低氧，索引越小越偏氧化，越大越偏还原，便于统计平均阶位。 */
enum class CopperRedStep(
    val label: String,
    val stageIndex: Int,
    val description: String,
    val firingNote: String
) {
    OXIDATION("氧化", 0, "氧气充足，铁呈黄褐、铜呈绿黑", "偏氧化烧，发色偏浅亮"),
    LIGHT_REDUCTION("轻还原", 1, "缺氧初期，铁开始转青灰", "控火宜缓，观察釉面光泽"),
    MEDIUM_REDUCTION("中还原", 2, "缺氧明显，铁转青、铜泛红", "主还原段，盯紧 CO 与烟色"),
    HEAVY_REDUCTION("重还原", 3, "深度缺氧，釉面易闷灰", "缩短重还原时长，防发闷"),
    STRONG_REDUCTION("强还原", 4, "极致缺氧，易出还原斑与黑烟", "仅特定釉色短时使用，防粘窑")
}

/** 分阶错误码：OK 为落阶成功；NAN 为非有限读数（NaN 或无穷大）；NEGATIVE 为有限负氧分压（物理上不可能）。 */
enum class CopperRedStepError {
    OK,
    PO2_NAN,
    PO2_NEGATIVE
}

/** 分阶输出：落阶结果、阶位索引、命中边界描述与错误码；非法输入带兜底阶位与错误码。 */
data class CopperRedStepOutput(
    val step: CopperRedStep,
    val stageIndex: Int,
    val boundaryNote: String,
    val errorCode: CopperRedStepError
)

/** 相邻两次读数的气氛走向：偏氧化、偏还原、持平、含非法读数。 */
enum class CopperRedTrend(val label: String) {
    OXIDIZING_DRIFT("偏氧化"),
    REDUCING_DRIFT("偏还原"),
    STEADY("持平"),
    INVALID("读数无效")
}

/** 两次落阶之间的转折记录：前后阶位、走向与阶位差，供烧成曲线复盘。 */
data class CopperRedTransition(
    val fromStep: CopperRedStep,
    val toStep: CopperRedStep,
    val trend: CopperRedTrend,
    val stageGap: Int
)

/**
 * 气氛物理量程：常压空气氧分压约 21 kPa，窑内不会出现百 kPa 以上读数；
 * 超量程读数单列提示，避免把传感器故障当成强氧化。
 */
object CopperRedStepPhysics {
    const val PO2_MIN_KPA = 0.0
    const val PO2_MAX_KPA = 100.0
}

/**
 * 四档氧分压边界（kPa）。
 * 五阶之间共四道界：b1 氧化/轻还原，b2 轻/中，b3 中/重，b4 重/强。
 * 边界归属写死：恰等于边界值归入高阶（更还原的一侧，索引更大的阶）。
 * 理由：窑工实操以“气氛达到临界即按更强一档记录”，临界样若两可归属，同批数据会出现
 * 两种落阶，复盘时无法对齐；归高阶与测温“到点即切换”的习惯一致，也偏安全（宁可按强还原盯火）。
 */
object CopperRedStepBoundaries {
    /** 氧化与轻还原分界：高于此值为氧化，等于及以下归轻还原。 */
    const val B1_KPA = 5.0
    /** 轻还原与中还原分界：等于及以下归中还原。 */
    const val B2_KPA = 1.0
    /** 中还原与重还原分界：等于及以下归重还原。 */
    const val B3_KPA = 0.1
    /** 重还原与强还原分界：等于及以下归强还原。 */
    const val B4_KPA = 0.01
}
