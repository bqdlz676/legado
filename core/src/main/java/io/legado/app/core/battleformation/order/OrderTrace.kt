package io.legado.app.core.battleformation.order

/**
 * 指令受理留痕：接受 / 拒绝两类封闭分支（纯 JVM，不可变）。
 *
 * 为什么拒绝也要留痕：非法指令与冲突指令若静默丢弃，上层无法区分「没收到」与「被挡回」；
 * 逐条留痕便于事后复盘是谁的指令被拒、拒因是什么，符合「拒绝留痕」口径。
 */
sealed interface OrderTrace {
    /** 指令序号，回链 [OrderCommand.seq]。 */
    val seq: Int

    /** 受令目标标识，回链 [OrderCommand.targetId]。 */
    val targetId: String

    /** 受理 / 拒绝时刻（毫秒），取自指令入参时间，本件不读系统钟。 */
    val atMs: Long

    /** 指令被接受：进入已生效序列。 */
    data class Accepted(
        override val seq: Int,
        override val targetId: String,
        override val atMs: Long,
        val action: OrderAction,
    ) : OrderTrace

    /** 指令被拒绝：[kind] 区分非法输入与先令冲突，[reason] 为中文拒因。 */
    data class Rejected(
        override val seq: Int,
        override val targetId: String,
        override val atMs: Long,
        val kind: RejectKind,
        val reason: String,
    ) : OrderTrace
}

/** 拒绝类别：非法输入（数据闸门）与先令冲突（同一目标动作互斥）。 */
enum class RejectKind {
    /** 序号 / 目标 / 时间戳等输入不合法。 */
    ILLEGAL,

    /** 与同目标在先已生效的先令互斥；按「先令为准」驳回后令。 */
    CONFLICT,
}
