package io.legado.app.ci.screenshot

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.components.ComponentPalette

/**
 * 阅读页预览态组合体（仅截图/预览装配，运行时不接线）。
 *
 * 〔与生产路径的关系〕生产正文上屏走引擎 `ContentTextView` 自绘；本组合体是该链路在
 * Paparazzi 环境下不可构造时的纯 Compose 镜像，只消费 [ReaderPreviewPage] /
 * [ReaderPreviewTocEntry] 纯数据。色值取组件单源 [ComponentPalette]（经 [CardTokens]
 * 转发），字阶 / 间距取 [CardTokens]，不写裸 hex；后续生产壳若把页眉 / 页脚 / 目录行
 * 改造成数据入参，本件可作为同一形态的承接骨架，不另造第二套运行时主题体系。
 *
 * 〔不碰排版引擎〕本件不引用 `TextPage` / `ChapterProvider` / `TextChapterLayout`，
 * 不分章、不分页、不算断行；行宽 / 行高只按规格字阶在组合层近似，供观感帧比对。
 */

/** 正文页预览：页眉（章名 / 书名）+ 头部提示行（时间 / 电量）+ 正文列 + 尾部提示行（章序 / 页码 / 进度）。 */
@Composable
fun ReaderPreviewBody(
    page: ReaderPreviewPage,
    modifier: Modifier = Modifier,
) {
    val ink = CardTokens.ink
    val muted = CardTokens.cloudGray
    val gold = CardTokens.warmGold

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CardTokens.cardPaper),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 页眉：左章名（墨色 15sp），右书名（次阶 10sp），底部一条金线 + 左端朱砂小印。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = page.chapterTitle,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 15.sp,
                        color = ink,
                    ),
                    maxLines = 1,
                )
                BasicText(
                    text = page.bookTitle,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = CardTokens.text10,
                        color = muted,
                    ),
                    maxLines = 1,
                )
            }
            PreviewTipRow(page.headerLeft, page.headerMiddle, page.headerRight)

            // 正文列：标题行 text18 SemiBold；正文 text16，行距 1.8 倍字高；段首缩进两字。
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
            ) {
                page.lines.forEach { line ->
                    val fontSize = if (line.isTitle) CardTokens.text18 else CardTokens.text16
                    BasicText(
                        text = (if (line.indent) "　　" else "") + line.text,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = fontSize,
                            fontWeight = if (line.isTitle) FontWeight.SemiBold else FontWeight.Normal,
                            color = ink,
                            lineHeight = fontSize * 1.8f,
                        ),
                    )
                    Spacer(
                        Modifier.height(if (line.isTitle) 24.dp else 12.dp),
                    )
                }
            }

            PreviewTipRow(page.footerLeft, page.footerMiddle, page.footerRight)

            // 页眉金线收口预览位：纯装饰分隔，色取金饰单源。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(gold.copy(alpha = 0.5f)),
            )
        }
    }
}

/** 目录态预览：标题行 + 章节条目列；当前章朱砂字 + 暖金序号，其余墨色 / 云灰序号。 */
@Composable
fun ReaderPreviewCatalog(
    entries: List<ReaderPreviewTocEntry>,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CardTokens.cardPaper),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 24.dp),
        ) {
            BasicText(
                text = "目录",
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = CardTokens.text18,
                    color = CardTokens.ink,
                ),
            )
            Spacer(Modifier.height(16.dp))
            entries.forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "%02d".format(entry.index + 1),
                        style = TextStyle(
                            fontFamily = InkFonts.composeNumberFamily,
                            fontSize = CardTokens.text12,
                            color = if (entry.isCurrent) CardTokens.warmGold else CardTokens.cloudGray,
                        ),
                    )
                    Spacer(Modifier.width(12.dp))
                    // 目录行主文 15sp：CardTokens 未登记 15 档，按 15.sp 直写，属目录行特例，不进 type 组六档。
                    BasicText(
                        text = entry.title,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 15.sp,
                            color = if (entry.isCurrent) CardTokens.cinnabar else CardTokens.ink,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 三槽提示行：左 / 中 / 右次阶文字，字号 12sp，单行省略。 */
@Composable
private fun PreviewTipRow(left: String, middle: String, right: String) {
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
