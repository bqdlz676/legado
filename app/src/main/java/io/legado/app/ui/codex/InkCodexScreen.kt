package io.legado.app.ui.codex

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.model.bookshelf.BundledBookCatalog
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.config.readercore.ReaderCorePanelRoute
import io.legado.app.ui.main.library.LibraryCatalog
import io.legado.app.ui.main.library.LibraryMode

/**
 * 法典（器谱二级页）：设置页内嵌的馆藏总目浏览层。
 *
 * 〔口径〕
 *  - 三分组：典籍（内置公版书目）/ 术语（字典训释种子）/ 章法（阅读核心注册能力）；
 *    条目全部取真实资产或内核索引，不在本页编造条目。
 *  - 数据兜底：任一组装载异常 / 资产缺件都回落空列表，页面落 [InkEmptyState] 可读提示，
 *    不留白页、不抛异常到宿主；检索只做归一化包含匹配。
 *  - 视觉：绢帛底 / 墨字 / 暖金描边 / 茶玻遮罩，颜色只取 [EasternTokens]；版式与 X71 馆藏页同套
 *    卡片与分组件，不另造第二套视觉。
 *
 * @param onBack 退出二级页回调，由宿主摘子树
 * @param modifier 页面外层修饰
 */
@Composable
fun InkCodexScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var group by remember { mutableStateOf(CodexGroup.CANON) }
    var query by remember { mutableStateOf("") }

    // 三组各自独立装载：失败回落空列表，空态文案按组区分。
    val canonEntries = remember { loadCanon() }
    val termEntries = remember { loadTerms() }
    val ruleEntries = remember { loadRules() }

    val source = when (group) {
        CodexGroup.CANON -> canonEntries
        CodexGroup.TERM -> termEntries
        CodexGroup.RULE -> ruleEntries
    }

    val q = query.trim().lowercase()
    val shown = remember(source, q) {
        if (q.isEmpty()) {
            source
        } else {
            source.filter { entry ->
                entry.title.lowercase().contains(q) ||
                    entry.subtitle.lowercase().contains(q) ||
                    entry.footnote.lowercase().contains(q)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EasternTokens.paper),
    ) {
        Column(Modifier.fillMaxSize()) {
            CodexTopBar(
                title = "法典",
                count = source.size,
                onBack = onBack,
            )
            Spacer(Modifier.height(10.dp))
            CodexSearchField(
                query = query,
                onQueryChange = { query = it },
            )
            Spacer(Modifier.height(12.dp))
            CodexGroupTabs(
                selected = group,
                counts = mapOf(
                    CodexGroup.CANON to canonEntries.size,
                    CodexGroup.TERM to termEntries.size,
                    CodexGroup.RULE to ruleEntries.size,
                ),
                onSelect = { group = it },
            )
            Spacer(Modifier.height(12.dp))
            when {
                shown.isNotEmpty() -> CodexEntryList(entries = shown)
                else -> InkEmptyState(
                    message = group.emptyMessage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }
    }
}

// ─────────────────────────── 模型与装载 ───────────────────────────

/** 法典三分组；title 为页内分组名，emptyMessage 为该组空态 / 失败兜底文案。 */
private enum class CodexGroup(val title: String, val emptyMessage: String) {
    CANON("典籍", "内置公版书目尚未载入，安装数据包后可见"),
    TERM("术语", "字典训释种子暂缺，暂无术语条目"),
    RULE("章法", "阅读核心能力清单暂缺，暂无章法条目"),
}

/** 法典条目只读视图：主标题 / 一行副题 / 出处标注。 */
private data class CodexEntry(
    val title: String,
    val subtitle: String,
    val footnote: String,
)

/** 典籍：内置公版书目（准入 = 公版许可 + 已核），条目取书名 / 作者 / 底本 / 来源状态。 */
private fun loadCanon(): List<CodexEntry> = runCatching {
    BundledBookCatalog.load()
        .filter { BundledBookCatalog.isEligible(it) }
        .map { book ->
            val author = book.author.trim().takeIf { it.isNotBlank() && it != "待核" }
            val edition = book.edition.trim().takeIf { it.isNotBlank() && it != "待核" }
            val subtitle = listOfNotNull(author, edition).joinToString(" · ").ifBlank { "公版古籍" }
            val footnote = listOf(book.source.trim(), book.status.trim())
                .filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifBlank { "出处待核" }
            CodexEntry(
                title = book.title.ifBlank { book.file },
                subtitle = subtitle,
                footnote = footnote,
            )
        }
}.getOrDefault(emptyList())

/** 术语：D1 字典种子（单字 + 复词），折形自 X71 馆藏目录，不重复解析种子表。 */
private fun loadTerms(): List<CodexEntry> = runCatching {
    LibraryCatalog.entries(LibraryMode.DICT).map { ref ->
        val subtitle = ref.subtitle.ifBlank { ref.senses.firstOrNull().orEmpty() }
        CodexEntry(
            title = ref.title,
            subtitle = subtitle.ifBlank { "训释待核" },
            footnote = ref.sourceLabel,
        )
    }
}.getOrDefault(emptyList())

/** 章法：阅读核心注册能力（面板路由清单），条目标题 / 摘要 / 检索别名。 */
private fun loadRules(): List<CodexEntry> = runCatching {
    ReaderCorePanelRoute.entries.map { route ->
        CodexEntry(
            title = route.title,
            subtitle = route.summary,
            footnote = route.keywords.joinToString(" / "),
        )
    }
}.getOrDefault(emptyList())

// ─────────────────────────── 顶栏 ───────────────────────────

@Composable
private fun CodexTopBar(
    title: String,
    count: Int,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, EasternTokens.inkDivider, RoundedCornerShape(12.dp))
                .clickable(onClick = onBack)
                .semantics { contentDescription = "返回" },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "‹",
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontSize = 20.sp,
                    color = EasternTokens.ink,
                ),
            )
        }
        Spacer(Modifier.width(12.dp))
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = EasternTokens.ink,
            ),
        )
        Spacer(Modifier.weight(1f))
        BasicText(
            text = "共 $count 条",
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = 12.sp,
                color = EasternTokens.muted,
            ),
        )
    }
}

// ─────────────────────────── 检索框 ───────────────────────────

@Composable
private fun CodexSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(EasternTokens.paperFrost)
            .border(1.dp, EasternTokens.inkDivider, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = 13.sp,
                color = EasternTokens.ink,
            ),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    BasicText(
                        text = "检索典籍 / 字头 / 章法",
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontSize = 13.sp,
                            color = EasternTokens.mutedSoft,
                        ),
                    )
                }
                inner()
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ─────────────────────────── 分组页签 ───────────────────────────

@Composable
private fun CodexGroupTabs(
    selected: CodexGroup,
    counts: Map<CodexGroup, Int>,
    onSelect: (CodexGroup) -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(CodexGroup.entries) { group ->
            CodexChip(
                title = group.title,
                count = counts[group] ?: 0,
                selected = group == selected,
                onClick = { onSelect(group) },
            )
        }
    }
}

@Composable
private fun CodexChip(
    title: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val background = if (selected) EasternTokens.goldGlow else EasternTokens.paperFrost
    val stroke = if (selected) EasternTokens.goldStroke else EasternTokens.inkDivider
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(background)
            .border(1.dp, stroke, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
            .semantics { contentDescription = "$title，$count 条" },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = title,
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontSize = 13.sp,
                    color = if (selected) EasternTokens.gold else EasternTokens.ink,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
            )
            Spacer(Modifier.width(6.dp))
            BasicText(
                text = count.toString(),
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontSize = 11.sp,
                    color = EasternTokens.mutedSoft,
                ),
            )
        }
    }
}

// ─────────────────────────── 条目列表 ───────────────────────────

@Composable
private fun CodexEntryList(entries: List<CodexEntry>) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(entries, key = { "${it.title}::${it.subtitle}" }) { entry ->
            CodexEntryCard(entry = entry)
        }
    }
}

@Composable
private fun CodexEntryCard(entry: CodexEntry) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(EasternTokens.paper)
            .border(1.dp, EasternTokens.inkDivider, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .semantics { contentDescription = "${entry.title}，${entry.subtitle}" },
    ) {
        Column {
            BasicText(
                text = entry.title,
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EasternTokens.ink,
                ),
            )
            Spacer(Modifier.height(5.dp))
            BasicText(
                text = entry.subtitle,
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontSize = 12.sp,
                    color = EasternTokens.muted,
                ),
            )
            if (entry.footnote.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                BasicText(
                    text = entry.footnote,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = 11.sp,
                        color = EasternTokens.mutedSoft,
                    ),
                )
            }
        }
    }
}
