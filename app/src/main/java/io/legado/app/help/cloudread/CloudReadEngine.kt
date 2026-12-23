package io.legado.app.help.cloudread

/**
 * 同步类别标识：与 [CloudReadPayload] 字段一一对应，供计划日志 / 源码断言 / 单测复用同一口径。
 */
object CloudReadCategory {
    const val PROGRESS = "progress"
    const val NOTEBOOK = "notebook"
    const val MEMOS = "memos"
    const val BOOKMARKS = "bookmarks"
    const val HIGHLIGHTS = "highlights"
    const val INK_ANNOTATIONS = "inkAnnotations"

    val ALL: List<String> = listOf(
        PROGRESS, NOTEBOOK, MEMOS, BOOKMARKS, HIGHLIGHTS, INK_ANNOTATIONS,
    )
}

/** 单类别裁决计划。 */
data class CategoryPlan(val category: String, val choice: LwwChoice)

/**
 * 一侧快照：类别 → 最新修改时间戳（毫秒）。缺省类别回落 0，视为该侧无数据。
 * 纯数据，不持有条目本体，便于编排层与单测只裁决时间维度。
 */
data class SyncSnapshot(val timestamps: Map<String, Long>) {
    fun timestamp(category: String): Long = timestamps[category] ?: 0L
}

/** 从远端载荷抽取各类别时间戳（条目时间戳最大值；空列表回落 0）。 */
fun CloudReadPayload.toSnapshot(): SyncSnapshot = SyncSnapshot(
    mapOf(
        CloudReadCategory.PROGRESS to (progress.maxOfOrNull { it.modifiedAt } ?: 0L),
        CloudReadCategory.NOTEBOOK to (notebook.maxOfOrNull { it.modifiedAt } ?: 0L),
        CloudReadCategory.MEMOS to (memos.maxOfOrNull { it.modifiedAt } ?: 0L),
        CloudReadCategory.BOOKMARKS to (bookmarks.maxOfOrNull { it.time } ?: 0L),
        CloudReadCategory.HIGHLIGHTS to (highlights.maxOfOrNull { it.time } ?: 0L),
        CloudReadCategory.INK_ANNOTATIONS to (inkAnnotations.maxOfOrNull { it.modifiedAt } ?: 0L),
    ),
)

/**
 * 同步编排（纯函数，不触网、不碰持久化）：本地快照 + 远端载荷（null = 远端无文件 / 已损坏）
 * → 各类别动作计划。远端为 null 时全部按「远端空」推本地；远端存在时逐类别走 LWW 裁决。
 */
fun planSync(local: SyncSnapshot, remote: CloudReadPayload?): List<CategoryPlan> {
    if (remote == null) {
        return CloudReadCategory.ALL.map { CategoryPlan(it, LwwChoice.PUSH_LOCAL) }
    }
    val remoteSnapshot = remote.toSnapshot()
    return CloudReadCategory.ALL.map { category ->
        CategoryPlan(category, decideLww(local.timestamp(category), remoteSnapshot.timestamp(category)))
    }
}
