package io.legado.app.ui.credits

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import io.legado.app.help.credits.DataCreditEntry
import io.legado.app.help.credits.DataCredits
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.ToolPageScaffold

/**
 * 数据来源出处汇总页宿主（规格 §七「数据来源页」：每一项数据的出处）。
 *
 * 参考 [io.legado.app.ui.about.AboutInkActivity] 的 Compose 壳写法，但不改动关于页内容；
 * 条目只读 [DataCredits] 装配，五域逐条登记来源 / 许可口径 / 本地资产锚点；缺出处域由模型层
 * 落待补兜底行，页面无空白态。颜色复用 ComponentTokens，间距字号收口 DataCreditsTokens。
 */
class DataCreditsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DataCreditsScreen(onBack = { finish() }) }
    }
}

/** 汇总页内容列：顶栏复用 ToolPageScaffold，条目卡片纵向滚动排布。 */
@Composable
private fun DataCreditsScreen(onBack: () -> Unit) {
    ToolPageScaffold(title = "数据来源", onBack = onBack) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = DataCreditsTokens.pagePadding,
                    vertical = ComponentTokens.spaceMd,
                ),
            verticalArrangement = Arrangement.spacedBy(DataCreditsTokens.cardGap),
        ) {
            DataCredits.entries.forEach { entry -> CreditCard(entry) }
        }
    }
}

/** 单域出处卡片：域别名 → 来源名 → 许可口径 → 资产锚点 → 补充注记。 */
@Composable
private fun CreditCard(entry: DataCreditEntry) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(DataCreditsTokens.cardPadding),
        verticalArrangement = Arrangement.spacedBy(DataCreditsTokens.rowGap),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(DataCreditsTokens.titleGap)) {
            BasicText(
                text = entry.domain.displayName,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = DataCreditsTokens.assetSize,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            BasicText(
                text = entry.sourceName,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = DataCreditsTokens.sourceSize,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
        BasicText(
            text = entry.licenseNote,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = DataCreditsTokens.noteSize,
            ),
        )
        BasicText(
            text = entry.assetPath,
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = DataCreditsTokens.assetSize,
            ),
        )
        if (entry.note.isNotBlank()) {
            BasicText(
                text = entry.note,
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = DataCreditsTokens.noteSize,
                ),
            )
        }
    }
}
