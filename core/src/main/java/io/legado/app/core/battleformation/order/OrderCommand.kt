package io.legado.app.core.battleformation.order

/**
 * 一条行动指令（不可变值对象，纯 JVM）。
 *
 * @param seq 指令序号，正整数；同队列内用于对账先后。
 * @param action 指令动作；由 [OrderAction.parse] 解析后传入。
 * @param targetId 受令目标标识；空白视为非法指令。
 * @param issuedAtMs 发令时刻（毫秒）；时间一律由上层 nowMs 入参，本件不读系统钟。
 * @param note 附记说明，可空串；不参与冲突判定。
 */
data class OrderCommand(
    val seq: Int,
    val action: OrderAction,
    val targetId: String,
    val issuedAtMs: Long,
    val note: String,
)
