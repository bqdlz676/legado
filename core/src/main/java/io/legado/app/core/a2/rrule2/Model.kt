package io.legado.app.core.a2.rrule2

/**
 * rrule2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么用枚举而不是字符串散点：推定 / 钳制 / 非法三类边界必须在编译期被穷尽检查，
 * 上层按态分支时不会漏掉「调用方截断、月日兜底、规则非法」这类兜底路径。
 */
enum class RRuleMark2 {
    /** 正常展开，无兜底痕迹。 */
    PLAIN,

    /** 推定态：展开被调用方条数上限截断；或 BYDAY 挂在非 WEEKLY 频次上被忽略。 */
    ASSUMED,

    /** 钳制态：INTERVAL ≤0 夹回 1；月锚日超出当月天数夹回当月末日。 */
    CLAMPED,

    /** 非法输入态：频次未知、COUNT ≤0、BYDAY 别名不可解析；不参与展开。 */
    INVALID,
}

/** 重复频次：日 / 周 / 月 / 年。 */
enum class Freq2 {
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY,
}

/**
 * 重复规则回执。
 *
 * @param freq 重复频次
 * @param interval 间隔（≥1；≤0 已钳制为 1）
 * @param byDay 限定周集合 0(周日)..6(周六)；仅 WEEKLY 生效
 * @param count 需展开的非排除次数
 * @param exDates 排除日纪元秒集合；命中日跳过且不计入 count
 * @param mark 回执总态
 * @param raw 原始规则文本，对账回源用
 */
data class RRule2(
    val freq: Freq2,
    val interval: Int,
    val byDay: Set<Int>,
    val count: Int,
    val exDates: Set<Long>,
    val mark: RRuleMark2,
    val raw: String,
)

/**
 * 单次展开回执。
 *
 * @param epochSecond 命中日 00:00:00Z 纪元秒
 * @param index 非排除序号（0 起）；被排除日回 -1
 * @param excluded 是否落在排除日
 * @param mark 该次回执标记
 */
data class RRuleOccurrence2(
    val epochSecond: Long,
    val index: Int,
    val excluded: Boolean,
    val mark: RRuleMark2,
)

/**
 * 展开批量回执。
 *
 * @param occurrences 展开序列（含被排除日条目）
 * @param terminated 是否触及年 9999 上界而越界终止
 * @param mark 回执总态：输入非法 INVALID；被条数上限截断 ASSUMED；其余 PLAIN
 */
data class RRuleExpand2(
    val occurrences: List<RRuleOccurrence2>,
    val terminated: Boolean,
    val mark: RRuleMark2,
)
