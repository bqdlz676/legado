// 文件：BookstackweightModel.kt
// 职责：书院排序条目模型、双权重方案口径常量；只承载原始席数与藏书，不做归一化与排序。
package io.legado.app.core.host.bookstackweight

/**
 * 待排序书院条目。
 * 为什么席数与藏书都用 Int：册数与席数为计数口径，不存在小数；
 * 适用条件：负值与零值在 Host 入口截为 0，模型本身不抛异常。
 */
data class BookstackweightEntry(
    val id: String,      // 书院标识：入库去重与结果回链用
    val name: String,    // 书院名：同分次序的末位排序键
    val seats: Int,      // 座席数：讲学规模的权重段
    val books: Int       // 藏书量：典籍积累的权重段
) {
    // 席数非负校验：负数属讹录，Host 截零而非报错打断整批
    val seatsNonNegative: Boolean get() = seats >= 0

    // 藏书非负校验：口径同席数
    val booksNonNegative: Boolean get() = books >= 0

    // 两项计数是否都落在录入口径内；为假时 Host 记 clamped 标记，保留条目位置
    fun countInRange(): Boolean =
        seats in 0..MAX_COUNT && books in 0..MAX_COUNT

    // 是否记有座席：零席条目在排序中座席段不占分量，注记层可据此区分空席书院
    fun hasSeats(): Boolean = seats > 0

    // 是否记有藏书：口径同座席，零藏条目藏书段不占分量
    fun hasBooks(): Boolean = books > 0

    // 两段皆空：席藏俱无的条目排序总分恒为零，注记层需单列待补录
    fun isEmptyEntry(): Boolean = !hasSeats() && !hasBooks()

    companion object {
        // 默认截取条数：调用方未给 TopK 时取前若干名，避免整批长名单全量回注
        const val DEFAULT_TOP_K = 10

        // TopK 下限：不允许截取负数条数
        const val MIN_TOP_K = 1

        // 席数与藏书的单项录入上限：超此值视为册席混填讹录，Host 截断到此值
        const val MAX_COUNT = 1_000_000

        // 高档总分阈值：加权总分达到此值列"优"，规模与典藏俱足
        const val GRADE_HIGH = 0.75

        // 中档总分阈值：达到此值列"中"，未达列"弱"，分量偏薄
        const val GRADE_MID = 0.40

        // 百分数满值：占比换算到 0 到 100 口径时乘此值
        const val PERCENT_FULL = 100.0
    }
}

/**
 * 双权重方案。
 * 为什么两套方案可切：均衡方案平席席与藏书，藏书优先方案抬高典籍积累的分量；
 * 适用条件：两套权重之和均为 1，保证总分落在 0 到 1 的可比区间。
 */
enum class BookstackweightScheme(
    val label: String,        // 方案名：结果注记与验收对照用
    val weightSeat: Double,   // 座席段权重
    val weightBook: Double,    // 藏书段权重
    val description: String    // 方案适用口径：供注记层说明排序倾向
) {
    // 均衡方案：席席与藏书各占一半，适合综合实力排序
    BALANCED("均衡", 0.5, 0.5, "席席与藏书并重，按综合实力排序"),

    // 藏书优先方案：座席占三成、藏书占七成，适合讲本本典藏传承的排序口径
    BOOK_FIRST("藏书优先", 0.3, 0.7, "抬高典籍积累分量，按典藏传承排序");

    // 权重之和：用于口径自检，两套方案都应为 1；新增方案时先核此值
    fun weightsSum(): Double = weightSeat + weightBook

    // 权重口径是否闭合：和为 1 才允许进入加权，否则段得分会被缩放失真
    fun weightsClosed(): Boolean = kotlin.math.abs(weightsSum() - 1.0) < 1e-9
}

/**
 * 排序层错误码。
 * 为什么仍设码位：列表级异常（如方案缺失）可回注记；条目级讹录走截零兜底，不回错误。
 */
object BookstackweightIssue {
    const val OK = 0               // 排序口径通过
    const val EMPTY_ENTRIES = 1    // 条目列表为空：回空结果对象，不算崩溃
    const val TOP_K_INVALID = 2    // TopK 条数非正：Host 回默认条数口径并注记
}
