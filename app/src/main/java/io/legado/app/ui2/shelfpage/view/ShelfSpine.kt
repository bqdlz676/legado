package io.legado.app.ui2.shelfpage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.shelf.spine.spineGild
import io.legado.app.ui2.shelf.spine.spineShadow
import io.legado.app.ui2.shelfpage.state.ShelfBook
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 竖排书脊：逐字竖排书名，双层斜投影 + 烫金描边，宽度取 [ShelfBook.spineWidthDp]。
 * 颜色全部取当前皮肤色板，不硬编码；字重 / 字号缩放取皮肤 [io.legado.app.ui2.skin.spec.SkinType]。
 */
@Composable
fun ShelfSpine(
    book: ShelfBook,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    Box(
        modifier
            .width(book.spineWidthDp.dp)
            .height(SPINE_HEIGHT_DP.dp)
            .background(Color(spec.palette.paperRaised))
            .spineShadow()
            .spineGild()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            book.title.forEach { ch ->
                BasicText(
                    text = ch.toString(),
                    style = TextStyle(
                        color = Color(spec.palette.textPrimary),
                        fontSize = 13.sp * spec.type.scale,
                        fontWeight = FontWeight(spec.type.bodyWeight),
                        letterSpacing = spec.type.letterSpacing.em,
                    ),
                )
            }
        }
    }
}

/** 书脊固定高度（dp）；宽度随书籍自身 [ShelfBook.spineWidthDp]。 */
private const val SPINE_HEIGHT_DP = 140
