package io.legado.app.ui.tool.cpc

/** 党史章节导航不可变状态：纯数据，不引 View/Compose/Context，JVM 单测直调；章节取 [CpcTopicData.marchSegments]。 */
data class CpcChapterState(
    val sectionIndex: Int,
    val currentIndex: Int,
    val total: Int,
    val visited: Set<Int>,
    val progress: Float,
    val openChapterId: String? = null,
) {
    val canGoNext: Boolean get() = total > 0 && currentIndex < total - 1
}
/** 分节 Tab 数（年表/根据地/路线），与 CpcTabRow 标签一一对应。 */
internal const val CPC_SECTION_COUNT = 3
private fun cpcProgressOf(index: Int, total: Int): Float =
    if (total <= 1) 0f else index.toFloat() / (total - 1).toFloat()
/** 初始状态：落首章并记已读。 */
fun cpcChapterInitial(total: Int, sectionIndex: Int = 0): CpcChapterState {
    val t = total.coerceAtLeast(0)
    val s = sectionIndex.coerceIn(0, CPC_SECTION_COUNT - 1)
    return CpcChapterState(s, 0.coerceIn(0, (t - 1).coerceAtLeast(0)), t, if (t == 0) emptySet() else setOf(0), cpcProgressOf(0, t))
}
/** 下一章：可前进则 +1 并入已读；末章重复调用原位不越界，返回新快照。 */
fun CpcChapterState.nextChapter(): CpcChapterState {
    if (!canGoNext) return this
    val n = currentIndex + 1
    return copy(currentIndex = n, visited = visited + n, progress = cpcProgressOf(n, total))
}
/** 按序号选章：夹紧合法区间；空序列回落首章并清空已读。 */
fun CpcChapterState.selectChapter(index: Int): CpcChapterState {
    if (total <= 0) return copy(currentIndex = 0, visited = emptySet(), progress = 0f)
    val c = index.coerceIn(0, total - 1)
    return copy(currentIndex = c, visited = visited + c, progress = cpcProgressOf(c, total))
}
/** 重建回读：序号 null/越界落首章；已读只留合法下标；浮层锚点不随重建恢复。 */
fun restoreCpcChapterState(
    savedIndex: Int?, total: Int, savedVisited: Set<Int>? = null, savedSection: Int = 0,
): CpcChapterState {
    val t = total.coerceAtLeast(0)
    val s = savedSection.coerceIn(0, CPC_SECTION_COUNT - 1)
    if (t == 0) return CpcChapterState(s, 0, 0, emptySet(), 0f)
    val r = savedIndex?.takeIf { it in 0 until t } ?: 0
    val v = (savedVisited ?: emptySet()).filter { it in 0 until t }.toSet() + r
    return CpcChapterState(s, r, t, v, cpcProgressOf(r, t))
}
/** 打开章节浮层；同一章重复打开不产生第二个浮层槽位。 */
fun CpcChapterState.openChapter(id: String): CpcChapterState = copy(openChapterId = id)
/** 收口浮层，不动落点与已读。 */
fun CpcChapterState.closeSheet(): CpcChapterState = copy(openChapterId = null)
/** 返回归约：先关浮层，无浮层才退出；只读快照便于单测钉返回链。 */
sealed interface CpcChapterBack {
    data class DismissSheet(val state: CpcChapterState) : CpcChapterBack
    data object Exit : CpcChapterBack
}
fun CpcChapterState.onBack(): CpcChapterBack =
    if (openChapterId != null) CpcChapterBack.DismissSheet(closeSheet()) else CpcChapterBack.Exit
