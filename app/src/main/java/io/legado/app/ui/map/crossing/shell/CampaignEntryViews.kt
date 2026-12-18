package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.CampaignCatalogEntry

/** 选仗列表行展示态：纯目录元数据，不含 armies / events / victory 运行态与栅格。 */
internal data class CampaignEntryView(
    val key: String,
    val title: String,
    val era: String,
    val opponents: String,
)

/** 对阵双方占位文案：sideNames 为空时不拼空串，留白由占位文案承担。 */
internal const val OPPONENTS_PLACEHOLDER = "对阵双方未载"

/** 目录条目 → 列表行展示态纯映射；只读入参、不回写，同一份输入两次映射逐字相等。 */
internal fun mapCampaignEntries(entries: List<CampaignCatalogEntry>): List<CampaignEntryView> =
    entries.map { entry ->
        CampaignEntryView(
            key = entry.key,
            title = entry.title,
            era = entry.era,
            opponents = opponentsLabel(entry.sideNames),
        )
    }

/** 对阵名串：空白名剔除；全空回落占位文案；多名按「 / 」拼接，顺序保留。 */
internal fun opponentsLabel(sideNames: List<String>): String {
    val names = sideNames.map { it.trim() }.filter { it.isNotBlank() }
    return if (names.isEmpty()) OPPONENTS_PLACEHOLDER else names.joinToString(" / ")
}
