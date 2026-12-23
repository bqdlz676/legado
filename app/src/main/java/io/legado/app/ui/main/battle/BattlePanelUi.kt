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
import io.legado.app.ui.components.frostGlass
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 战役面板共享视觉口径（ui/main/battle 内部复用，不外泄组件库私有件）。
 *
 * 色值只取 [LocalSkin.current.palette]：纸底 / 正文墨 / 描金 / 次阶墨及派生层次；磨砂走组件库
 * [frostGlass]（浮起纸底 + 层模糊 + 描金描边由 [battlePanelGlass] 收口）。屏内不裸写 hex。
 * 外围 UI 全部自绘：不引 material / material3 主题，文本用 foundation [BasicText]。
 */

/** 面板磨砂修饰：圆角裁剪 + 层模糊 + 描金 1dp 描边，圆角档取组件库统一 sheet 半径。 */
// frostGlass 内部读 LocalSkin（CompositionLocal），修饰工厂因此必须是 @Composable；调用点都在战役面板的组合期内。
@Composable
fun Modifier.battlePanelGlass(shape: Shape): Modifier {
    // 皮肤色板组合期读一次：描边金走浅金槽 gold1；线宽收口组件库 borderWidth（1dp），屏内不私写 dp。
    val palette = LocalSkin.current.palette
    return this
        .frostGlass(shape = shape)
        .border(ComponentTokens.borderWidth, Color(palette.gold1), shape)
}

/** 底层沙盘背景：纸底保底（WebView 透明 / 未加载时不露白）。 */
// 读 LocalSkin 必须在组合期，故修饰工厂补 @Composable；已核调用点均在战役面板组合期内（见回执清单）。
@Composable
fun Modifier.androidViewBackground(): Modifier {
    val palette = LocalSkin.current.palette
    return this.background(Color(palette.paperBase))
}

/** 底部面板纵向滚动状态；单列滚动，不做嵌套横滚。 */
@Composable
fun rememberPanelScrollState() = rememberScrollState()

/** 面板圆角档：转发组件库 sheet 半径，避免屏内私写 dp。 */
// 只取静态尺寸 token（ComponentPalette 常量），不读 LocalSkin，故无需标 @Composable。
val battlePanelShape: RoundedCornerShape
    get() = RoundedCornerShape(ComponentTokens.sheetRadius)

/** 块标题：描金 13sp 半粗，面板内分段标题统一口径。 */
@Composable
fun BattleSectionTitle(text: String, modifier: Modifier = Modifier) {
    val palette = LocalSkin.current.palette
    Box(modifier = modifier) {
        BasicText(
            text = text,
            style = TextStyle(
                // 标题前景走描金基准槽 gold2；浅金槽 gold1 留给描边，不混槽。
                color = Color(palette.gold2),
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
    color: Color = Color.Unspecified,
) {
    val palette = LocalSkin.current.palette
    // 默认色落正文墨槽 textPrimary；外部显式传色（如描金槽）时原样采用，不被默认值覆盖。
    val textColor = if (color == Color.Unspecified) Color(palette.textPrimary) else color
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(color = textColor, fontSize = 12.5f.sp),
    )
}

/** 备注行：可读三级墨 12sp，依据 / 出处 / 兜底说明。 */
@Composable
fun BattleNoteLine(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text = text,
        modifier = modifier,
        // 12sp 辅助说明切可读三级档：主三级灰褐在纸底 / 绢帛面对比不达 3.0，浅底小字不沿用（G-2）。
        style = TextStyle(color = ComponentTokens.textTertiaryReadable, fontSize = 12.sp),
    )
}

/** 两级指标行：主行结论（正文墨）+ 次行依据（可读三级）；长指标不在一行拼排（G-6）。 */
@Composable
fun BattleMetricRow(main: String, sub: String?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        BattleBodyLine(main)
        if (!sub.isNullOrBlank()) BattleNoteLine(sub)
    }
}

/** 概览头块：首行为战役元数据标题，其余行为对阵 / 战报备注。 */
@Composable
fun BattleHeaderBlock(headerText: String, modifier: Modifier = Modifier) {
    val palette = LocalSkin.current.palette
    Column(
        modifier = modifier
            .fillMaxWidth()
            .battlePanelGlass(battlePanelShape),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val lines = headerText.split('\n').filter { it.isNotBlank() }
        lines.forEachIndexed { index, line ->
            if (index == 0) {
                BattleBodyLine(text = line, color = Color(palette.textPrimary))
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
