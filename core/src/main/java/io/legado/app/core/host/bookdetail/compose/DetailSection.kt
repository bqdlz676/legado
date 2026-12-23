package io.legado.app.core.host.bookdetail.compose

/**
 * 详情页一行：标签 + 已兜底后的取值。
 *
 * 为什么取值不记 null：占位口径在组装层统一收口为「未知」，展示层不再判空，
 * 避免同一套空值判断散落到每个渲染分支。
 *
 * @property label 行标签，如「作者」「进度」。
 * @property value 行取值，缺失时为占位串 [DetailAssembler.UNKNOWN]，永不为 null。
 */
data class DetailRow(val label: String, val value: String)

/**
 * 详情页一段：段标题 + 有序行列表。
 *
 * 为什么段内至少保留一行：缺字段出占位行而不空行，段结构稳定，翻页 / 折叠不会跳段。
 *
 * @property title 段标题，取值见 [TITLE_INTRO] / [TITLE_INFO] / [TITLE_PROGRESS]。
 * @property rows 段内有序行列表；非空。
 */
data class DetailSection(val title: String, val rows: List<DetailRow>) {

    companion object {
        /** 简介段标题。 */
        const val TITLE_INTRO = "简介"

        /** 书籍信息段标题。 */
        const val TITLE_INFO = "书籍信息"

        /** 阅读进度段标题。 */
        const val TITLE_PROGRESS = "阅读进度"
    }
}
