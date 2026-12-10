package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 页眉 / 页脚四角对位浮层（对账 H01 / H02 / H05）。
 *
 * 结构：顶部一行左书名 / 中章节名；底部一行左页码 / 中进度 / 右剩余时长。
 * 空白段不落字（[InkChromeSegments] 空态裁决已在 core 收口）；本件只做排版对位，
 * 不读 ReadBook、不自存第二份真值。模板自定义三段（电量 / 时间 / 章节序号等）
 * 仍在旧 `TipConfigDialog` 族范围，见阻塞清单2。
 */
@Composable
fun InkChromeOverlay(
    segments: InkChromeSegments,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        if (segments.headerVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChromeText(segments.bookName)
                ChromeText(segments.chapterName)
                // 页眉右槽预留给章节序号 / 时间模板，本批不落字。
                ChromeText("")
            }
        }
        if (segments.footerVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChromeText(segments.pageLabel)
                ChromeText(segments.progressLabel)
                ChromeText(segments.remainLabel)
            }
        }
    }
}

@Composable
private fun ChromeText(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = 12.sp,
            color = InkTokens.textSecondary,
        ),
    )
}
