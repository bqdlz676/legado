package io.legado.app.core.map3ddeepen.label

/**
 * 标注候选：同类标注按 [importance] 大者优先占位（纯 JVM 不可变）。
 *
 * 为什么优先级挂在候选上而不是布局时再算：重要性是标注自身属性（地名等级、条目类型），
 * 布局引擎只负责按它排序；把优先级裁决留在数据侧，换一套排序口径不用动避让算法。
 *
 * @param id 标注唯一标识；留痕与回查靠它，禁止空白。
 * @param kind 同类分组键；避让只在同 kind 内判定，不同 kind 允许叠放。
 * @param importance 重要性分值；越大越先占位，并列按输入序稳定保留。
 * @param anchorX 锚点屏幕横坐标（标注左上）。
 * @param anchorY 锚点屏幕纵坐标（标注左上）。
 * @param width 标注宽（屏幕像素）；必须为正。
 * @param height 标注高（屏幕像素）；必须为正。
 */
data class MapLabelCandidate(
    val id: String,
    val kind: String,
    val importance: Int,
    val anchorX: Double,
    val anchorY: Double,
    val width: Double,
    val height: Double,
) {
    init {
        require(id.isNotBlank()) { "标注 id 禁止空白" }
        require(kind.isNotBlank()) { "标注 kind 禁止空白" }
        require(width > 0.0) { "标注宽度必须为正: $id" }
        require(height > 0.0) { "标注高度必须为正: $id" }
    }
}
