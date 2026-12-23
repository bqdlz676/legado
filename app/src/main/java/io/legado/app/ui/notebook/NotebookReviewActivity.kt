package io.legado.app.ui.notebook

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import io.legado.app.help.bubble.NotebookStore
import io.legado.app.help.dict.ChineseDict
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.main.search.SearchHighlight

/**
 * 生字本复习列表页（规格 原文-04 §1「UI」）。
 *
 * 〔展示口径〕竖排列表：每行 字（墨色 18sp）+ 拼音（石青 10sp）+ 出处（云灰 12sp，
 * 命中字朱砂高亮）；点行弹半屏 Sheet 显示字义 / 说文 / 用例；底部「已掌握」「再看一次」
 * 回写 [NotebookStore] 后刷新列表。
 *
 * 〔边界兜底〕
 * - 字库查不到拼音 / 释义：对应行留空或落兜底文案，不猜义、不编说文；
 * - 出处句基线未落库（生字本条目只存书名 / 篇名），出处行回落「《书名》篇名」；
 * - 读库 / 字典任何异常 runCatching 收口，空列表显空态，不崩、不留白屏。
 */
class NotebookReviewActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NotebookReviewScreen(onBack = { finish() })
        }
    }
}

/** 字号 / 间距档位：规格行内字号（18 / 10 / 12sp）收口为本件常量，不内联散写。 */
private val CharTextSize = 18.sp
private val PinyinTextSize = 10.sp
private val SourceTextSize = 12.sp
private val DetailLineHeight = 20.sp

@Composable
private fun NotebookReviewScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var entries by remember { mutableStateOf<List<NotebookStore.Entry>>(emptyList()) }

    fun reload() {
        entries = runCatching { NotebookStore.list(context) }.getOrDefault(emptyList())
    }

    LaunchedEffect(Unit) { reload() }

    val due = NotebookStore.dueEntries(entries)
    var selected by remember { mutableStateOf<NotebookStore.Entry?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage),
    ) {
        // 顶栏：返回 + 标题 + 待复习计数。
        Row(
            Modifier
                .fillMaxWidth()
                .padding(ComponentTokens.spaceXl, ComponentTokens.spaceLg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "←",
                style = androidx.compose.ui.text.TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = CharTextSize,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .padding(end = ComponentTokens.spaceMd)
                    .pointerInput(Unit) {
                        detectTapGestures { onBack() }
                    },
            )
            BasicText(
                text = "生字本 · 待复习",
                style = androidx.compose.ui.text.TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = CardTokens.text14,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.weight(1f))
            BasicText(
                text = "${due.size} 字",
                style = androidx.compose.ui.text.TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = CardTokens.text10,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }

        if (due.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BasicText(
                    text = "暂无待复习字",
                    style = androidx.compose.ui.text.TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = CardTokens.text14,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = ComponentTokens.spaceXl,
                    vertical = ComponentTokens.spaceMd,
                ),
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
            ) {
                items(due, key = { "${it.token}·${it.bookName}" }) { entry ->
                    ReviewRow(entry = entry, onClick = { selected = entry })
                }
            }
        }
    }

    selected?.let { entry ->
        InkHalfSheet(
            visible = true,
            onDismiss = { selected = null },
            title = entry.token,
            content = {
                ReviewDetailSheet(
                    entry = entry,
                    onMastered = {
                        runCatching { NotebookStore.markMastered(context, entry) }
                        selected = null
                        reload()
                    },
                    onReviewAgain = {
                        runCatching { NotebookStore.reviewOnce(context, entry) }
                        selected = null
                        reload()
                    },
                )
            },
        )
    }
}

/** 单行：字 + 拼音 + 出处；整行可点。 */
@Composable
private fun ReviewRow(entry: NotebookStore.Entry, onClick: () -> Unit) {
    val pinyin = remember(entry.token) {
        runCatching { ChineseDict.getChar(entry.token)?.pinyin }.getOrNull().orEmpty()
    }
    val source = remember(entry.token, entry.bookName, entry.chapterTitle) {
        sourceAnnotated(entry)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CardTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(ComponentTokens.spaceMd)
            .pointerInput("${entry.token}·${entry.bookName}") {
                detectTapGestures { onClick() }
            },
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            BasicText(
                text = entry.token,
                style = androidx.compose.ui.text.TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = CharTextSize,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            if (pinyin.isNotBlank()) {
                Spacer(Modifier.width(ComponentTokens.spaceSm))
                BasicText(
                    text = pinyin,
                    style = androidx.compose.ui.text.TextStyle(
                        color = ComponentTokens.stoneBlue,
                        fontSize = PinyinTextSize,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
        if (source.isNotEmpty()) {
            Spacer(Modifier.height(ComponentTokens.spaceXs))
            BasicText(
                text = source,
                style = androidx.compose.ui.text.TextStyle(
                    fontSize = SourceTextSize,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

/** 半屏 Sheet：字义 / 说文 / 用例 + 两个回写按钮。 */
@Composable
private fun ReviewDetailSheet(
    entry: NotebookStore.Entry,
    onMastered: () -> Unit,
    onReviewAgain: () -> Unit,
) {
    val detail = remember(entry.token) { dictDetail(entry.token) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(
                horizontal = ComponentTokens.spaceXl,
                vertical = ComponentTokens.spaceMd,
            ),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
    ) {
        BasicText(
            text = detail,
            style = androidx.compose.ui.text.TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = SourceTextSize,
                lineHeight = DetailLineHeight,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            InkButton(
                text = "再看一次",
                onClick = onReviewAgain,
                variant = InkButtonVariant.SECONDARY,
            )
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            InkButton(
                text = "已掌握",
                onClick = onMastered,
                variant = InkButtonVariant.PRIMARY,
            )
        }
    }
}

/** 出处注解串：云灰底，命中字朱砂；书名 / 篇名皆空时返回空串（行内不渲染出处行）。 */
private fun sourceAnnotated(entry: NotebookStore.Entry): AnnotatedString {
    val book = entry.bookName.trim()
    val chapter = entry.chapterTitle.trim()
    val text = when {
        book.isNotBlank() && chapter.isNotBlank() -> "《$book》$chapter"
        book.isNotBlank() -> "《$book》"
        chapter.isNotBlank() -> chapter
        else -> return AnnotatedString("")
    }
    return buildAnnotatedString {
        SearchHighlight.split(text, entry.token).forEach { seg ->
            val color = if (seg.highlighted) {
                ComponentTokens.textAccent
            } else {
                ComponentTokens.textTertiary
            }
            withStyle(SpanStyle(color = color)) { append(seg.text) }
        }
    }
}

/** 字义 / 说文 / 用例汇总；字库无载时落兜底文案，不猜义、不编说文。 */
private fun dictDetail(token: String): String {
    val entry = runCatching { ChineseDict.getChar(token) }.getOrNull()
    val shuowen = runCatching { ChineseDict.getShuowen(token) }.getOrNull()
    val usage = runCatching { ChineseDict.getUsage(token) }.getOrNull().orEmpty()
    val senses = entry?.senses.orEmpty()

    val parts = ArrayList<String>(3)
    if (senses.isNotEmpty()) {
        parts += "【义项】\n" + senses.joinToString("\n")
    }
    if (!shuowen.isNullOrBlank()) {
        parts += "【说文】$shuowen"
    }
    if (usage.isNotEmpty()) {
        parts += "【用例】\n" + usage.joinToString("\n")
    }
    if (parts.isEmpty()) {
        parts += "字库未收释义，仅存字头。"
    }
    return parts.joinToString("\n\n")
}
