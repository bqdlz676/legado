package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.help.source.getSourceType
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.ReadBook
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.utils.openUrl
import io.legado.app.utils.startActivity

/**
 * 阅读页 Compose 顶栏（旧 [io.legado.app.ui.widget.InkReadBar] 的 Compose 等价物）。
 *
 * 视觉沿用旧自绘栏：左侧章节名、右侧章节源地址小字，底边一条 1px 古铜细线，左端一枚朱砂小印。
 * 数据真值唯一在 [ReadBook]：章节名取 `ReadBook.curTextChapter?.title`，源地址取
 * `TextChapter.chapter.getAbsoluteURL()`；本件不另存章 / 页镜像，翻章后随壳重组合现读。
 *
 * 动作口径对齐旧 ReadMenu（08fd6668b 删除前的 ui/book/read/ReadMenu.kt）：
 *  - 点章节名 / 地址：本地书不响应；非本地书按 [AppConfig.readUrlInBrowser] 选择外部浏览器
 *    （[openUrl]）或应用内 [WebViewActivity]；
 *  - 长按章节名 / 地址：弹「是否外部浏览器打开」确认，回写 [AppConfig.readUrlInBrowser]；
 *  - 偏好 [AppConfig.showReadTitleChapterNameOnly] 为真时只显示章节名，源地址隐藏。
 *
 * 〔为什么顶栏直接读 ReadBook 而非由宿主灌属性〕与壳内注释条 / 进度同口径：阅读状态单源在
 * ReadBook，组合层现读现取，避免宿主Activity / 控制器维护第二份章节标题镜像（R5）。
 */
@Composable
fun InkReadTopBar(modifier: Modifier = Modifier) {
    val context = LocalContext.current

    // 章节真值现读：curTextChapter 为 null（加载中 / 空章）时两侧均留空，不造占位文案。
    val chapter = ReadBook.curTextChapter
    val chapterName = chapter?.title.orEmpty()
    val chapterUrl = if (ReadBook.isLocalBook) {
        ""
    } else {
        chapter?.chapter?.getAbsoluteURL().orEmpty()
    }
    val hasUrl = chapterUrl.isNotBlank()
    // 「仅显示章节名」偏好：真时隐藏源地址，章节名字号 / 居中对齐旧侧由布局层兜底，此处只控显隐。
    val showUrl = hasUrl && !AppConfig.showReadTitleChapterNameOnly

    val openChapterUrl: () -> Unit = {
        // 本地书 / 地址为空不响应；非本地书按浏览器偏好分流外部浏览器或应用内 WebView。
        if (!ReadBook.isLocalBook && chapterUrl.isNotBlank()) {
            if (AppConfig.readUrlInBrowser) {
                // 旧侧浏览器分支去掉参数段（",{...}"），与 ReadMenu 点击口径一致。
                context.openUrl(chapterUrl.substringBefore(",{"))
            } else {
                val source = ReadBook.bookSource
                context.startActivity<WebViewActivity> {
                    putExtra("title", chapterName)
                    putExtra("url", chapterUrl)
                    putExtra("sourceOrigin", source?.bookSourceUrl)
                    putExtra("sourceName", source?.bookSourceName)
                    putExtra("sourceType", source?.getSourceType())
                }
            }
        }
    }

    val onLongPress: () -> Unit = {
        if (!ReadBook.isLocalBook) {
            context.alert(R.string.open_fun) {
                setMessage(R.string.use_browser_open)
                okButton { AppConfig.readUrlInBrowser = true }
                noButton { AppConfig.readUrlInBrowser = false }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(InkTokens.bgSurface)
            .pointerInput(chapterName, chapterUrl) {
                detectTapGestures(
                    onTap = { openChapterUrl() },
                    onLongPress = { onLongPress() },
                )
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                text = chapterName,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 15.sp,
                    color = InkTokens.textPrimary,
                ),
                maxLines = 1,
            )
            if (showUrl) {
                BasicText(
                    text = chapterUrl,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 10.sp,
                        color = InkTokens.textSecondary,
                    ),
                    maxLines = 1,
                )
            }
        }

        // 左端朱砂小印
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp)
                .width(13.dp)
                .height(5.dp)
                .background(InkTokens.textAccent),
        )
        // 底边古铜细线
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(1.dp)
                .background(InkTokens.brandCopper),
        )
    }
}
