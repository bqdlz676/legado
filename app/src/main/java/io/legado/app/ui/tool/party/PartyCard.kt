package io.legado.app.ui.tool.party

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.card.CardBase
import io.legado.app.ui.card.CardState
import io.legado.app.ui.card.CardTokens

/**
 * D19 党史卡片装配（切片-25 :32–:33「发现页 · 马克思/党史卡片」党史变体）。
 *
 * 逐字口径：竖排标题 18sp 暖金 Bold；副标题 12sp 石青；时间线示意（首端日期 —— 尾端日期）；
 * 边框朱砂 1px（[CardTokens.cinnabar]，既有 token，不新造裸色值）；底色毛玻璃 + 深墨 15% 透底。
 * 与马克思卡同尺寸同布局，唯一可见差异即边框色；阴影 / 圆角 / 五态 / 颗粒全部复用 [CardBase]，本组件不复制阴影代码。
 * 适用条件：仅 D19 党史专题上卡；非党史专题不要复用本组件。
 */

/** 标题 / 正文宋体兜底：字体子集由字体模块落地，此处统一 Serif，与包内其他卡片口径一致。 */
private val PartyFont = InkFonts.composeFamily

/**
 * 党史卡片 Composable。
 *
 * @param model 党史专题快照；DEGRADED / EMPTY 态只渲染待核文案，不补占位假条目。
 * @param title 竖排主标题；缺省「党史」，超长按 [verticalPartyTitle] 逐字换行截断。
 * @param subtitle 副标题，石青次级标注；缺省取类别 label。
 * @param state 交互五态，透传基座 [CardBase]。
 * @param selectedNodeId 当前选中节点锚点；用于高亮当前行，可空。
 * @param onNodeClick 节点行点击回调；接线层（发现页 → 专题详情）注入跳转，本组件不持有路由。
 * @param modifier 外部给定尺寸 / 对齐；「与马克思卡同尺寸」由调用方修饰符保证。
 */
@Composable
fun PartyTopicCard(
    model: PartyTopicModel,
    title: String = "党史",
    subtitle: String = model.category.label,
    state: CardState = CardState.Default,
    selectedNodeId: String? = null,
    onNodeClick: (PartyCrossingNode) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    CardBase(
        state = state,
        modifier = modifier
            // 1px 朱砂边框：基座默认 0 stroke，本卡属规格原文指定边框变体，在外壳层补边线；shape 复用基座圆角 token。
            // 色值取 PartySpecs.cpcBorderColor（转发 CardTokens.cinnabar），宽度取 PartySpecs.borderWidth，D19 单源。
            .border(
                PartySpecs.borderWidth,
                PartySpecs.cpcBorderColor,
                RoundedCornerShape(PartySpecs.cardRadius),
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // 深墨 15% 透底：规格五「底色毛玻璃 + 深墨 15% 透底」；压在基座纸白颗粒之上，形成暗调磨砂面。
                .background(CardTokens.ink.copy(alpha = PartySpecs.inkTintAlpha))
                .partyFrostBlur(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(PartySpecs.cardGap),
            ) {
                // 标题行：党史图标 24×24dp（ic_topic_cpc：五角星描边 + 星右旗杆竖线），右侧竖排标题。
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_topic_cpc),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    BasicText(
                        text = verticalPartyTitle(title),
                        style = TextStyle(
                            fontFamily = InkFonts.composeTitleFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = PartySpecs.titleSize,
                            color = CardTokens.warmGold,
                        ),
                    )
                }
                // 副标题：12sp 石青（规格五次级标注口径同基座 text12 / stoneBlue）。
                BasicText(
                    text = subtitle,
                    style = TextStyle(
                        fontFamily = PartyFont,
                        fontSize = PartySpecs.subtitleSize,
                        color = CardTokens.stoneBlue,
                    ),
                )

                // 节点清单：有值逐条渲染；空态落待核文案，不留白、不画示例渡口 / 示例日期。
                val nodes = model.nodes
                if (nodes.isEmpty()) {
                    BasicText(
                        text = PartySpecs.pendingNodeText,
                        style = TextStyle(
                            fontFamily = PartyFont,
                            fontSize = PartySpecs.bodySize,
                            color = CardTokens.cloudGray,
                        ),
                    )
                } else {
                    nodes.forEach { node ->
                        PartyNodeRow(
                            node = node,
                            selected = node.id == selectedNodeId,
                            onClick = { onNodeClick(node) },
                        )
                    }
                }

                Spacer(Modifier.weight(1f))
                // 时间线示意：首端日期 —— Canvas 横线 —— 尾端日期（规格五「如 1818 ——— 1883」同构）。
                PartyTimelineRow(nodes = nodes)
            }
        }
    }
}

/**
 * 单节点行：渡次名 11sp 墨色；地点 / 日期 10sp 云灰；决策要点 11sp 墨色；
 * 已推演分支的节点追加「非史实 · 反事实推演」朱砂标签（既有 cinnabar token），史实条目不挂标签。
 */
@Composable
private fun PartyNodeRow(
    node: PartyCrossingNode,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = PartySpecs.cardGap / 2),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = node.name,
                style = TextStyle(
                    fontFamily = PartyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = PartySpecs.bodySize,
                    // 选中行名取朱砂强调（既有 cinnabar token）；未选中落墨色。
                    color = if (selected) CardTokens.cinnabar else CardTokens.ink,
                ),
            )
            branchTagOf(node)?.let { tag ->
                BasicText(
                    text = " · $tag",
                    style = TextStyle(
                        fontFamily = PartyFont,
                        fontSize = PartySpecs.auxSize,
                        color = CardTokens.cinnabar,
                    ),
                )
            }
        }
        node.placeText?.takeIf { it.isNotBlank() }?.let { place ->
            BasicText(
                text = place,
                style = TextStyle(
                    fontFamily = PartyFont,
                    fontSize = PartySpecs.auxSize,
                    color = CardTokens.cloudGray,
                ),
            )
        }
        node.decisionPoint?.takeIf { it.isNotBlank() }?.let { point ->
            BasicText(
                text = point,
                style = TextStyle(
                    fontFamily = PartyFont,
                    fontSize = PartySpecs.bodySize,
                    color = CardTokens.ink,
                ),
            )
        }
    }
}

/**
 * 时间线示意行：左端日期 —— Canvas 横线 —— 右端日期。横线自绘，便于两端对齐日期基线；
 * 颜色随党史卡边框走朱砂，[PartySpecs.timelineLineAlpha] 透明度避免抢标题。日期缺源落待核文案。
 */
@Composable
private fun PartyTimelineRow(nodes: List<PartyCrossingNode>) {
    val (startText, endText) = partyTimelineSpan(nodes)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = startText,
            style = TextStyle(
                fontFamily = PartyFont,
                fontSize = PartySpecs.auxSize,
                color = CardTokens.cloudGray,
            ),
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = PartySpecs.cardGap / 2)
                .height(1.dp),
        ) {
            drawLine(
                color = CardTokens.cinnabar.copy(alpha = PartySpecs.timelineLineAlpha),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1.dp.toPx(),
            )
        }
        BasicText(
            text = endText,
            style = TextStyle(
                fontFamily = PartyFont,
                fontSize = PartySpecs.auxSize,
                color = CardTokens.cloudGray,
            ),
        )
    }
}

/**
 * 竖排标题：逐字以换行连接；超过 [PartySpecs.titleMaxChars] 字截断前五字加省略号。
 * 纯 JVM 函数，无 Compose 依赖，单测直调。
 */
internal fun verticalPartyTitle(title: String): String {
    val chars = title.trim().toCharArray()
    return if (chars.size <= PartySpecs.titleMaxChars) {
        chars.joinToString("\n")
    } else {
        chars.take(PartySpecs.titleMaxChars - 1).joinToString("\n") + "\n…"
    }
}

/**
 * 分支标签：节点已挂反事实分支结论时返回「非史实 · 反事实推演」；未推演返回 null。
 * 纯 JVM 函数；标签文案单源在 [PartySpecs.nonFactualTag]。
 */
internal fun branchTagOf(node: PartyCrossingNode): String? =
    if (node.hasCounterfactualBranch) PartySpecs.nonFactualTag else null

/**
 * API 31+ 层模糊磨砂（Compose [BlurEffect]）；旧版 / 低端机不挂模糊层，由深墨 15% 半透明底兜底，
 * 不拿纯透明冒充毛玻璃。模糊半径取 [PartySpecs.frostBlurRadius]，口径同发现页其他磨砂卡。
 */
private fun Modifier.partyFrostBlur(): Modifier = this.then(
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.graphicsLayer {
            val radius = PartySpecs.frostBlurRadius.toPx()
            renderEffect = BlurEffect(
                radiusX = radius,
                radiusY = radius,
                edgeTreatment = TileMode.Clamp,
            )
        }
    } else {
        Modifier
    },
)
