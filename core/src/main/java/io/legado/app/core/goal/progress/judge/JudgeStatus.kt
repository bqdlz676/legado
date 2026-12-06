package io.legado.app.core.goal.progress.judge

/**
 * 达成状态四态：达标 / 部分达成 / 未达成 / 未记录。
 *
 * 为什么「未记录」与「未达成」并列：缺当日数据不能算作没读；实绩按 0 计，但状态必须可区分，
 * 否则 streak 连续达成会把「没记」误判成「断档」。
 */
enum class JudgeStatus {
    /** 完成度 ≥100%（超额部分已封顶，不计入完成度）。 */
    ACHIEVED,

    /** 完成度在 (0, 100%) 之间：有记录、未达标。 */
    PARTIAL,

    /** 有记录但完成度为 0：读了 0 量。 */
    NOT_ACHIEVED,

    /** 当日缺记录：实绩按 0 计，但不判未达成。 */
    NOT_RECORDED,
}
