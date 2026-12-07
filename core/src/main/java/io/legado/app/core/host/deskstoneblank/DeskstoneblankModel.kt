// 文件：DeskstoneblankModel.kt
// 职责：兜底场景输入模型、六种场景口径与安全限值；只承载原始值与场景判定依据，不做归一化。
package io.legado.app.core.host.deskstoneblank

/**
 * 兜底场景原始输入。
 * 为什么四组口径同放一个模型：六种异常场景都由尺寸、席数、藏书三类值触发，
 * 合并载体便于 Host 统一巡检；适用条件：字段可能为 NaN、负数、极巨或极微，Host 全部兜住。
 */
data class DeskstoneblankModel(
    val width: Double,    // 面阔，单位米
    val depth: Double,     // 进深，单位米
    val seats: Int,       // 座席数
    val books: Int        // 藏书量
) {
    // 是否全零：空讲堂口径，无任何有效尺寸与席藏记录
    val allZero: Boolean
        get() = width == 0.0 && depth == 0.0 && seats == 0 && books == 0

    // 是否含负值：负面场景口径，席藏尺寸任一为负即属讹录
    val hasNegative: Boolean
        get() = width < 0.0 || depth < 0.0 || seats < 0 || books < 0

    // 是否含超上限值：极巨场景口径，任一计数或尺寸越过录入口径上限
    val hasOverflow: Boolean
        get() = width > MAX_DIMENSION || depth > MAX_DIMENSION ||
            seats > MAX_SEATS || books > MAX_BOOKS

    // 是否含低于下限的尺寸：极微场景口径，尺寸不足可成屋下限
    val hasUnderflow: Boolean
        get() = width < MIN_DIMENSION || depth < MIN_DIMENSION

    // 是否含非有限数：NaN 与 ±Infinity 都属无法参与运算的无效量
    val hasNaN: Boolean
        get() = !width.isFinite() || !depth.isFinite()

    // 尺寸与计数是否都落在常制区间内：NORMAL 场景的前提，任一越界即走对应兜底
    fun shapeInRange(): Boolean =
        width in MIN_DIMENSION..MAX_DIMENSION &&
            depth in MIN_DIMENSION..MAX_DIMENSION &&
            seats in MIN_SEATS..MAX_SEATS &&
            books in MIN_BOOKS..MAX_BOOKS

    // 是否零席：席数为零且藏书非负，归零座席场景，不按负面讹录处理
    val isZeroSeat: Boolean get() = seats == 0 && books >= 0

    // 是否零藏：藏书为零，注记层据此区分有藏书院与无藏空录
    val isZeroBook: Boolean get() = books == 0

    companion object {
        // 兜底默认面阔：无尺寸线索时取小讲堂常制，单位米
        const val DEFAULT_DIMENSION = 6.0

        // 尺寸下限：低于此值视为残址，极微场景按此下限兜底
        const val MIN_DIMENSION = 0.5

        // 尺寸上限：高于此值视为讹录，极巨场景按此上限截断
        const val MAX_DIMENSION = 500.0

        // 席数下限：席数不为负，负面场景截到此值
        const val MIN_SEATS = 0

        // 席数上限：单体讲堂席数上限，极巨场景截断到此值
        const val MAX_SEATS = 5000

        // 藏书下限：册数不为负
        const val MIN_BOOKS = 0

        // 藏书上限：录入口径上限，防止册席混填
        const val MAX_BOOKS = 1_000_000

        // 空讲堂兜底席数与藏书：未记规模时记零，不臆造
        const val DEFAULT_SEATS = 0
        const val DEFAULT_BOOKS = 0
    }
}

/**
 * 六种兜底场景。
 * 为什么场景单列枚举：注记层需按场景给出不同空态文案；码位稳定后便于测试逐条对照。
 */
enum class DeskstoneblankScenario(
    val code: Int,      // 场景码位：0 为正常，1 至 6 对应六种兜底
    val label: String   // 场景名：结果注记与验收对照用
) {
    NORMAL(0, "口径正常"),
    EMPTY_HALL(1, "空讲堂"),
    ZERO_SEATS(2, "零座席"),
    NEGATIVE(3, "负面影响"),
    ALL_NAN(4, "参数全NaN"),
    HUGE(5, "极巨超限"),
    TINY(6, "极微不足")
}
