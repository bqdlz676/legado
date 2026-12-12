package io.legado.app.ui.main.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.InkEmptyState

/**
 * 馆藏分类浏览页（X71）。
 *
 * 三段结构：顶栏（返回 + 模式标题 + 关键字检索）→ 分类树横排类目 → 条目列表；
 * 点条目起详情半屏，展示内核真实字段并挂关联跳转。三类模式共用本件，不另造第二套页面。
 *
 * 视觉口径：绢帛底 / 墨字 / 暖金描边 / 茶玻遮罩，颜色只取 [EasternTokens]；动效走 spring，
 * 不写固定时长补间。空结果给说明文案，不留白、不崩溃。
 */
@Composable
fun LibraryBrowseScreen(
    mode: LibraryMode,
    onBack: () -> Unit,
    onOpenPlace: (name: String) -> Unit,
    initialEntryId: String = "",
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var categoryKey by remember { mutableStateOf("") }

    // 深链直达：起页按主键反查条目；落空不编条目，退回目录并显可读提示（[landingMissing]）。
    val initialTarget = remember(mode, initialEntryId) {
        if (initialEntryId.isBlank()) null
        else LibraryCatalog.entries(mode).firstOrNull { it.id == initialEntryId.trim() }
    }
    var selected by remember { mutableStateOf<LibraryEntryRef?>(initialTarget) }
    val landingMissing = initialEntryId.isNotBlank() && initialTarget == null

    val categories = remember(mode) { LibraryCatalog.categories(mode) }
    val entries = remember(mode, categoryKey, query) {
        LibraryCatalog.entries(mode, categoryKey, query)
    }

    // 跨页跳转：按条目大类回到对应分册宿主；典故方向拉起典故名录宿主 AllusionIndexActivity，
    // 字典 / 地名方向回 LibraryIndexActivity，复用既有 Activity 与深链 extra，不新造页面。
    val onOpenEntry: (LibraryEntryRef) -> Unit = { target ->
        val targetMode = when (target.kind) {
            LibraryEntryKind.DICT_CHAR, LibraryEntryKind.DICT_WORD -> LibraryMode.DICT
            LibraryEntryKind.ALLUSION -> LibraryMode.ALLUSION
            LibraryEntryKind.PLACE -> LibraryMode.PLACE
        }
        LibraryNavigation.openLibraryEntry(context, targetMode, target.id)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EasternTokens.paper),
    ) {
        Column(Modifier.fillMaxSize()) {
            LibraryTopBar(
                title = mode.title,
                query = query,
                onQueryChange = { query = it },
                onBack = onBack,
            )
            Spacer(Modifier.height(10.dp))
            if (landingMissing) {
                BasicText(
                    text = "未找到条目「${initialEntryId.trim()}」，已退回目录",
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = 12.sp,
                        color = EasternTokens.mutedSoft,
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(8.dp))
            }
            CategoryChips(
                categories = categories,
                selectedKey = categoryKey,
                onSelect = { categoryKey = it },
            )
            Spacer(Modifier.height(12.dp))
            when {
                entries.isNotEmpty() -> EntryList(
                    entries = entries,
                    onEntryClick = { selected = it },
                )
                categories.all { it.count == 0 } -> InkEmptyState(
                    message = "本类馆藏暂无条目",
                    modifier = Modifier.fillMaxWidth(),
                )
                else -> InkEmptyState(
                    message = "未检索到「${query.trim()}」，换个关键字试试",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        selected?.let { ref ->
            DetailSheet(
                ref = ref,
                related = LibraryCatalog.related(ref),
                relatedDict = LibraryRelations.dictsOfAllusion(ref),
                onOpenEntry = onOpenEntry,
                onOpenPlace = onOpenPlace,
                onDismiss = { selected = null },
            )
        }
    }
}

// ─────────────────────────── 顶栏 ───────────────────────────

@Composable
private fun LibraryTopBar(
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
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
        Spacer(Modifier.width(12.dp))
        SearchField(
            query = query,
            onQueryChange = onQueryChange,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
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
                        text = "检索字头 / 词形 / 地名 / 典故",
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

// ─────────────────────────── 分类树 ───────────────────────────

@Composable
private fun CategoryChips(
    categories: List<LibraryCategory>,
    selectedKey: String,
    onSelect: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Chip(
                title = "全部",
                count = categories.sumOf { it.count },
                selected = selectedKey.isEmpty(),
                onClick = { onSelect("") },
            )
        }
        items(categories) { category ->
            Chip(
                title = category.title,
                count = category.count,
                selected = selectedKey == category.key,
                onClick = { onSelect(category.key) },
            )
        }
    }
}

@Composable
private fun Chip(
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
private fun ColumnScope.EntryList(
    entries: List<LibraryEntryRef>,
    onEntryClick: (LibraryEntryRef) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(entries, key = { it.id }) { ref ->
            EntryCard(ref = ref, onClick = { onEntryClick(ref) })
        }
    }
}

@Composable
private fun EntryCard(
    ref: LibraryEntryRef,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(EasternTokens.paper)
            .border(1.dp, EasternTokens.inkDivider, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .semantics { contentDescription = "${ref.title}，${ref.subtitle}" },
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = ref.title,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EasternTokens.ink,
                    ),
                )
                if (!ref.pinyin.isNullOrBlank()) {
                    Spacer(Modifier.width(10.dp))
                    BasicText(
                        text = ref.pinyin,
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontSize = 12.sp,
                            color = EasternTokens.muted,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            BasicText(
                text = ref.subtitle,
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontSize = 12.sp,
                    color = EasternTokens.muted,
                ),
            )
        }
    }
}

// ─────────────────────────── 详情半屏 ───────────────────────────

@Composable
private fun DetailSheet(
    ref: LibraryEntryRef,
    related: List<LibraryEntryRef>,
    relatedDict: List<LibraryEntryRef>,
    onOpenEntry: (LibraryEntryRef) -> Unit,
    onOpenPlace: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EasternTokens.scrim)
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(EasternTokens.paper)
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .semantics { contentDescription = "${ref.title} 详情" },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = ref.title,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EasternTokens.ink,
                    ),
                )
                if (!ref.pinyin.isNullOrBlank()) {
                    Spacer(Modifier.width(10.dp))
                    BasicText(
                        text = ref.pinyin,
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontSize = 13.sp,
                            color = EasternTokens.muted,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            DetailBody(ref = ref)
            if (ref.kind == LibraryEntryKind.PLACE) {
                Spacer(Modifier.height(12.dp))
                JumpButton(title = "在地图中查看") { onOpenPlace(ref.title) }
            }
            if (related.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                RelatedRow(related = related, onRelatedClick = onOpenEntry)
            }
            if (relatedDict.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                RelatedDictRow(words = relatedDict, onOpenEntry = onOpenEntry)
            }
            Spacer(Modifier.height(8.dp))
            SourceLine(source = ref.sourceLabel)
        }
    }
}

@Composable
private fun DetailBody(ref: LibraryEntryRef) {
    when (ref.kind) {
        LibraryEntryKind.DICT_CHAR -> {
            FieldLine("部首", ref.radical ?: "无载")
            FieldLine("笔画", ref.strokes?.toString() ?: "无载")
            ref.senses.forEachIndexed { index, sense ->
                FieldLine("义项${index + 1}", sense)
            }
            if (!ref.shuowen.isNullOrBlank()) FieldLine("说文", ref.shuowen)
            if (ref.usage.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                SectionLabel("古籍用例")
                ref.usage.forEach { FieldLine("用例", it) }
            }
        }
        LibraryEntryKind.DICT_WORD -> {
            ref.senses.forEach { FieldLine("释义", it) }
        }
        LibraryEntryKind.PLACE -> {
            ref.era?.let { FieldLine("朝代图层", it) }
            FieldLine("年代区间", spanLabel(ref.fromYear, ref.toYear))
            FieldLine("层级", ref.tierLabel ?: "无载")
            FieldLine("几何", ref.kindLabel ?: "—")
            FieldLine("置信度", ref.confidenceLabel ?: "—")
            ref.superior?.let { FieldLine("上级政区", it) }
            if (ref.aliases.isNotEmpty()) FieldLine("别称", ref.aliases.joinToString("、"))
            if (ref.note.isNotBlank()) FieldLine("沿革", ref.note)
        }
        LibraryEntryKind.ALLUSION -> {
            ref.senses.forEach { FieldLine("释义", it) }
            if (ref.detail.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                SectionLabel("本事与原文")
                BasicText(
                    text = ref.detail,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = EasternTokens.inkSoft,
                    ),
                )
            }
        }
    }
}

@Composable
private fun FieldLine(label: String, value: String) {
    if (value.isBlank()) return
    Row(Modifier.padding(vertical = 3.dp)) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = 12.sp,
                color = EasternTokens.muted,
            ),
        )
        Spacer(Modifier.width(10.dp))
        BasicText(
            text = value,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = 13.sp,
                color = EasternTokens.ink,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = FontFamily.Serif,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = EasternTokens.gold,
        ),
    )
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun RelatedRow(
    related: List<LibraryEntryRef>,
    onRelatedClick: (LibraryEntryRef) -> Unit,
) {
    SectionLabel("相关典故")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(related, key = { it.id }) { item ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(EasternTokens.goldGlow)
                    .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(16.dp))
                    .clickable { onRelatedClick(item) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                BasicText(
                    text = item.title,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = 13.sp,
                        color = EasternTokens.ink,
                    ),
                )
            }
        }
    }
}

/** 典故 → 相关字词行：点击跨页回字典分册直达该词；关联为空不出行、不落空壳。 */
@Composable
private fun RelatedDictRow(
    words: List<LibraryEntryRef>,
    onOpenEntry: (LibraryEntryRef) -> Unit,
) {
    SectionLabel("相关字词")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(words, key = { it.id }) { item ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(EasternTokens.goldGlow)
                    .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(16.dp))
                    .clickable { onOpenEntry(item) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                BasicText(
                    text = item.title,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = 13.sp,
                        color = EasternTokens.ink,
                    ),
                )
            }
        }
    }
}

@Composable
private fun JumpButton(title: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(EasternTokens.goldGlow)
            .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = EasternTokens.gold,
            ),
        )
    }
}

@Composable
private fun SourceLine(source: String) {
    BasicText(
        text = "出处：${source.ifBlank { "无载" }}",
        style = TextStyle(
            fontFamily = FontFamily.Serif,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = EasternTokens.mutedSoft,
        ),
    )
}

/** 年代区间展示：负数为公元前；缺年以「—」兜底。 */
private fun spanLabel(from: Int?, to: Int?): String {
    if (from == null && to == null) return "无载"
    val f = from?.let { if (it < 0) "前${-it}" else "$it" } ?: "—"
    val t = to?.let { if (it < 0) "前${-it}" else "$it" } ?: "—"
    return if (f == t) f else "$f–$t"
}
