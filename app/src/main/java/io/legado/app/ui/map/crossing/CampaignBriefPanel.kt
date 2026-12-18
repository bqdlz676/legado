package io.legado.app.ui.map.crossing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.map.crossing.engine.CampaignBrief
import io.legado.app.ui.map.crossing.model.CampaignDefinition
import io.legado.app.ui.map.crossing.shell.CrossingTokens

/**
 * 开局简报面板（GOTY-36「开局前信息可读」）：只读展示 [CampaignBrief] 从静态战役定义投影出的
 * 一屏简报——标题 / 年代 / 背景 / 双方阵营与初始兵力 / 胜利条件条目 / 焦点地形天候 / 回合上限。
 *
 * 为什么放 crossing 根包而不是 shell：本组件只消费 engine 层纯投影与 model 层不可变数据，
 * 不持有控制器、不回写快照；与 [CrossingShell] 的主壳平级，供开场前或战役详情页嵌入。
 *
 * 缺项口径（与投影层对齐，不编数据）：投影标量为 null 时对应整段留白；阵营 / 胜利条件等
 * 集合为空时给一条克制占位说明；投影 [CampaignBrief.CampaignBriefResult.missing] 逐条列出
 * 基线定义里缺失的条目名，壳层如实展示，不补默认数字、不臆造文案。
 *
 * 空态兜底：入参定义为 null 或投影结果为 null 时渲染占位卡片，不崩、不留白屏。
 */

/** 入口一：传入战役定义，内部经 [CampaignBrief.brief] 纯投影后展示。 */
@Composable
fun CampaignBriefPanel(
    def: CampaignDefinition?,
    modifier: Modifier = Modifier,
) {
    // 投影是纯函数：定义不变就复用上一次结果，避免每次重组重算列表合计。
    val brief = remember(def) { def?.let { CampaignBrief.brief(it) } }
    CampaignBriefPanel(brief = brief, modifier = modifier)
}

/** 入口二：直接传入投影结果，供已有投影实例（回放 / 分支对比）复用，不再二次投影。 */
@Composable
fun CampaignBriefPanel(
    brief: CampaignBrief.CampaignBriefResult?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.6f))
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (brief == null) {
            BriefPlaceholder()
            return
        }

        // 页眉：标题（缺项时给克制占位）+ 年代；年代缺失则整段省略。
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = brief.title ?: "战役简报",
                style = TextStyle(
                    color = Color(CrossingTokens.textPrimary),
                    fontSize = 18.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            brief.era?.let { era ->
                Spacer(Modifier.width(10.dp))
                BasicText(
                    text = era,
                    style = TextStyle(
                        color = Color(CrossingTokens.textSecondary),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
            }
        }

        // 背景综述：空串 / null 由投影置空，这里省略不展示。
        brief.context?.let { context ->
            BasicText(
                text = context,
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }

        // 阵营与初始兵力：投影保留挂在未声明 sideId 上的孤军，name 缺失时按 sideId 兜底。
        if (brief.sides.isEmpty()) {
            BasicText(
                text = "阵营信息缺失",
                style = TextStyle(
                    color = Color(CrossingTokens.textTertiary),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        } else {
            brief.sides.forEach { side -> BriefSideRow(side) }
        }

        // 胜利条件：主条目取投影已拼好的可读文案；子条件只列一层，避免递归膨胀一屏。
        brief.victory?.let { victory ->
            BriefSectionLabel("胜利条件")
            BasicText(
                text = victory.text,
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            victory.sub.forEach { sub ->
                BasicText(
                    text = "· ${sub.text}",
                    style = TextStyle(
                        color = Color(CrossingTokens.textTertiary),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
            }
        }

        // 地形态势：焦点范围 / 天候由投影置 null 时省略；山脊河流计数为 0 基数值，常态展示。
        BriefSectionLabel("地形态势")
        brief.terrain.focusLabel?.let { focus ->
            BriefMetaLine(focus)
        }
        BriefMetaLine("山脊 ${brief.terrain.ridgeCount}｜河流 ${brief.terrain.riverCount}")
        brief.terrain.weatherLabel?.let { weather ->
            BriefMetaLine(weather)
        }

        // 回合上限：投影仅在 duration ≥ 1 时给出，缺失则省略。
        brief.maxTurns?.let { maxTurns ->
            BasicText(
                text = "回合上限 $maxTurns",
                style = TextStyle(
                    color = Color(CrossingTokens.brandGold),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }

        // 缺项台账：如实列出投影未能补全的条目名，不补默认值、不掩盖缺失。
        if (brief.missing.isNotEmpty()) {
            BasicText(
                text = "缺项：${brief.missing.joinToString("、")}",
                style = TextStyle(
                    color = Color(CrossingTokens.textTertiary),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
    }
}

/** 单阵营行：名称兜底 sideId，右侧兵力合计与部队数；口径全部来自投影，不在面板内合计。 */
@Composable
private fun BriefSideRow(side: CampaignBrief.SideBrief) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            text = side.name ?: side.sideId,
            style = TextStyle(
                color = Color(CrossingTokens.textPrimary),
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        Spacer(Modifier.weight(1f))
        BasicText(
            text = "兵力 ${strengthLabel(side.initialStrength)}｜${side.armyCount} 支部队",
            style = TextStyle(
                color = Color(CrossingTokens.textTertiary),
                fontSize = 11.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

/** 区块小标题：暖铜色小字，与 CrossingShell 既有分区标注同一套 token，不另造色值。 */
@Composable
private fun BriefSectionLabel(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = Color(CrossingTokens.brandCopper),
            fontSize = 11.sp,
            fontFamily = FontFamily.Serif,
        ),
    )
}

/** 地形 / 天候元信息行：三级灰褐色，字号与基线辅助说明一致。 */
@Composable
private fun BriefMetaLine(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = Color(CrossingTokens.textTertiary),
            fontSize = 11.sp,
            fontFamily = FontFamily.Serif,
        ),
    )
}

/** 空态占位：定义或投影不可用时的兜底卡片文案，明示信息留白，不留白屏。 */
@Composable
private fun BriefPlaceholder() {
    BasicText(
        text = "战役简报暂缺",
        style = TextStyle(
            color = Color(CrossingTokens.textSecondary),
            fontSize = 13.sp,
            fontFamily = FontFamily.Serif,
        ),
    )
    BasicText(
        text = "战役定义数据不可用，开局信息留白",
        style = TextStyle(
            color = Color(CrossingTokens.textTertiary),
            fontSize = 11.sp,
            fontFamily = FontFamily.Serif,
        ),
    )
}

/**
 * 兵力保留一位小数：与 CrossingShell 既有 round1 口径一致（乘 10 取整再除 10），
 * 面板不另造一套取整规则；Double 直出字符串，避免四舍五入口径分叉。
 */
private fun strengthLabel(raw: Double): String {
    val rounded = (raw * 10).toInt() / 10.0
    return rounded.toString()
}
