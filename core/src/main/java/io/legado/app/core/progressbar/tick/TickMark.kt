package io.legado.app.core.progressbar.tick

/**
 * 进度条刻度（不可变纯数据，纯 JVM）。
 *
 * 为什么独立成件：刻度只认「归一化位置 + 章节身份 + 文案 + 是否强制」，不挂视图状态、
 * 不读时钟；刻度的密度裁剪、章界强制、去重全部在 [TickPlanner] 内核完成，本件可单测。
 *
 * @param position 刻度在条上的归一化位置，闭区间 [0f, 1f]；越界值由规划器钳制留痕
 * @param chapterIndex 刻度所属章节序号（0 起始）；<0 判脏，规划时剔除留痕
 * @param label 刻度文案（章名 / 数字标注）；空串允许，由上层回显时再补占位
 * @param forced 是否章界强制刻度：密度自适应裁刻度时强制保留，不参与稀疏化
 */
data class TickMark(
    val position: Float,
    val chapterIndex: Int,
    val label: String,
    val forced: Boolean = false,
)
