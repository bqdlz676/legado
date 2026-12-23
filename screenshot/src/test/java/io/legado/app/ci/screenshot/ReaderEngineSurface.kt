package io.legado.app.ci.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.card.CardTokens

/**
 * 引擎排版结果组合体（仅截图/预览装配，运行时不接线）。
 *
 * 〔与生产路径的关系〕生产正文上屏走旧引擎 `ContentTextView` 自绘；本组合体是该链路在
 * Paparazzi 环境不可构造时的「引擎数据 → Compose 贴形」承接面：只消费 [EngineSnapBook] /
 * [EngineSnapPage] 纯数据，行 / 字 x、行顶 y、行高全部来自内核合成计划，组合层不二次断行、
 * 不另算行宽。色值取组件单源令牌（经 [CardTokens] 转发），字阶 / 间距取既有令牌，不写裸 hex。
 *
 * 〔不碰排版引擎〕本件不引用 `TextPage` / `ChapterProvider` / `TextChapterLayout`；分页与
 * 断行由纯 JVM 内核 [io.legado.app.core.text.layout.compose.LayoutComposer] 完成。
 */

/** 正文页：页眉（章名 / 书名）+ 头部提示行 + 引擎坐标正文列 + 尾部提示行 + 收口金线。 */
@Composable
fun ReaderEngineBody(
    book: EngineSnapBook,
    page: EngineSnapPage,
    modifier: Modifier = Modifier,
) {
    val ink = CardTokens.ink
    val muted = CardTokens.cloudGray
    val gold = CardTokens.warmGold
    val pageCount = book.pages.size

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CardTokens.cardPaper),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 页眉：左章名（墨色 15sp），右书名（次阶 10sp）。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = book.chapterTitle,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 15.sp,
                        color = ink,
                    ),
                    maxLines = 1,
                )
                BasicText(
                    text = book.bookTitle,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = CardTokens.text10,
                        color = muted,
                    ),
                    maxLines = 1,
                )
            }
            EngineTipRow(book.bookTitle, "21:30", "78%")

            // 正文列：行顶 y / 首字 x 取引擎几何；正文 16sp，行距 1.8 倍字高（28.8dp）。
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 24.dp),
            ) {
                page.lines.forEach { line ->
                    Box(
                        Modifier.offset {
                            IntOffset(line.xStart.dp.roundToPx(), line.topY.dp.roundToPx())
                        },
                    ) {
                        BasicText(
                            text = line.text,
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = CardTokens.text16,
                                color = ink,
                                lineHeight = 28.8.sp,
                            ),
                        )
                    }
                }
            }

            EngineTipRow(
                left = "第三章 · 共十二章",
                middle = "第 ${page.pageIndex + 1} 页 · 共 $pageCount 页",
                right = "%d%%".format(((page.pageIndex + 1f) / pageCount * 100).toInt()),
            )

            // 页眉金线收口：纯装饰分隔，色取金饰单源。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(gold.copy(alpha = 0.5f)),
            )
        }
    }
}

/** 三槽提示行：左 / 中 / 右次阶文字，字号 12sp，单行省略。 */
@Composable
private fun EngineTipRow(left: String, middle: String, right: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val tipStyle = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = CardTokens.text12,
            color = CardTokens.cloudGray,
        )
        BasicText(left, style = tipStyle, maxLines = 1)
        BasicText(middle, style = tipStyle, maxLines = 1)
        BasicText(right, style = tipStyle, maxLines = 1)
    }
}
