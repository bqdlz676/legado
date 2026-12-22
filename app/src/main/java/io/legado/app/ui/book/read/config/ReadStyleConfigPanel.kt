package io.legado.app.ui.book.read.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReadTipConfig
import io.legado.app.ui.book.read.InkStyleSlider
import kotlin.math.roundToInt

/**
 * 新壳阅读样式配置面板（Compose 承接件）。
 *
 * 承接旧版 ReadStyleDialog / TipConfigDialog 上的四条滑杆：正文行距、标题行距、标题数字
 * 间距、提示字号。滑杆进度与配置数值之间的换算全部收口在 [ReadStyleSliders] 纯函数层，
 * 本面板只负责：初值读取、滑杆草稿态、回写 [ReadBookConfig] / [ReadTipConfig]、显示文案。
 *
 * 边界：进度越界由换算函数两端夹紧；非有限 / 空值不在本面板猜测，沿用配置层默认值。
 * 面板不持 Activity / View 引用，状态随 Composition 记住；外部配置改动不主动回灌草稿进度。
 */
@Composable
fun ReadStyleConfigPanel(
    // 样式变更回调：每条滑杆回写配置后触发，宿主走壳内既有样式变更/重组路径刷新正文。
    onStyleChanged: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    // 正文行距：数值 [-10, 40] ↔ 进度 [0, 50]，显示倍率文案。
    var lineSpacingProgress by remember {
        mutableIntStateOf(lineSpacingToProgress(ReadBookConfig.lineSpacingExtra))
    }
    // 标题行距：数值 [-20, 30] ↔ 进度 [0, 50]，显示倍率文案。
    var titleLineSpacingProgress by remember {
        mutableIntStateOf(titleLineSpacingToProgress(ReadBookConfig.titleLineSpacingExtra))
    }
    // 标题数字间距：数值 [-50, 100] ↔ 进度 [0, 150]，显示整数间距。
    var titleNumberSpacingProgress by remember {
        mutableIntStateOf(titleNumberSpacingToProgress(ReadBookConfig.titleNumberSpacing))
    }
    // 提示字号：数值 [5, 50] ↔ 进度 [0, 45]，显示整数 sp。
    var tipTextSizeProgress by remember {
        mutableIntStateOf(tipTextSizeToProgress(ReadTipConfig.tipTextSize))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        InkStyleSlider(
            label = context.getString(R.string.line_size),
            value = lineSpacingProgress.toFloat(),
            min = 0f,
            max = 50f,
            valueText = lineSpacingDisplayValue(lineSpacingProgress),
            onValueChange = { fraction ->
                val progress = fraction.roundToInt()
                lineSpacingProgress = progress
                ReadBookConfig.lineSpacingExtra = lineSpacingFromProgress(progress)
                onStyleChanged()
            },
        )

        InkStyleSlider(
            label = context.getString(R.string.title_line_spacing),
            value = titleLineSpacingProgress.toFloat(),
            min = 0f,
            max = 50f,
            valueText = titleLineSpacingDisplayValue(titleLineSpacingProgress),
            onValueChange = { fraction ->
                val progress = fraction.roundToInt()
                titleLineSpacingProgress = progress
                ReadBookConfig.titleLineSpacingExtra = titleLineSpacingFromProgress(progress)
                onStyleChanged()
            },
        )

        InkStyleSlider(
            label = context.getString(R.string.title_number_spacing),
            value = titleNumberSpacingProgress.toFloat(),
            min = 0f,
            max = 150f,
            valueText = titleNumberSpacingFromProgress(titleNumberSpacingProgress).toString(),
            onValueChange = { fraction ->
                val progress = fraction.roundToInt()
                titleNumberSpacingProgress = progress
                ReadBookConfig.titleNumberSpacing = titleNumberSpacingFromProgress(progress)
                onStyleChanged()
            },
        )

        // F-2：本滑杆回写 ReadTipConfig.tipTextSize（页眉 / 页脚 / 页码等提示文字字号），
        // 标签必须与被控项一致；不沿用正文「字号」串，避免用户误以为在调正文字号。
        InkStyleSlider(
            label = context.getString(R.string.tip_text_size),
            value = tipTextSizeProgress.toFloat(),
            min = 0f,
            max = 45f,
            valueText = tipTextSizeFromProgress(tipTextSizeProgress).toString(),
            onValueChange = { fraction ->
                val progress = fraction.roundToInt()
                tipTextSizeProgress = progress
                ReadTipConfig.tipTextSize = tipTextSizeFromProgress(progress)
                onStyleChanged()
            },
        )
    }
}
