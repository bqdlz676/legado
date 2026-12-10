package io.legado.app.ui2.reader.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookChapter
import io.legado.app.model.ReadBook
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.toc.state.ChapterNode
import io.legado.app.ui2.toc.state.flatten
import io.legado.app.ui2.toc.view.TocList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 新皮目录浮层（第三片 P0-3）。
 *
 * 数据口径：
 * - 章节列表取自老皮现成 dao `appDb.bookChapterDao.getChapterList(bookUrl)`，
 *   不在新皮另造数据源；EPUB / PDF 的目录分支老皮有专门实现，本片不承接；
 * - 当前章高亮取 [ReadBook.durChapterIndex]；章名 / 字数沿用 [BookChapter] 既有字段；
 * - 卷行（[BookChapter.isVolume]）作为容器节点，其下挂章；卷头本身不参与跳转。
 *
 * 交互：点章经 [onPick] 回传 0 基全局序号，由宿主壳走老皮 `openChapter` 落章；
 * 浮层本身不直接改 `durChapterIndex`。点遮罩或关闭键经 [onClose] 收起。
 */
@Composable
fun ReaderTocOverlay(
    currentChapterIndex: Int,
    onPick: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val nodes = remember { mutableStateOf<List<ChapterNode>>(emptyList()) }
    val loading = remember { mutableStateOf(true) }

    val bookUrl = ReadBook.book?.bookUrl
    LaunchedEffect(bookUrl) {
        val url = bookUrl
        if (url.isNullOrBlank()) {
            loading.value = false
            return@LaunchedEffect
        }
        CoroutineScope(Dispatchers.IO).launch {
            val list = runCatching { appDb.bookChapterDao.getChapterList(url) }
                .getOrDefault(emptyList())
            nodes.value = buildTocNodes(list)
            loading.value = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(spec.palette.scrim))
            .clickable(onClick = onClose),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(spec.palette.paperBase))
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            RowHeader(
                title = "目录",
                onClose = onClose,
            )

            when {
                loading.value -> BasicText(
                    text = "目录加载中…",
                    style = TextStyle(color = Color(spec.palette.textSecondary)),
                    modifier = Modifier.padding(vertical = 24.dp),
                )

                nodes.value.isEmpty() -> BasicText(
                    text = "尚无目录",
                    style = TextStyle(color = Color(spec.palette.textTertiary)),
                    modifier = Modifier.padding(vertical = 24.dp),
                )

                else -> TocList(
                    nodes = nodes.value,
                    current = currentChapterIndex,
                    onPick = { index ->
                        val leaf = flatten(nodes.value).firstOrNull { it.index == index }
                        if (leaf != null && !leaf.isVolume) onPick(index)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** 浮层顶栏：左标题，右关闭键；点遮罩同样可收起。 */
@Composable
private fun RowHeader(
    title: String,
    onClose: () -> Unit,
) {
    val spec = LocalSkin.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color(spec.palette.textPrimary),
                    fontSize = 18.sp,
                ),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = "关闭",
                style = TextStyle(color = Color(spec.palette.textSecondary)),
                modifier = Modifier.clickable(onClick = onClose),
            )
        }
    }
}

/**
 * 卷 / 章树构建：按序号排序；卷行建容器，其下章作为后代；无卷容器的章直接挂根。
 * 不改动 [BookChapter] 序号，只做新皮展示层分组。
 */
private fun buildTocNodes(list: List<BookChapter>): List<ChapterNode> {
    class Builder(val node: ChapterNode, val children: MutableList<Builder> = mutableListOf())

    val roots = mutableListOf<Builder>()
    var current: Builder? = null
    list.sortedBy { it.index }.forEach { chapter ->
        val node = ChapterNode(
            index = chapter.index,
            title = chapter.title.ifBlank { "第 ${chapter.index + 1} 章" },
            charCount = parseWordCount(chapter.wordCount),
            isVolume = chapter.isVolume,
        )
        val builder = Builder(node)
        if (chapter.isVolume) {
            roots += builder
            current = builder
        } else {
            current?.children?.add(builder) ?: roots.add(builder)
        }
    }

    fun walk(builder: Builder): ChapterNode =
        builder.node.copy(children = builder.children.map(::walk))

    return roots.map(::walk)
}

/** 字数解析：裸数字按原值；带「万」按万倍换算；无法解析回落 0（行内不显示字数）。 */
private fun parseWordCount(raw: String?): Int {
    if (raw.isNullOrBlank()) return 0
    val match = Regex("""[0-9]+(?:\.[0-9]+)?""").find(raw) ?: return 0
    val number = match.value.toFloat()
    return if (raw.contains("万")) (number * 10000).toInt() else number.toInt()
}
