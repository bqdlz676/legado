package io.legado.app.contrast.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.contrast.data.Book
import io.legado.app.contrast.data.SeedRepository
import io.legado.app.contrast.design.Tokens

@Composable
fun ShelfScreen(
    repo: SeedRepository,
    onOpen: (Book) -> Unit,
    onChronology: () -> Unit,
    onCraft: () -> Unit,
    onSim: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = repo.books.filter {
        query.isBlank() || it.title.contains(query) || it.blurb.contains(query)
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(Tokens.BgPage)
            .padding(horizontal = Tokens.SPACE_PAGE.dp),
    ) {
        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                InkText("落文 · 对照", sizeSp = 26f, weight = FontWeight.Bold, lineHeightSp = 34f)
                InkText("古籍阅读　点字出注　纪年可考", color = Tokens.TextTertiary, sizeSp = 12f, lineHeightSp = 18f)
            }
            SealBadge("对照")
        }
        Spacer(Modifier.height(18.dp))
        // 搜索：BasicTextField，无 Material 配色
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                .background(Tokens.BgSurface)
                .border(1.dp, Tokens.ColorDivider, RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (query.isEmpty()) {
                InkText("搜书 · 试「左传」「论语」", color = Tokens.TextTertiary, sizeSp = 13f, lineHeightSp = 18f)
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                textStyle = TextStyle(
                    color = Tokens.TextPrimary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Serif,
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(16.dp))

        if (filtered.isEmpty()) {
            // 四态之「空态」：给说明 + 给出路，不留白屏
            InkPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Tokens.SPACE_CARD.dp)) {
                    InkText("未找到「$query」", sizeSp = 15f, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(Tokens.SPACE_S.dp))
                    InkText(
                        "内置两卷选本：春秋左传·选、论语·选。清空搜索即可回到书架。",
                        color = Tokens.TextSecondary,
                        sizeSp = 12f,
                        lineHeightSp = 19f,
                    )
                }
            }
        } else {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                filtered.forEach { book ->
                    BookCard(book, Modifier.tapable { onOpen(book) })
                    Spacer(Modifier.height(12.dp))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    EntryChip("纪年表 · 鲁隐公", Modifier.weight(1f).tapable(onChronology))
                    EntryChip("工艺折叠实验", Modifier.weight(1f).tapable(onCraft))
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth()) {
                    EntryChip("推演沙盘 · 垓下 / 长平", Modifier.fillMaxWidth().tapable(onSim))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun BookCard(book: Book, modifier: Modifier = Modifier) {
    InkPanel(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(Tokens.SPACE_CARD.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 书脊色条
            Box(
                Modifier
                    .width(4.dp)
                    .height(46.dp)
                    .clip(RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                    .background(Tokens.BrandCopper),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                InkText(book.title, sizeSp = 19f, weight = FontWeight.Bold, lineHeightSp = 24f)
                Spacer(Modifier.height(4.dp))
                InkText("${book.era} · ${book.author}", color = Tokens.BrandCopper, sizeSp = 12f, lineHeightSp = 16f)
                Spacer(Modifier.height(4.dp))
                InkText(book.blurb, color = Tokens.TextTertiary, sizeSp = 11f, lineHeightSp = 16f)
            }
            InkText("卷 ›", color = Tokens.TextAccent, sizeSp = 13f)
        }
    }
}

@Composable
private fun EntryChip(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
            .background(Tokens.BgSurface)
            .border(1.dp, Tokens.ColorDivider, RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        InkText(label, color = Tokens.TextSecondary, sizeSp = 13f)
    }
}