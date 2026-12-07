package io.legado.app.core.battleformation.formation

/**
 * 一次列位生成的结果快照（不可变，纯 JVM）。
 *
 * 为什么把降级标记与理由随快照带出而不是抛异常：人数不足是常见边界（收编残兵、缺额补缺），
 * 上层需要知道「这一阵是降级成纵队的」并据此调整战力折算；抛异常会把可恢复的边界变成崩溃。
 *
 * @param kind 实际采用的形制；降级纵队仍记请求形制，便于回读当初意图。
 * @param soldiers 实际入列兵力；空阵为 0。
 * @param spacing 落盘间距（已钳制到合法区间）。
 * @param slots 逐格格位；顺序即入列序号。
 * @param rows 排成的行数；空阵为 0。
 * @param cols 面宽列数；空阵为 0。
 * @param degraded true 表示人数不足、已从原形制降级为单列纵队。
 * @param reason 空阵 / 降级理由；正常成阵为空串。
 */
data class FormationLayout(
    val kind: FormationKind,
    val soldiers: Int,
    val spacing: Double,
    val slots: List<RankSlot>,
    val rows: Int,
    val cols: Int,
    val degraded: Boolean,
    val reason: String,
) {
    /** 格位数；与 [slots] 长度一致，供上层对账。 */
    fun slotCount(): Int = slots.size

    /** 是否空阵：兵力为 0。 */
    fun isEmpty(): Boolean = soldiers == 0
}
