package io.legado.app.ui.main.battle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.frostGlass

/**
 * 战役面板共享视觉口径（ui/main/battle 内部复用，不外泄组件库私有件）。
 *
 * 色值只取 [EasternTokens]：绢帛底 / 正文墨 / 暖金 / 次阶墨及派生层次；磨砂走组件库
 * [frostGlass]（绢帛半透底 + 层模糊 + 暖金描边由 [battlePanelGlass] 收口）。屏内不裸写 hex。
 * 外围 UI 全部自绘：不引 material / material3 主题，文本用 foundation [BasicText]。
 */

/** 面板磨砂修饰：圆角裁剪 + 层模糊 + 暖金 1dp 描边，半径档取组件库统一 12dp。 */
// frostGlass 内部读 LocalSkin（CompositionLocal），修饰工厂因此必须是 @Composable；调用点都在战役面板的组合期内。
@Composable
fun Modifier.battlePanelGlass(shape: Shape): Modifier = this
    .frostGlass(shape = shape)
    .border(1.dp, EasternTokens.goldStroke, shape)

/** 底层沙盘背景：绢帛底保底（WebView 透明 / 未加载时不露白）。 */
fun Modifier.androidViewBackground(): Modifier = this.background(EasternTokens.paper)

/** 底部面板纵向滚动状态；单列滚动，不做嵌套横滚。 */
@Composable
fun rememberPanelScrollState() = rememberScrollState()

/** 面板圆角档：转发组件库 sheet 半径，避免屏内私写 dp。 */
val battlePanelShape: RoundedCornerShape
    get() = RoundedCornerShape(ComponentTokens.sheetRadius)

/** 块标题：暖金 13sp 半粗，面板内分段标题统一口径。 */
@Composable
fun BattleSectionTitle(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        BasicText(
            text = text,
            style = TextStyle(
                color = EasternTokens.gold,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

/** 正文行：墨色 12.5sp，块内主要结论 / 数值行。 */
@Composable
fun BattleBodyLine(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = EasternTokens.ink,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(color = color, fontSize = 12.5f.sp),
    )
}

/** 备注行：次阶墨 12sp，依据 / 出处 / 兜底说明。 */
@Composable
fun BattleNoteLine(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(color = EasternTokens.muted, fontSize = 12.sp),
    )
}

/** 概览头块：首行为战役元数据标题，其余行为对阵 / 战报备注。 */
@Composable
fun BattleHeaderBlock(headerText: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .battlePanelGlass(battlePanelShape),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val lines = headerText.split('\n').filter { it.isNotBlank() }
        lines.forEachIndexed { index, line ->
            if (index == 0) {
                BattleBodyLine(text = line, color = EasternTokens.ink)
            } else {
                BattleNoteLine(text = line)
            }
        }
    }
}

/** 一位小数口径：兵力 / 折损 / 补给 / 里程统一格式，空值落占位串。 */
fun fmt1(value: Double?): String = value?.let { "%.1f".format(it) } ?: "—"

/** 两位小数口径：天候路况系数 / 补给盈缺系数。 */
fun fmt2(value: Double?): String = value?.let { "%.2f".format(it) } ?: "—"
