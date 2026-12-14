package io.legado.app.ui.tool.cpc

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkEmptyState

/**
 * 党史路线 Tab：四渡赤水阶段条列 + 长征 17 段卡列。
 *
 * 阶段序列取自 [CpcTopicData.phases]（chishui_phases.json）；长征段取自
 * [CpcTopicData.marchSegments]，段内节点摘要回源平表 [CpcTopicData.marchNodes]，
 * 兵力缺考统一走「兵力未知」兜底。点赤水阶段卡片进阶段半屏 Sheet；点长征段卡进
 * 段内节点半屏 Sheet（节点名 + 兵力文本，节点为空回落「该段节点待核」）。
 * 段选中态 remember 在本屏内持有，不进 VM。
 *
 * @param data 主题快照
 * @param selectedPhaseId 当前选中阶段 id；null 未展开竹简卡
 * @param onPhaseSelect 点阶段回调
 */
@Composable
fun CpcRoutesTab(
    data: CpcTopicData,
    selectedPhaseId: String?,
    onPhaseSelect: (String) -> Unit,
) {
    val phases = remember(data) { data.phases }
    val marchSegments = remember(data) { data.marchSegments }
    // 长征段半屏选中态：remember 在本屏内，不进 VM。
    var selectedSegmentId by remember { mutableStateOf<String?>(null) }
    val selectedSegment = remember(selectedSegmentId, marchSegments) {
        marchSegments.firstOrNull { it.id == selectedSegmentId }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        // 图例：红军朱砂实线 / 国民党军铜色虚线，与战役卡语义一致。
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            LegendLine(color = InkTokens.COLOR_LINK, label = "中央红军")
            LegendLine(color = InkTokens.BRAND_COPPER, label = "国民党军")
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            phases.forEach { phase ->
                PhaseCard(
                    phase = phase,
                    selected = phase.id == selectedPhaseId,
                    onClick = { onPhaseSelect(phase.id) },
                )
            }
            if (phases.isEmpty()) {
                BasicText(
                    text = "赤水阶段待核（资产回源后补录）",
                    style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 11.sp),
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }

            MarchSection(
                marchSegments = marchSegments,
                onSegmentSelect = { selectedSegmentId = it.id },
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    // 长征段半屏 Sheet：按序列段内节点（节点名 + 兵力文本，兵力缺考走兜底文案）；
    // 节点为空回落封闭占位文案，不造空白态。
    InkBottomSheet(
        visible = selectedSegmentId != null,
        onDismiss = { selectedSegmentId = null },
        title = selectedSegment?.name.orEmpty(),
    ) {
        selectedSegment?.let { segment ->
            SegmentSheetContent(segment = segment)
        }
    }
    }
}

/**
 * 长征 17 段分区：段名 / 年份 / 起讫 / 节点数 + 节点摘要（兵力缺考兜底「兵力未知」）。
 * 段表为空时回落既有 [InkEmptyState]，不空白、不崩溃；段卡点击进段内节点半屏 Sheet。
 */
@Composable
private fun MarchSection(
    marchSegments: List<CpcMarchSegmentView>,
    onSegmentSelect: (CpcMarchSegmentView) -> Unit,
) {
    if (marchSegments.isEmpty()) {
        InkEmptyState(message = "长征段数据待核（资产回源后补录）", compact = true)
        return
    }
    Column(Modifier.padding(top = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "长征路线",
                style = TextStyle(
                    color = InkTokens.TEXT_PRIMARY,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                ),
            )
            BasicText(
                text = "${marchSegments.size} 段",
                style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 11.sp),
            )
        }
        marchSegments.forEach { seg ->
            MarchSegmentCard(seg, onClick = { onSegmentSelect(seg) })
        }
    }
}

/** 长征段卡片：金色侧条 + 段名 / 年份起讫 / 节点数；下挂挂接节点摘要与兵力兜底文案；点击进段内节点 Sheet。 */
@Composable
private fun MarchSegmentCard(seg: CpcMarchSegmentView, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .padding(vertical = 6.dp)
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(22.dp).background(InkTokens.BRAND_GOLD))
            Spacer(Modifier.width(10.dp))
            Column {
                BasicText(
                    text = seg.name,
                    style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 13.sp),
                )
                val meta = buildList {
                    seg.year?.let { add("${it} 年") }
                    val places = listOfNotNull(seg.fromPlace, seg.toPlace)
                    if (places.size == 2) add(places.joinToString(" → "))
                    add("${seg.nodeCount} 节点")
                }.joinToString(" · ")
                BasicText(
                    text = meta,
                    style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (seg.nodes.isEmpty()) {
            BasicText(
                text = "节点锚点待核",
                style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 10.sp),
                modifier = Modifier.padding(top = 6.dp),
            )
        } else {
            seg.nodes.forEach { node ->
                Column(Modifier.padding(top = 4.dp)) {
                    node.event?.takeIf { it.isNotBlank() }?.let { event ->
                        BasicText(
                            text = event,
                            style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 10.sp),
                        )
                    }
                    BasicText(
                        text = "兵力：${node.troopsText}",
                        style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 10.sp),
                    )
                }
            }
        }
    }
}

/** 图例线：色段 + 标签。 */
@Composable
private fun LegendLine(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(22.dp)
                .height(1.dp)
                .background(color),
        )
        BasicText(
            text = label,
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

/** 赤水阶段卡片：名号 + 日期 + 渡口；点击进半屏 Sheet。 */
@Composable
private fun PhaseCard(phase: CpcPhaseView, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .padding(vertical = 6.dp)
            .background(if (selected) InkTokens.BG_SURFACE else androidx.compose.ui.graphics.Color.Transparent)
            .padding(12.dp)
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(22.dp).background(InkTokens.COLOR_LINK))
            Spacer(Modifier.width(10.dp))
            Column {
                BasicText(
                    text = phase.name,
                    style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 13.sp),
                )
                phase.dateRange?.takeIf { it.isNotBlank() }?.let { range ->
                    BasicText(
                        text = range,
                        style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        if (phase.crossings.isNotEmpty()) {
            BasicText(
                text = "渡口：${phase.crossings.joinToString("、")}",
                style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 10.sp),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/**
 * 长征段半屏 Sheet 内容：按序列段内节点（节点名 + 兵力文本）；节点名为地点回落事件摘要，
 * 再回落节点 id；兵力文本解析期已缺考回落 [UNKNOWN_TROOPS_TEXT]。节点为空回落
 * [SEGMENT_NODES_PENDING] 封闭占位，不造假节点、不留空白态。
 */
@Composable
internal fun SegmentSheetContent(segment: CpcMarchSegmentView) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        segment.year?.let { year -> SheetRow(label = "年份", value = "${year} 年") }
        val places = listOfNotNull(segment.fromPlace, segment.toPlace)
        if (places.size == 2) {
            SheetRow(label = "起讫", value = places.joinToString(" → "))
        }

        Spacer(Modifier.height(10.dp))
        BasicText(
            text = "段内节点",
            style = TextStyle(
                color = InkTokens.TEXT_SECONDARY,
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        if (segment.nodes.isEmpty()) {
            InkEmptyState(message = SEGMENT_NODES_PENDING, compact = true)
        } else {
            segment.nodes.forEachIndexed { index, node ->
                Column(Modifier.padding(vertical = 4.dp)) {
                    BasicText(
                        text = "${index + 1}. ${nodeDisplayName(node)}",
                        style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 12.sp),
                    )
                    node.event?.takeIf { it.isNotBlank() && it != node.place }?.let { event ->
                        BasicText(
                            text = event,
                            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 10.sp),
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    BasicText(
                        text = "兵力：${node.troopsText}",
                        style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 10.sp),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

/** 阶段半屏 Sheet 内容：日期 / 渡口 / 部队序列 / 目标意图结果 / 推演声明。 */
@Composable
internal fun PhaseSheetContent(phase: CpcPhaseView) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        phase.dateRange?.takeIf { it.isNotBlank() }?.let { range ->
            SheetRow(label = "起讫", value = range)
        }
        if (phase.crossings.isNotEmpty()) {
            SheetRow(label = "渡口", value = phase.crossings.joinToString("、"))
        }

        Spacer(Modifier.height(10.dp))
        BasicText(
            text = "参战部队",
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp, fontFamily = FontFamily.Serif),
        )
        phase.armies.forEach { army ->
            Column(Modifier.padding(vertical = 3.dp)) {
                BasicText(
                    text = army.name,
                    style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 12.sp),
                )
                army.objective?.takeIf { it.isNotBlank() }?.let { objective ->
                    BasicText(
                        text = objective,
                        style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 10.sp),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        phase.objective?.takeIf { it.isNotBlank() }?.let { objective ->
            PhaseBlock(label = "阶段目标", body = objective)
        }
        phase.intent?.takeIf { it.isNotBlank() }?.let { intent ->
            PhaseBlock(label = "决策意图", body = intent)
        }
        phase.result?.takeIf { it.isNotBlank() }?.let { result ->
            PhaseBlock(label = "阶段结果", body = result)
        }
        phase.disclaimer?.takeIf { it.isNotBlank() }?.let { disclaimer ->
            BasicText(
                text = disclaimer,
                style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 10.sp),
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

/** 阶段块：小标题 + 正文。 */
@Composable
private fun PhaseBlock(label: String, body: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        BasicText(
            text = label,
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp, fontFamily = FontFamily.Serif),
        )
        BasicText(
            text = body,
            style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 13.sp),
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** Sheet 单行：标签 + 值。 */
@Composable
private fun SheetRow(label: String, value: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        BasicText(
            text = "$label：",
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
        )
        BasicText(
            text = value,
            style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 11.sp),
        )
    }
}
