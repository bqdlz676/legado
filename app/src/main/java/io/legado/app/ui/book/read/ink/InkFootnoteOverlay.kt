package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.InkButton
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.ComponentTokens

/**
 * 脚注正文浮层（A7）：正文点上标后**在正文页上**直接可见，不依赖阅读设置半屏。
 *
 * 与 [InkFootnotePanel] 的关系：面板本体（标号 + 原文）复用同一份状态与
 * [InkFootnoteCore.panelTitle] 口径；本层只补正文页必需的三件事：
 *  - 底贴浮层宿主（设置半屏未开时也能看见）；
 *  - **长注文限高可滚**（A11）：卡片最多占屏 45%，超出部分滚动看，不顶到顶部、不压底栏；
 *  - **单一语义按钮**（A8）：有回跳目标时文案是「返回正文」（关面板 + 回原位，一次收摊），
 *    无目标时是「关闭」；不摆第二个重复按钮、不摆置灰按钮。
 *
 * 不变式：仅在 [FootnoteState.Opened] 时渲染；本层不消费卡片以外的区域事件（卡片外仍可翻页点击）。
 *
 * @param state 面板状态，直读控制器 `footnoteState.state`，本层不自存。
 * @param onClose 关面板（同页场景：只关，不动页码）。
 * @param onBack 回跳（跨页场景：关 + 回原位）；null = 无回跳目标。
 * @param onRef 注文内二次引用（注文自己带 `[N]` / `①` / `*` 时，点一下换到那条注文）；null = 不提供入口。
 */
@Composable
fun InkFootnoteOverlay(
    state: FootnoteState,
    onClose: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onRef: ((String) -> Unit)? = null,
) {
    val opened = state as? FootnoteState.Opened ?: return
    // X95：脚注浮层纸面 / 次阶 / 墨色随当前预设色板；不另立第二套色值。
    val palette = LocalD20Palette.current
    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // 45% 屏高：长注文（整段考据）也能读全，同时不把正文挤没。
        val cardMaxHeight = maxHeight * 0.45f
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = cardMaxHeight)
                .background(palette.paper)
                // 底部让出底栏高度：面板与底栏同屏时原文不被底栏压住。
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = InkTokens.BOTTOM_BAR_HEIGHT + 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                text = InkFootnoteCore.panelTitle(opened.entry),
                style = TextStyle(
                    color = palette.muted,
                    fontSize = ComponentTokens.fontSize13,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                // 注文缺失：只显标号（panelTitle 已回落标号），不渲染空注文框、不猜内容。
                if (opened.entry.text.isNotBlank()) {
                    // A-14：注文内 http/https 链接抽成可点区间样式（链接色 + 下划线）；
                    // 逐 span 点击交既有 InkLinkOpenCore 外链通道需宿主端口接线，本轮先落区间识别与样式。
                    BasicText(
                        text = annotateFootnoteLinks(opened.entry.text),
                        style = TextStyle(
                            color = palette.ink,
                            fontSize = ComponentTokens.fontSize14,
                            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                        ),
                    )
                }
            }
            // 注文内二次引用（B7）：注文自己带标号时给出可点的相邻注入口，避免读者回正文再点。
            val refAction = onRef
            val refs = InkFootnoteSpanProbe.footnoteRefsIn(opened.entry.text)
                .filter { it != opened.entry.id }
            if (refAction != null && refs.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    refs.take(4).forEach { id ->
                        InkButton(
                            text = "注 $id",
                            onClick = { refAction(id) },
                            variant = InkButtonVariant.GHOST,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                val action = onBack ?: onClose
                InkButton(
                    text = if (onBack != null) "返回正文" else "关闭",
                    onClick = action,
                    variant = InkButtonVariant.GHOST,
                )
            }
        }
    }
}

/** A-14：注文内 http/https 链接区间；CJK 标点 / 空白收尾截断，避免把句末标点吞进 URL。 */
private val FOOTNOTE_URL_REGEX = Regex("https?://[^\\s，。、）)】」』]+")

/** 注文 → 带链接样式的 AnnotatedString；无链接时原样返回，不改动正文墨色。 */
private fun annotateFootnoteLinks(text: String): AnnotatedString = buildAnnotatedString {
    append(text)
    FOOTNOTE_URL_REGEX.findAll(text).forEach { match ->
        addStyle(
            SpanStyle(
                color = ComponentTokens.colorLink,
                textDecoration = TextDecoration.Underline,
            ),
            match.range.first,
            match.range.last + 1,
        )
    }
}
