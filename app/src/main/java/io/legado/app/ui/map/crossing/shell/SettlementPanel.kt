package io.legado.app.ui.map.crossing.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.map.crossing.AarDigestCard
import io.legado.app.ui.map.crossing.engine.VictoryProgress
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * P1-7 战后结算弹层（只读展示层）。
 *
 * 职责：终局后把 [SettlementView] 铺成一张绢帛结算卡——总分与星级、四维分项条、胜利条件进度、
 * 复盘短句、时间轴打点、评语与摘要卡（[AarDigestCard]）。本层不评分、不重算文案、不回写控制器；
 * 分数 / 档位 / 进度 / 打点逐字取自引擎纯函数与只读投影（[buildSettlementView]）。
 *
 * 适用条件：壳层终局态（snapshot.status != ONGOING）时挂本层；关闭只回写壳层显隐态。
 * 边界兜底：空快照链 / 降级成绩单由展示态标注「降级」提示行；投影缺失时条件列出占位句，
 * 不留空白、不冒充已完成；长内容走竖滚，卡片高度有界不遮死屏幕。
 */
@Composable
internal fun SettlementOverlay(
    snapshots: List<TurnSnapshot>,
    ownSideId: String,
    projection: VictoryProgress.ProgressProjection?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 展示态是纯函数产物：同一组入参只映射一次，重组时按 key 复用，不重复评分。
    val view = remember(snapshots, ownSideId, projection) {
        buildSettlementView(snapshots, ownSideId, projection)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(CrossingTokens.bgPage).copy(alpha = 0.94f))
            // 遮罩层吞掉落在空白处的点按：结算卡盖在军图之上时，不把点选透传到下层画布。
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.96f), RoundedCornerShape(12.dp))
                .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = "战后结算",
                    style = TextStyle(
                        color = Color(CrossingTokens.textPrimary),
                        fontSize = 18.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = view.headline,
                    style = TextStyle(
                        color = settlementHeadlineColor(view.report.finalStatus),
                        fontSize = 22.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )
                Spacer(Modifier.width(6.dp))
                SettlementActionButton(text = "返回战场", onClick = onClose)
            }
            BasicText(
                text = view.statusLine,
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )

            // 内容区竖滚：高度由外层列剩余空间约束，长清单不撑破卡片、不遮死屏幕。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // —— 总分与星级 ——
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicText(
                        text = view.total.toString(),
                        style = TextStyle(
                            color = Color(CrossingTokens.brandGold),
                            fontSize = 40.sp,
                            fontFamily = InkFonts.composeTitleFamily,
                        ),
                    )
                    BasicText(
                        text = " / 100",
                        style = TextStyle(
                            color = Color(CrossingTokens.textSecondary),
                            fontSize = 13.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        BasicText(
                            text = view.starText,
                            style = TextStyle(
                                color = Color(CrossingTokens.brandGold),
                                fontSize = 18.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                        )
                        if (view.degraded) {
                            BasicText(
                                text = "降级报告·仅供参考",
                                style = TextStyle(
                                    color = Color(CrossingTokens.textAccent),
                                    fontSize = 11.sp,
                                    fontFamily = InkFonts.composeFamily,
                                ),
                            )
                        }
                    }
                }
                SettlementBar(fraction = view.total / 100f, height = 6.dp)

                // —— 四维分项 ——
                SettlementSectionTitle("四维评分")
                view.dimensions.forEach { dim ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BasicText(
                                text = dim.label,
                                style = TextStyle(
                                    color = Color(CrossingTokens.textSecondary),
                                    fontSize = 12.sp,
                                    fontFamily = InkFonts.composeFamily,
                                ),
                            )
                            Spacer(Modifier.weight(1f))
                            BasicText(
                                text = dim.score.toString(),
                                style = TextStyle(
                                    color = Color(CrossingTokens.textPrimary),
                                    fontSize = 12.sp,
                                    fontFamily = InkFonts.composeFamily,
                                ),
                            )
                        }
                        SettlementBar(fraction = dim.score / 100f, height = 3.dp)
                    }
                }

                // —— 胜利条件进度 ——
                SettlementSectionTitle("胜利条件")
                if (view.projectionMissing) {
                    BasicText(
                        text = "胜利进度投影缺失：本局结算不对照进度，只看成绩单。",
                        style = TextStyle(
                            color = Color(CrossingTokens.textTertiary),
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            text = "总进度 ${view.overallPercent}%",
                            style = TextStyle(
                                color = Color(CrossingTokens.textSecondary),
                                fontSize = 12.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                        )
                    }
                    SettlementBar(fraction = view.overallPercent / 100f, height = 4.dp)
                    view.conditions.forEach { node -> SettlementConditionRow(node, 0) }
                }

                // —— 复盘短句 ——
                SettlementSectionTitle("复盘简记")
                view.narrativeLines.forEach { line ->
                    BasicText(
                        text = line,
                        style = TextStyle(
                            color = Color(CrossingTokens.textSecondary),
                            fontSize = 13.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                }

                // —— 时间轴打点 ——
                SettlementSectionTitle("时间轴")
                if (view.marks.isEmpty()) {
                    BasicText(
                        text = "无时间轴打点。",
                        style = TextStyle(
                            color = Color(CrossingTokens.textTertiary),
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                } else {
                    view.marks.forEach { mark ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BasicText(
                                text = "第 ${mark.turn} 回合",
                                style = TextStyle(
                                    color = Color(CrossingTokens.brandGold),
                                    fontSize = 11.sp,
                                    fontFamily = InkFonts.composeFamily,
                                ),
                            )
                            Spacer(Modifier.width(8.dp))
                            BasicText(
                                text = mark.label,
                                style = TextStyle(
                                    color = Color(if (mark.isResult) CrossingTokens.textPrimary else CrossingTokens.textSecondary),
                                    fontSize = 12.sp,
                                    fontFamily = InkFonts.composeFamily,
                                ),
                            )
                        }
                    }
                }

                // —— 评语（评分器原话） ——
                if (view.report.notes.isNotEmpty()) {
                    SettlementSectionTitle("评语")
                    view.report.notes.forEach { note ->
                        BasicText(
                            text = "· $note",
                            style = TextStyle(
                                color = Color(CrossingTokens.textSecondary),
                                fontSize = 12.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                        )
                    }
                }

                // —— 战报摘要（GOTY-35 AarDigestCard 进终局展示；逐字消费摘要层输出） ——
                SettlementSectionTitle("战报摘要")
                AarDigestCard(report = view.report, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** 结算卡一条进度条：底槽细线 + 暖金实条，fraction 越界钳制在 0..1。 */
@Composable
private fun SettlementBar(fraction: Float, height: Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .background(Color(CrossingTokens.colorDivider).copy(alpha = 0.35f), RoundedCornerShape(2.dp)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(height)
                .background(Color(CrossingTokens.brandGold), RoundedCornerShape(2.dp)),
        )
    }
}

/** 结算卡小节标题：暖金短标，与正文层级拉开。 */
@Composable
private fun SettlementSectionTitle(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = Color(CrossingTokens.brandGold),
            fontSize = 13.sp,
            fontFamily = InkFonts.composeFamily,
        ),
    )
}

/** 胜利条件一条（递归）：正文一行短标 + 引擎 detail 原文；复合条件子条缩进。 */
@Composable
private fun SettlementConditionRow(node: SettlementConditionView, depth: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        BasicText(
            text = "· ${node.label} · ${if (node.met) "已达成" else "未达成"} · ${node.percent}%",
            style = TextStyle(
                color = Color(if (node.met) CrossingTokens.brandGold else CrossingTokens.textSecondary),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.padding(start = (depth * 12).dp),
        )
        if (node.detail.isNotBlank()) {
            BasicText(
                text = node.detail,
                style = TextStyle(
                    color = Color(CrossingTokens.textTertiary),
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier.padding(start = (depth * 12 + 12).dp),
            )
        }
    }
    node.children.forEach { child -> SettlementConditionRow(child, depth + 1) }
}

/** 结算卡动作按钮：暖金字 + 细描边，点击回调只做壳层显隐回写。 */
@Composable
private fun SettlementActionButton(text: String, onClick: () -> Unit) {
    BasicText(
        text = text,
        style = TextStyle(
            color = Color(CrossingTokens.brandGold),
            fontSize = 13.sp,
            fontFamily = InkFonts.composeFamily,
        ),
        modifier = Modifier
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(8.dp))
            .pointerInput(text) { detectTapGestures { onClick() } }
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/** 终局档位配色：胜走暖金、败走朱砂、平走茶褐、其余回落灰褐。 */
private fun settlementHeadlineColor(status: BattleStatus?): Color = when (status) {
    BattleStatus.VICTORY -> Color(CrossingTokens.brandGold)
    BattleStatus.DEFEAT -> Color(CrossingTokens.textAccent)
    BattleStatus.DRAW -> Color(CrossingTokens.textSecondary)
    BattleStatus.ONGOING -> Color(CrossingTokens.textTertiary)
    null -> Color(CrossingTokens.textTertiary)
}