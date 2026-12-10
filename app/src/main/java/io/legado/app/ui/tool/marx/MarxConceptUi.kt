package io.legado.app.ui.tool.marx

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.person.graph.Graph
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.graph.ForceGraphCanvas
import io.legado.app.ui.components.graph.ForceLink
import io.legado.app.ui.components.graph.ForceNode
import io.legado.app.ui.components.graph.RelationView
import io.legado.app.ui.components.contract.ComponentVisualState

/**
 * D18 概念 Tab UI（清单 D18 ②）：力导向图（暖金圆环节点 + 铜色前驱→后继箭头）；
 * 点节点 Sheet 展开首次提出年份 + 著作 + 原文 + 前后概念标签；右上角「时间」切概念-时间双联视图。
 *
 * 复用边界（F-10 / 路线 §4.1）：力导向布局 / Canvas 绘制 / 收敛截断全部走共享层
 * `ui.components.graph.ForceGraphCanvas`（D14 同一套渲染），本件只把概念条目映射成
 * 共享 [RelationView] 数据，不造第二套力导向、不改渲染代码、不引第三方图库。
 */
@Composable
internal fun ConceptTab(
    graph: Graph,
    conceptIndex: Map<String, MarxConcept>,
    onSelect: (MarxConcept?) -> Unit
) {
    if (graph.nodes.isEmpty()) {
        InkEmptyState(
            message = "概念地图资料待补",
            state = ComponentVisualState.EMPTY,
            modifier = Modifier.fillMaxSize()
        )
        return
    }
    var timeView by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        if (timeView) {
            ConceptTimeList(conceptIndex = conceptIndex, onSelect = onSelect)
        } else {
            val view = remember(graph) { graphToConceptView(graph) }
            ForceGraphCanvas(
                view = view,
                modifier = Modifier.fillMaxSize(),
                title = "概 念 地 图",
                hint = "点节点看概念脉络 · 前驱→后继",
                onSwitchCenter = { node -> onSelect(conceptIndex[node.id]) },
                onOpenPerson = { node -> onSelect(conceptIndex[node.id]) },
            )
        }

        // 右上角「时间 / 图谱」双联视图切换。
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp, 12.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(InkTokens.BG_SURFACE)
                .clickable { timeView = !timeView }
                .padding(10.dp, 6.dp)
        ) {
            BasicText(
                text = if (timeView) "图谱" else "时间",
                style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY)
            )
        }
    }
}

/** 数据层 [Graph] → 共享层 [RelationView]；只换数据，不改渲染。概念节点全暖金环、边为有向箭头。 */
private fun graphToConceptView(graph: Graph): RelationView {
    val nodes = graph.nodes.map { node ->
        ForceNode(
            id = node.id,
            name = node.name,
            faction = "concept",
            count = 1,
            identity = node.identity,
            lifeSpan = node.lifeSpan,
            aliases = emptyList(),
            x = 0f,
            y = 0f,
            prevX = 0f,
            prevY = 0f,
            goldRing = true,
        )
    }
    val links = graph.edges.map { edge ->
        ForceLink(
            source = edge.source,
            target = edge.target,
            weight = edge.weight,
            label = edge.label,
            directed = true,
        )
    }
    return RelationView(
        centerId = graph.nodes.firstOrNull()?.id.orEmpty(),
        nodes = nodes,
        links = links,
        truncatedCount = 0,
    )
}

/** 概念-时间双联视图：按首次提出年份升序分组，点条目同样开概念 Sheet。 */
@Composable
private fun ConceptTimeList(
    conceptIndex: Map<String, MarxConcept>,
    onSelect: (MarxConcept?) -> Unit
) {
    val grouped = remember(conceptIndex) { MarxConceptGraph.groupByYear(conceptIndex.values.toList()) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        grouped.forEach { (year, concepts) ->
            BasicText(
                text = year?.toString() ?: "年份待考",
                style = TextStyle(
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    color = InkTokens.BRAND_COPPER,
                ),
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
            )
            concepts.forEach { concept ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(InkTokens.BG_SURFACE)
                        .clickable { onSelect(concept) }
                        .padding(12.dp, 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(
                        text = concept.label,
                        style = TextStyle(
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Serif,
                            color = InkTokens.TEXT_PRIMARY,
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    BasicText(
                        text = concept.work,
                        style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY)
                    )
                }
            }
        }
        if (conceptIndex.isEmpty()) {
            InkEmptyState(
                message = "概念年表待补",
                state = ComponentVisualState.EMPTY,
                compact = true
            )
        }
    }
}

/** 概念节点半屏 Sheet：首次提出年份 + 著作 + 原文摘录 + 前后概念标签 + 来源 / 许可。 */
@Composable
internal fun ConceptSheet(
    concept: MarxConcept,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(InkTokens.BG_SURFACE)
            .padding(20.dp, 18.dp, 20.dp, 24.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = concept.label,
                    style = TextStyle(
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        color = InkTokens.TEXT_PRIMARY
                    ),
                    modifier = Modifier.weight(1f)
                )
                BasicText(
                    text = "关闭",
                    style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY),
                    modifier = Modifier.clickable { onDismiss() }
                )
            }
            val year = concept.firstYear?.toString() ?: "年份待考"
            BasicText(
                text = "$year · 《${concept.work}》",
                style = TextStyle(fontSize = 10.5.sp, color = InkTokens.BRAND_COPPER),
                modifier = Modifier.padding(top = 5.dp)
            )
            BasicText(
                text = concept.excerpt?.takeIf { it.isNotBlank() } ?: "原文摘录待补",
                style = TextStyle(fontSize = 12.sp, color = InkTokens.TEXT_SECONDARY, lineHeight = 18.sp),
                modifier = Modifier.padding(top = 10.dp)
            )
            if (concept.predecessors.isNotEmpty()) {
                BasicText(
                    text = "前驱：${concept.predecessors.joinToString(" / ")}",
                    style = TextStyle(fontSize = 10.5.sp, color = InkTokens.TEXT_TERTIARY),
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            if (concept.successors.isNotEmpty()) {
                BasicText(
                    text = "后继：${concept.successors.joinToString(" / ")}",
                    style = TextStyle(fontSize = 10.5.sp, color = InkTokens.TEXT_TERTIARY),
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            BasicText(
                text = "来源：${concept.source}",
                style = TextStyle(fontSize = 9.5.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier.padding(top = 10.dp)
            )
            concept.license?.takeIf { it.isNotBlank() }?.let { license ->
                BasicText(
                    text = "许可：$license",
                    style = TextStyle(fontSize = 9.5.sp, color = InkTokens.TEXT_TERTIARY),
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
    }
}
