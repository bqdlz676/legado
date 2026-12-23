package io.legado.app.ui.tool.marx

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.main.ForceLink
import io.legado.app.ui.main.ForceNode
import io.legado.app.ui.main.RelationGraphCanvas
import io.legado.app.ui.main.RelationView

/**
 * 概念地图 Tab。
 *
 * 图谱模式：复用 D14 既有 [RelationGraphCanvas] 自绘力导向画布，只换节点 / 连线数据
 * （66 概念节点，前驱 → 后继链边），不改画布渲染代码；点节点进概念半屏 Sheet。
 * 时间模式：按首提年份分组的双联视图。右上角「时间 / 图谱」切换。
 *
 * @param data 主题快照
 * @param selectedConceptId 当前选中概念 id；null 表示未展开 Sheet
 * @param onConceptSelect 点节点 / 概念回调
 */
@Composable
fun MarxConceptTab(
    data: MarxTopicData,
    selectedConceptId: String?,
    onConceptSelect: (String) -> Unit,
) {
    var timeMode by remember { mutableStateOf(false) }

    val view = remember(data.concepts) { buildRelationView(data.concepts) }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            BasicText(
                text = "概念地图",
                style = TextStyle(
                    color = InkTokens.TEXT_PRIMARY,
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Box(
                modifier = Modifier
                    .background(InkTokens.BRAND_GOLD.copy(alpha = 0.12f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                BasicText(
                    text = if (timeMode) "图谱" else "时间",
                    style = TextStyle(color = InkTokens.BRAND_COPPER, fontSize = 12.sp),
                    modifier = Modifier.clickable { timeMode = !timeMode },
                )
            }
        }

        if (timeMode) {
            ConceptTimeList(concepts = data.concepts)
        } else {
            RelationGraphCanvas(
                view = view,
                onSwitchCenter = { onConceptSelect(it.id) },
                onOpenPerson = { onConceptSelect(it.id) },
            )
        }
    }
}

/** 概念表 → D14 力导向视图模型：节点取概念，边取后继链；不改画布渲染。 */
private fun buildRelationView(concepts: List<MarxConceptView>): RelationView {
    val nodes = concepts.map { concept ->
        ForceNode(
            id = concept.id,
            name = concept.label,
            faction = concept.firstYear?.toString().orEmpty(),
            count = 1,
            identity = concept.work.orEmpty(),
            lifeSpan = concept.firstYear?.toString().orEmpty(),
            aliases = listOfNotNull(concept.quote),
            x = 0f,
            y = 0f,
            prevX = 0f,
            prevY = 0f,
        )
    }
    val links = concepts.flatMap { concept ->
        concept.next.map { nextId -> ForceLink(concept.id, nextId, 1, "后继") }
    }
    return RelationView(
        centerId = concepts.firstOrNull()?.id.orEmpty(),
        nodes = nodes,
        links = links,
        truncatedCount = 0,
    )
}

/** 时间双联视图：按首提年份分组列概念。 */
@Composable
private fun ConceptTimeList(concepts: List<MarxConceptView>) {
    val grouped = concepts.groupBy { it.firstYear ?: 0 }.toSortedMap()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        grouped.forEach { (year, list) ->
            BasicText(
                text = if (year == 0) "年份待核" else year.toString(),
                style = TextStyle(
                    color = InkTokens.BRAND_GOLD,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
            list.forEach { concept ->
                Column(Modifier.padding(vertical = 5.dp)) {
                    BasicText(
                        text = concept.label,
                        style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 13.sp),
                    )
                    concept.work?.takeIf { it.isNotBlank() }?.let { work ->
                        BasicText(
                            text = work,
                            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 概念半屏 Sheet 内容：首提年份 / 著作 / 原文 / 前后概念标签 / 出处许可。 */
@Composable
internal fun ConceptSheetContent(concept: MarxConceptView, concepts: List<MarxConceptView>) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        concept.firstYear?.let { year -> SheetRow(label = "首提年份", value = year.toString()) }
        concept.work?.takeIf { it.isNotBlank() }?.let { work -> SheetRow(label = "著作", value = work) }

        Spacer(Modifier.height(10.dp))
        BasicText(
            text = "原文摘录",
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
        )
        BasicText(
            text = concept.quote?.takeIf { it.isNotBlank() } ?: "摘录待核（公版原文回源后补录）",
            style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 13.sp),
            modifier = Modifier.padding(top = 4.dp),
        )

        Spacer(Modifier.height(10.dp))
        if (concept.prev.isNotEmpty()) {
            BasicText(
                text = "前驱概念：${concept.prev.joinToString("、") { labelOf(it, concepts) }}",
                style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
            )
        }
        if (concept.next.isNotEmpty()) {
            BasicText(
                text = "后继概念：${concept.next.joinToString("、") { labelOf(it, concepts) }}",
                style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
            )
        }

        Spacer(Modifier.height(10.dp))
        concept.source?.takeIf { it.isNotBlank() }?.let { source -> SheetRow(label = "出处", value = source) }
        concept.license?.takeIf { it.isNotBlank() }?.let { license -> SheetRow(label = "许可", value = license) }
        concept.confidence?.takeIf { it.isNotBlank() }?.let { confidence ->
            SheetRow(label = "置信度", value = confidence)
        }
    }
}
