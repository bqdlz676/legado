package io.legado.app.core.a2.timelabel2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 正常格式化，无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：缺侧区间按开口展示，或超大纪年回落阿拉伯数字。
 * - [CLAMPED] 越界钳制态：时 / 分 / 干支下标越界被夹回合法档。
 * - [INVALID] 非法输入态：空名、纪年非正、区间两端颠倒；非法结果不进正式标签。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 十二时辰落桶结果的只读快照。
 *
 * @param index 时辰下标 0..11，子为 0，丑为 1 …… 亥为 11
 * @param branch 地支单字
 * @param label 时辰名（如「子时」）
 * @param rangeText 对应钟点区间文案（如「23:00–01:00」）
 * @param mark 三态标记
 */
data class ShichenSlot(
    val index: Int,
    val branch: String,
    val label: String,
    val rangeText: String,
    val mark: Mark2,
)

/**
 * 干支纪年标签的只读快照。
 *
 * @param stem 天干单字
 * @param branch 地支单字
 * @param label 合写标签（如「甲子年」）
 * @param mark 三态标记
 */
data class GanZhiLabel2(
    val stem: String,
    val branch: String,
    val label: String,
    val mark: Mark2,
)

/**
 * 年号纪年标签的只读快照。
 *
 * @param name 年号名
 * @param reignYearText 纪年中文文案（首年为「元」，其余为中文数字）
 * @param fullLabel 拼装完成的展示文案（如「乾隆二十五年」）
 * @param mark 三态标记
 */
data class ReignLabel(
    val name: String,
    val reignYearText: String,
    val fullLabel: String,
    val mark: Mark2,
)

/**
 * 公元年份区间标签的只读快照。
 *
 * @param text 区间文案；缺侧为开口（如「–1795」）
 * @param mark 三态标记
 */
data class YearSpanLabel(
    val text: String,
    val mark: Mark2,
)
