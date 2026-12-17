package io.legado.app.ui.components.viewlayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.list.ChapterRow
import io.legado.app.ui.components.list.ChapterVariant
import io.legado.app.ui.components.list.TextCard
import io.legado.app.ui.components.rememberInkGesture
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 目录 / 书签页屏 · 归并自旧 Fragment 布局：
 *  - [BookmarkListScreen]：`fragment_bookmark`（书签 / 高亮共用列表）；
 *  - [ChapterListScreen]：`fragment_chapter_list`（章节列表 + 底部当前章信息 / 回顶 / 到底）。
 *
 * 旧 `TocActivity` 宿主尚未切 Compose：本屏只交付画面层，数据由宿主 ViewModel 映射成
 * 纯状态列表后下行；导航栈承接：替代旧 Fragment 在 ViewPager 槽位中的位置，返回键拦截、
 * 多选态由宿主回调重建（见回执二阶影响）。
 */

/** 书签条目状态：[title] 章节名，[lines] 摘录 / 备注副行。 */
data class BookmarkUi(
    val title: String,
    val lines: List<String> = emptyList(),
)

/** 书签列表屏。 */
@Composable
fun BookmarkListScreen(
    items: List<BookmarkUi>,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (Int) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.forEachIndexed { index, item ->
            TextCard(
                title = item.title,
                lines = item.lines,
                onRow = { onOpen(index) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (items.isEmpty()) {
            BasicText(
                text = "暂无书签",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
            )
        }
    }
}

/** 章节条目状态：[tag] 时间 / 标签副行，[wordCount] 字数副行。 */
data class ChapterUi(
    val title: String,
    val tag: String? = null,
    val wordCount: String? = null,
    val locked: Boolean = false,
    val cached: Boolean = false,
)

/** 章节列表屏：列表 + 底部当前章信息条（回顶 / 到底）。 */
@Composable
fun ChapterListScreen(
    chapters: List<ChapterUi>,
    currentIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    currentInfo: String = "",
    onTop: () -> Unit = {},
    onBottom: () -> Unit = {},
) {
    // 取当前皮肤色板：底部信息条底色随皮肤页面底走
    val palette = LocalSkin.current.palette
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            chapters.forEachIndexed { index, chapter ->
                ChapterRow(
                    title = chapter.title,
                    variant = ChapterVariant.LIST,
                    tag = chapter.tag,
                    wordCount = chapter.wordCount,
                    locked = chapter.locked,
                    cached = chapter.cached,
                    checked = index == currentIndex,
                    onRow = { onSelect(index) },
                )
            }
            if (chapters.isEmpty()) {
                BasicText(
                    text = "暂无章节",
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 14.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 信息条底：绢帛页面底 paperBase（承旧绢帛铺底口径）
                .background(Color(palette.paperBase))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = currentInfo,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            )
            BarGlyph("↑", onTop)
            BarGlyph("↓", onBottom)
        }
    }
}

@Composable
private fun BarGlyph(label: String, onClick: () -> Unit) {
    val gesture = rememberInkGesture(enabled = true, onClick = onClick)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .then(gesture.gestureModifier),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp),
        )
    }
}
