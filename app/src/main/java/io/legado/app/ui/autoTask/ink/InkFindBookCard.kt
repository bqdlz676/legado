package io.legado.app.ui.autoTask.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.legado.app.ui.card.BookCard
import io.legado.app.ui.card.CardTokens

/**
 * 最近找到的书卷卡：复用 [BookCard] 既有书脊视觉，右上角叠一枚暖金「新」小印。
 *
 * 为什么不在 BookCard 内加印章：书脊卡是书架通用组件，印章属自动找书域语义，
 * 故在本壳外层叠 Box，不改通用卡本体。
 */
// 仅本壳包内书卷列表调用；internal 避免公开签名暴露 internal 类型 FoundBook（不把模型放宽成 public）。
@Composable
internal fun InkFindBookCard(
    book: FoundBook,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        BookCard(
            title = book.name,
            author = book.author.ifBlank { "佚名" },
            wordCount = book.wordCount ?: book.kind.orEmpty(),
            progress = 0f,
            onClick = onClick,
        )

        // 暖金小印：4dp 圆角对齐 CardTokens.tagRadius，纸白「新」字压暖金底，置右上角不压书名。
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .clip(RoundedCornerShape(CardTokens.tagRadius))
                .background(CardTokens.warmGold)
                .padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
            BasicText(
                text = "新",
                style = TextStyle(
                    color = CardTokens.cardPaper,
                    fontSize = CardTokens.text10,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
    }
}
