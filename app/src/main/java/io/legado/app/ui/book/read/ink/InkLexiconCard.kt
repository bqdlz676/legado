package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ToolTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * X67 查典释义卡 / 引文出处行：阅读页气泡半屏与发现页字典面板共用本套呈现，
 * 两侧只调 [InkLexiconBridge]，不复制词表、不另立排版口径。
 *
 * 视觉口径对齐气泡：绢帛磨砂底、暖金分隔、墨色正文、次级灰注；不套 MaterialTheme。
 */

/**
 * 查典结果面板：可选搜索框（发现页字典页用）+ 释义卡。
 *
 * @param initialQuery 固定查询词（阅读页气泡场景）；[showSearch] 为 true 时可改查。
 * @param onSupplement 未收录时「去数据馆补齐」回调；由宿主接 [PackMissingHints] 数据馆事件。
 */
@Composable
internal fun LexiconLookupPanel(
    initialQuery: String,
    onSupplement: () -> Unit,
    modifier: Modifier = Modifier,
    showSearch: Boolean = false,
) {
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var outcome by remember(query) { mutableStateOf<LexiconOutcome?>(null) }
    // X95：查典卡文字 / 次阶随当前预设色板，不另立第二套色值。
    val palette = LocalD20Palette.current

    LaunchedEffect(query) {
        outcome = if (query.isBlank()) {
            null
        } else {
            withContext(Dispatchers.Default) {
                runCatching { InkLexiconBridge.lookup(query) }.getOrNull()
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showSearch) {
            ToolTextField(
                label = "查字词典",
                value = query,
                onChange = { query = it.trim() },
                placeholder = "输入字 / 词 / 典故",
            )
        }
        when (val current = outcome) {
            null -> if (query.isBlank()) {
                BasicText(
                    text = "输入字 / 词 / 典故后查询；未收录条目可去数据馆补齐。",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 12.sp,
                        color = palette.muted,
                        lineHeight = 18.sp,
                    ),
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                BasicText(
                    text = "正在查典…",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 13.sp,
                        color = palette.muted,
                    ),
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            else -> LexiconResultCard(outcome = current, onSupplement = onSupplement)
        }
    }
}

/** 释义卡：命中出词头 / 义项 / 训释 / 出处；未收录出原因清单 + 数据馆补齐入口。 */
@Composable
internal fun LexiconResultCard(
    outcome: LexiconOutcome,
    onSupplement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when (outcome) {
            is LexiconOutcome.Found -> FoundBody(outcome.entry)
            is LexiconOutcome.NotFound -> NotFoundBody(outcome.token, outcome.reasons, onSupplement)
        }
    }
}

@Composable
private fun FoundBody(entry: LexiconEntry) {
    val palette = LocalD20Palette.current
    // 标题行：词头加粗墨色，右侧类型标签（字 / 词 / 典故 / 典章 / 类书）。
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        BasicText(
            text = entry.word,
            style = TextStyle(
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                color = palette.ink,
            ),
            modifier = Modifier.weight(1f),
        )
        BasicText(
            text = entry.kind,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 10.sp,
                color = palette.gold,
            ),
        )
    }

    if (!entry.phonetic.isNullOrBlank()) {
        BasicText(
            text = entry.phonetic.trim(),
            style = TextStyle(
                fontFamily = InkFonts.composeSansFamily,
                fontSize = 10.sp,
                color = palette.muted,
            ),
        )
    }

    entry.senses.forEach { sense ->
        BasicText(
            text = sense,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
                color = palette.muted,
                lineHeight = 19.sp,
            ),
        )
    }

    val detailLines = entry.detail.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    if (detailLines.isNotEmpty()) {
        detailLines.drop(entry.senses.size.coerceAtMost(detailLines.size)).forEach { line ->
            BasicText(
                text = line,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 12.sp,
                    color = palette.muted,
                    lineHeight = 18.sp,
                ),
            )
        }
    }

    // 出典锚：书名 + 行号；内核未给出处时整行隐藏，不占位不猜。
    val anchor = buildList {
        entry.book?.let { add(it) }
        entry.line?.let { add("第 $it 行") }
    }
    if (anchor.isNotEmpty()) {
        BasicText(
            text = "出典 · ${anchor.joinToString(" · ")}",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 10.sp,
                color = palette.muted,
            ),
        )
    }

    if (entry.source.isNotBlank()) {
        BasicText(
            text = "出处 · ${entry.source}",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 10.sp,
                color = palette.muted,
            ),
        )
    }
}

@Composable
private fun NotFoundBody(
    token: String,
    reasons: List<String>,
    onSupplement: () -> Unit,
) {
    val palette = LocalD20Palette.current
    BasicText(
        text = "未收录「$token」",
        style = TextStyle(
            fontFamily = InkFonts.composeTitleFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = palette.ink,
        ),
    )
    reasons.forEach { reason ->
        BasicText(
            text = "· $reason",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 11.sp,
                color = palette.muted,
                lineHeight = 16.sp,
            ),
        )
    }
    Row(modifier = Modifier.padding(top = 4.dp)) {
        ActionTextButton(label = "去数据馆补齐", onClick = onSupplement)
    }
}

/** 引文出处行：已定位才渲染；不可考时不出任何硬标文字（无出处不硬标）。 */
@Composable
internal fun QuoteAttributionRow(outcome: QuoteOutcome, modifier: Modifier = Modifier) {
    val palette = LocalD20Palette.current
    when (outcome) {
        is QuoteOutcome.Located -> {
            val a = outcome.attribution
            val parts = buildList {
                add("《${a.bookTitle}》")
                if (a.volume.isNotBlank()) add(a.volume)
                if (a.chapterLabel.isNotBlank()) add(a.chapterLabel)
                if (a.chapterTitle.isNotBlank()) add(a.chapterTitle)
            }
            BasicText(
                text = "出处 · ${parts.joinToString(" · ")}",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 10.sp,
                    color = palette.muted,
                ),
                modifier = modifier,
            )
        }
        is QuoteOutcome.Unattributed -> Unit
    }
}

@Composable
private fun ActionTextButton(label: String, onClick: () -> Unit) {
    val palette = LocalD20Palette.current
    InkIconButton(onClick = onClick) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
                color = palette.gold,
            ),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}
