package io.legado.app.ui.book.read.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.legado.app.R
import io.legado.app.ui.book.read.host.ShareCardAction
import io.legado.app.ui.book.read.host.ShareCardState

/**
 * FU-261 书摘分享卡视觉层（引文 / 书名 / 章节 / 版式 + 导出 / 复制）。
 *
 * 只渲染宿主 [ShareCardState]，动作只回抛 [ShareCardAction.Export] /
 * [ShareCardAction.Copy]；失败保留摘录与版式，给出原因与重试入口，禁止静默失败。
 *
 * 三态落点：
 *  - 未选中（DISABLED）：入口禁用；
 *  - 导出中（PROGRESS）：进度条驱动；
 *  - 失败（FAILURE）：原因 + 重试；成功落地 [ShareCardRender.DONE]。
 */
@Composable
fun ShareCardView(
    state: ShareCardState,
    onAction: (ShareCardAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val plan = remember(state) { ShareCardVisualPlan.plan(state) }
    val context = LocalContext.current

    val surface = Color(ContextCompat.getColor(context, R.color.ink_bg_surface))
    val primary = Color(ContextCompat.getColor(context, R.color.ink_text_primary))
    val secondary = Color(ContextCompat.getColor(context, R.color.ink_text_secondary))
    val tertiary = Color(ContextCompat.getColor(context, R.color.ink_text_tertiary))
    val accent = Color(ContextCompat.getColor(context, R.color.ink_text_accent))
    val divider = Color(ContextCompat.getColor(context, R.color.ink_divider))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(surface, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (plan.render) {
            ShareCardRender.DISABLED -> {
                BasicText(
                    text = "选中书摘后可分享",
                    style = TextStyle(color = tertiary, fontSize = 13.sp)
                )
            }

            ShareCardRender.PROGRESS -> {
                BasicText(
                    text = "导出中 ${(plan.progress * 100).toInt()}%",
                    style = TextStyle(color = secondary, fontSize = 13.sp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(divider, RoundedCornerShape(3.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(plan.progress)
                            .height(6.dp)
                            .background(accent, RoundedCornerShape(3.dp))
                    )
                }
            }

            ShareCardRender.FAILURE -> {
                BasicText(
                    text = plan.errorText ?: "",
                    style = TextStyle(color = accent, fontSize = 12.sp)
                )
                QuoteBody(
                    quote = plan.quote,
                    bookTitle = plan.bookTitle,
                    chapter = plan.chapter,
                    layoutLabel = plan.layoutLabel,
                    primary = primary,
                    secondary = secondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(
                        label = "重试",
                        enabled = plan.canRetry,
                        tint = accent,
                        surface = surface,
                        onClick = { onAction(ShareCardAction.Export) }
                    )
                    ActionButton(
                        label = "复制",
                        enabled = plan.copyEnabled,
                        tint = secondary,
                        surface = surface,
                        onClick = { onAction(ShareCardAction.Copy) }
                    )
                }
            }

            ShareCardRender.DONE -> {
                QuoteBody(
                    quote = plan.quote,
                    bookTitle = plan.bookTitle,
                    chapter = plan.chapter,
                    layoutLabel = plan.layoutLabel,
                    primary = primary,
                    secondary = secondary
                )
                BasicText(
                    text = plan.exportPath ?: "",
                    style = TextStyle(color = secondary, fontSize = 12.sp)
                )
            }

            ShareCardRender.READY -> {
                QuoteBody(
                    quote = plan.quote,
                    bookTitle = plan.bookTitle,
                    chapter = plan.chapter,
                    layoutLabel = plan.layoutLabel,
                    primary = primary,
                    secondary = secondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(
                        label = "导出",
                        enabled = plan.enabled,
                        tint = accent,
                        surface = surface,
                        onClick = { onAction(ShareCardAction.Export) }
                    )
                    ActionButton(
                        label = "复制",
                        enabled = plan.copyEnabled,
                        tint = secondary,
                        surface = surface,
                        onClick = { onAction(ShareCardAction.Copy) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuoteBody(
    quote: String,
    bookTitle: String,
    chapter: String,
    layoutLabel: String,
    primary: Color,
    secondary: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(text = quote, style = TextStyle(color = primary, fontSize = 15.sp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BasicText(text = bookTitle, style = TextStyle(color = secondary, fontSize = 12.sp))
            BasicText(text = chapter, style = TextStyle(color = secondary, fontSize = 12.sp))
            BasicText(text = layoutLabel, style = TextStyle(color = secondary, fontSize = 12.sp))
        }
    }
}

@Composable
private fun ActionButton(
    label: String,
    enabled: Boolean,
    tint: Color,
    surface: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .background(surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        BasicText(text = label, style = TextStyle(color = tint, fontSize = 13.sp))
    }
}
