package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState

/**
 * 全书搜索面板（对账 S02）。
 *
 * 检索入口复用外部 `SearchContentActivity`（[onLaunch] 交宿主启动器）；回传命中清单由
 * [state] 承接，本面板按章分组列出、段内查询词着色；点击命中 [onJump] 回源 ReadBook
 * 跳章 / 跳页。正文页内命中底色高亮依赖引擎排版层，见阻塞清单2（S03）。
 */
@Composable
fun InkBookSearchPanel(
    state: BookSearchState,
    onLaunch: (query: String) -> Unit,
    onJump: (BookSearchHit) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by remember { mutableStateOf(state.query) }
    val groups = InkBookSearchCore.groupByChapter(state.hits)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                // 无障碍：自绘输入框补文本替代，TalkBack 可播报「全书搜索输入框」。
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "全书搜索输入框" },
                textStyle = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = ComponentTokens.fontSize14,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
            InkButton(
                text = "全书搜索",
                onClick = { onLaunch(draft.trim()) },
                variant = InkButtonVariant.PRIMARY,
            )
        }

        if (state.isEmpty) {
            InkEmptyState(
                message = if (state.query.isEmpty()) "输入关键词后全书检索" else "全书无命中",
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            BasicText(
                // A-9：命中计数并入跨章数（N 处 · M 章）；章节头吸顶需 LazyList sticky 结构改，另行接线。
                text = "命中 ${state.count} 处 · ${groups.size} 章",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = ComponentTokens.fontSize13,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
            groups.forEach { group ->
                BasicText(
                    text = group.chapterTitle.ifBlank { "第 ${group.chapterIndex + 1} 章" },
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = ComponentTokens.fontSize13,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                    ),
                    modifier = Modifier.padding(top = 4.dp),
                )
                group.hits.forEach { hit ->
                    SearchHitRow(hit = hit, onClick = { onJump(hit) })
                }
            }
        }
    }
}

@Composable
private fun SearchHitRow(hit: BookSearchHit, onClick: () -> Unit) {
    val annotated = buildAnnotatedString {
        append(hit.snippet)
        InkBookSearchCore.highlightRanges(hit.snippet, hit.query).forEach { range ->
            addStyle(
                SpanStyle(color = ComponentTokens.textAccent),
                range.first,
                range.last,
            )
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
    ) {
        BasicText(
            text = annotated,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = ComponentTokens.fontSize13,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
    }
}
