package io.legado.app.core.a2.cron2

/**
 * cron2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么用枚举而不是字符串散点：推定 / 钳制 / 非法三类边界必须在编译期被穷尽检查，
 * 上层按态分支时不会漏掉「视野内无命中、步长兜底、表达式非法」这类兜底路径。
 */
enum class CronMark2 {
    /** 正常解析 / 命中触发，无兜底痕迹。 */
    PLAIN,

    /** 推定态：表达式合法，但给定视野内推算不出下一触发时刻，按暂无后续推定。 */
    ASSUMED,

    /** 钳制态：步长 ≤0 夹回 1；区间端点反转按交换后口径收口，后续匹配按收口值。 */
    CLAMPED,

    /** 非法输入态：段数不对、数字越界、token 不可解析；不参与触发匹配。 */
    INVALID,
}

/**
 * 五段 cron 表达式回执。
 *
 * @param minute 合法分钟集合 0..59
 * @param hour 合法小时集合 0..23
 * @param dom 合法日集合 1..31
 * @param month 合法月集合 1..12
 * @param dow 合法周集合 0(周日)..6(周六)
 * @param mark 回执总态：五段中任一非法即 INVALID；含钳制痕迹记 CLAMPED；其余 PLAIN
 * @param raw 原始表达式文本，对账回源用
 */
data class CronExpr2(
    val minute: Set<Int>,
    val hour: Set<Int>,
    val dom: Set<Int>,
    val month: Set<Int>,
    val dow: Set<Int>,
    val mark: CronMark2,
    val raw: String,
)

/**
 * 下次触发回执。
 *
 * @param epochSecond 命中的触发时刻（UTC 纪元秒）；未命中回 0
 * @param matched 是否在视野内找到下一触发时刻
 * @param mark 回执总态：表达式非法 INVALID；合法但视野内无命中 ASSUMED；命中 PLAIN
 */
data class CronFire2(
    val epochSecond: Long,
    val matched: Boolean,
    val mark: CronMark2,
)
