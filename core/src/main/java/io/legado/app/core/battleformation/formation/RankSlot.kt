package io.legado.app.core.battleformation.formation

/**
 * 单个入列兵卒的格位快照（不可变值对象，纯 JVM）。
 *
 * 为什么坐标用 Double 而不是 Int：间距按 [FormationPlanner] 的 spacing 均分，错牙 / 楔形
 * 会出现半间距偏移，整数坐标无法表达；坐标只参与几何推演，不做 IO 绘制。
 *
 * @param index 入列序号，从 0 起，按排阵顺序单调递增。
 * @param row 所在行（纵列号），从 0 起。
 * @param col 所在列（横排位），从 0 起。
 * @param x 横向坐标；同行相邻格位横距恒为 spacing（雁行错牙另加半间距偏移）。
 * @param y 纵向坐标；相邻行纵距恒为 spacing。
 */
data class RankSlot(
    val index: Int,
    val row: Int,
    val col: Int,
    val x: Double,
    val y: Double,
)
