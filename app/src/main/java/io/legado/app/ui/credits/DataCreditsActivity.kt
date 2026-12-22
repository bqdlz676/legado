package io.legado.app.ui.credits

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClickLabel
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import io.legado.app.help.credits.DataCreditEntry
import io.legado.app.help.credits.DataCredits
import io.legado.app.help.license.CreditsLedger
import io.legado.app.help.license.LicenseEntry
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.ToolPageScaffold

/**
 * 数据来源出处汇总页宿主（规格 §七「数据来源页」：每一项数据的出处）。
 *
 * 参考 [io.legado.app.ui.about.AboutInkActivity] 的 Compose 壳写法，但不改动关于页内容；
 * 既有五域出处行读 [DataCredits]，星表 / 地图 / 注音语料三域许可读 [CreditsLedger]；
 * 带外链的署名行经 [LocalUriHandler] 可点（KNOW-LICENSE-01），自有 / 公版无外链行保持静态。
 * 缺出处域由模型层落待补兜底行，页面无空白态。颜色复用 ComponentTokens，间距字号收口 DataCreditsTokens。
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
    val uriHandler = LocalUriHandler.current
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
            CreditsLedger.entries.forEach { entry -> LedgerCard(entry, uriHandler) }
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

/**
 * 许可台账卡片（星表 / 地图 / 注音语料）。
 *
 * 可点口径：[CreditsLedger.linkFor] 给出外链时，来源行与许可行整行可点，经 [uriHandler]
 * 打开署名 / 许可页，带 [Role.Button] 语义与 onClickLabel 供读屏识别；无外链（自有 / 公版）
 * 行保持静态，不挂点击热区。
 */
@Composable
private fun LedgerCard(entry: LicenseEntry, uriHandler: UriHandler) {
    val link = CreditsLedger.linkFor(entry)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(DataCreditsTokens.cardPadding),
        verticalArrangement = Arrangement.spacedBy(DataCreditsTokens.rowGap),
    ) {
        BasicText(
            text = entry.domain.displayName,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = DataCreditsTokens.assetSize,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        if (link != null) {
            BasicText(
                text = entry.sourceName,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = DataCreditsTokens.sourceSize,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .semantics {
                        role = Role.Button
                        onClickLabel = "打开 ${entry.sourceName} 来源页"
                    }
                    .clickable { uriHandler.openUri(link.url) },
            )
            BasicText(
                text = entry.licenseName,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = DataCreditsTokens.noteSize,
                ),
                modifier = Modifier
                    .semantics {
                        role = Role.Button
                        onClickLabel = "打开 ${entry.licenseName} 许可页"
                    }
                    .clickable { uriHandler.openUri(link.url) },
            )
        } else {
            BasicText(
                text = entry.sourceName,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = DataCreditsTokens.sourceSize,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            BasicText(
                text = entry.licenseName,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = DataCreditsTokens.noteSize,
                ),
            )
        }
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
