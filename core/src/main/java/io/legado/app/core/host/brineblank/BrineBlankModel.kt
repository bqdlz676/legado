package io.legado.app.core.host.brineblank

/**
 * 六种兜底模块的数据模型。
 * 为什么单独一层：形制/阶段/排序三层都假设入参可算，现实录入会有空池、零水深、
 * 负面积、全 NaN、极巨与极微六类脏数据；本层先把脏数据钳成确定安全值，再交上层。
 * 铁律：任何兜底分支都返回确定对象，禁止 null、禁止抛异常。
 */

// 安全默认值：空池与全 NaN 回退到一口常规小池口径，便于上层先跑通排产注记。
const val DEFAULT_AREA_M2 = 100.0
const val DEFAULT_DEPTH_M = 0.2
const val DEFAULT_EVAP_MM = 8.0

// 与形制模块同口径的上下限，本包内自带一份，避免跨包读模型；改口径时两边同步。
const val AREA_MIN_M2 = 0.01
const val AREA_MAX_M2 = 1_000_000.0
const val DEPTH_MAX_M = 2.0
const val EVAP_MAX_MM = 50.0

/** 六类兜底外加正常态；code 只做计数与注记，不做异常分支。 */
enum class BlankKind(val code: Int, val label: String, val fallbackNote: String) {
    EMPTY_FIELD(0, "空盐田", "无田块记录，补登记后重算"),
    ZERO_DEPTH(1, "零卤深", "水深为零，补卤后再入模"),
    NEG_AREA(2, "负面积", "面积为负，钳到面积下限"),
    ALL_NAN(3, "参数全 NaN", "三参全失，回退默认小池"),
    HUGE(4, "极巨超限", "超上限，钳到上限值"),
    TINY(5, "极微下限", "低于下限，钳到下限值"),
    VALID(6, "正常", "参数在合法口径内");

    /** 是否属于兜底分支：正常态不计入兜底回收率分子。 */
    fun isFallback(): Boolean = this != VALID
}

/** 兜底输入：recordId 可为空，空串与 null 都按无记录处理。 */
data class BlankInput(
    val area: Double,
    val depth: Double,
    val evapMmPerDay: Double,
    val recordId: String?
)

/**
 * 兜底结果：kind 标明落入哪一类，recovered 表示是否已钳成可计算安全值；
 * safe* 字段永远是有限确定值，normalizedId 永不返回 null。
 */
data class BlankResult(
    val kind: BlankKind,
    val recovered: Boolean,
    val safeArea: Double,
    val safeDepth: Double,
    val safeEvapMmPerDay: Double,
    val normalizedId: String,
    val message: String
)

/** 批次兜底统计：各桶计数、占比与回收率；空批次出零值对象。 */
data class BlankSummary(
    val total: Int,
    val fallbackCount: Int,
    val recoveredCount: Int,
    val recoveredRate: Double,
    val tally: Map<BlankKind, Int>
)

/** 批次录入健康度：健康为无兜底；已兜底为脏数据但已钳成可算；待补录指空记录类缺失。 */
enum class HealthLabel(val label: String) {
    HEALTHY("录入健康"),
    RECOVERED("已兜底修复"),
    NEEDS_ENTRY("待补登记")
}

/** 分桶计数行：类型、条数、占比（0–1），固定枚举顺序出表。 */
data class KindCountRow(
    val kind: BlankKind,
    val count: Int,
    val ratio: Double
)
