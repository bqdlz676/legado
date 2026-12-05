package io.legado.app.core.a2.timer2

/**
 * timer2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么用枚举而不是字符串散点：推定 / 钳制 / 非法三类边界必须在编译期被穷尽检查，
 * 上层按态分支时不会漏掉「逾期入轮、轮宽兜底、负编号」这类兜底路径。
 */
enum class WheelMark2 {
    /** 正常入轮 / 到期取出，无兜底痕迹。 */
    PLAIN,

    /** 兜底推定态：截止时刻已早于当前时刻（逾期），按即刻到期推定入轮，口径为推定而非实测。 */
    ASSUMED,

    /** 越界钳制态：轮宽 ≤0 夹回默认 16 槽；本对象后续落位都按兜底轮宽。 */
    CLAMPED,

    /** 非法输入态：编号 <0、截止时刻 <0；任务不入轮，不参与到期取出。 */
    INVALID,
}

/**
 * 时间轮任务回执。
 *
 * @param id 任务编号；非法回执回 -1
 * @param deadline 入轮给定的截止时刻
 * @param slot 落位槽号（0 起，轮宽内）
 * @param round 所处轮次；逾期回执为 -1，表示即刻到期
 * @param mark 三态标记
 */
data class TimerTask2(
    val id: Int,
    val deadline: Long,
    val slot: Int,
    val round: Long,
    val mark: WheelMark2,
)

/**
 * 出轮批量回执。
 *
 * @param taken 本轮到期取出的任务编号（保序）
 * @param migrated 跨轮迁移留下的任务编号；迁移后轮次减 1
 * @param skippedEmpty 本次跳过的空槽数
 * @param crossedRound 出轮时所在轮次
 * @param mark 回执总态：含非法入轮 INVALID；逾期推定 ASSUMED；轮宽兜底 CLAMPED；其余 PLAIN
 */
data class Drain2(
    val taken: List<Int>,
    val migrated: List<Int>,
    val skippedEmpty: Int,
    val crossedRound: Long,
    val mark: WheelMark2,
)

/**
 * 轮宽形态回执。
 *
 * @param span 生效轮宽（槽数）
 * @param clamped 原始轮宽 ≤0 是否被夹回默认值
 */
data class WheelShape2(
    val span: Int,
    val clamped: Boolean,
)
