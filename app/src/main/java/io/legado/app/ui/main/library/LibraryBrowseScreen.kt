package io.legado.app.ui.main.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 馆藏分类浏览页（X71）。
 *
 * 三段结构：顶栏（返回 + 模式标题 + 关键字检索）→ 分类树横排类目 → 条目列表；
 * 点条目起详情半屏，展示内核真实字段并挂关联跳转。三类模式共用本件，不另造第二套页面。
 *
 * 视觉口径：绢帛底 [ComponentTokens.bgPage] / 墨字 [ComponentTokens.textPrimary] /
 * 暖金辉光 [ComponentTokens.colorGlow] / 茶玻遮罩 [ComponentTokens.bgOverlay]，
 * 金色描边走皮肤描金槽 `palette.gold1`（经 `LocalSkin.current.palette` 读取）；圆角 / 间距全部取 [ComponentTokens] 阶梯，
 * 不写裸 hex 与私有 dp/sp 常量。动效：进场 [rememberSpringEnter] / [springEnter] 面板档弹簧（[InkMotion.sheetSpring]）；
 * 可点件按压微缩走 [InkMotion.pressSpring] 近临界阻尼，不挂 Material ripple。
 * 空结果给说明文案，不留白、不崩溃。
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

    // 页面进场 spring：alpha / 微缩放 / 上浮位移由 [SpringEnterState] 派生，不另写补间曲线。
    // 旧 EasternTokens.panelSpring() 收口为 InkMotion.sheetSpring（同 0.72 阻尼 / 320 刚度，面板档原值保留）。
    val enter = rememberSpringEnter(visible = true, spec = InkMotion.sheetSpring())

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .springEnter(enter),
    ) {
        Column(Modifier.fillMaxSize()) {
            LibraryTopBar(
                title = mode.title,
                query = query,
                onQueryChange = { query = it },
                onBack = onBack,
            )
            Spacer(Modifier.height(ComponentTokens.spaceLg))
            if (landingMissing) {
                BasicText(
                    text = stringResource(R.string.library_not_found_entry, initialEntryId.trim()),
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 12.sp,
                        color = ComponentTokens.textTertiary,
                    ),
                    modifier = Modifier.padding(horizontal = ComponentTokens.spaceXl),
                )
                Spacer(Modifier.height(ComponentTokens.spaceMd))
            }
            CategoryChips(
                categories = categories,
                selectedKey = categoryKey,
                onSelect = { categoryKey = it },
            )
            Spacer(Modifier.height(ComponentTokens.spaceLg))
            when {
                entries.isNotEmpty() -> EntryList(
                    entries = entries,
                    onEntryClick = { selected = it },
                )
                categories.all { it.count == 0 } -> InkEmptyState(
                    message = stringResource(R.string.library_empty_category),
                    modifier = Modifier.fillMaxWidth(),
                )
                else -> InkEmptyState(
                    message = stringResource(R.string.library_empty_search, query.trim()),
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
            .padding(horizontal = ComponentTokens.spaceXl, vertical = ComponentTokens.spaceLg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 语义 lambda 非 @Composable，返回钮读屏名先在组合层求值。
        val backDesc = stringResource(R.string.back)
        val backInteraction = remember { MutableInteractionSource() }
        val backPressed by backInteraction.collectIsPressedAsState()
        val backScale by animateFloatAsState(
            targetValue = if (backPressed) 0.96f else 1f,
            animationSpec = InkMotion.pressSpring(),
            label = "library-back-press",
        )
        Box(
            modifier = Modifier
                .graphicsLayer(scaleX = backScale, scaleY = backScale)
                .size(36.dp)
                .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                .border(
                    ComponentTokens.borderWidth,
                    ComponentTokens.colorDivider,
                    RoundedCornerShape(ComponentTokens.bubbleRadius),
                )
                .clickable(
                    interactionSource = backInteraction,
                    indication = null,
                    onClick = onBack,
                )
                .semantics { contentDescription = backDesc },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "‹",
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = 20.sp,
                    color = ComponentTokens.textPrimary,
                ),
            )
        }
        Spacer(Modifier.width(ComponentTokens.spaceLg))
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = InkFonts.composeTitleFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = ComponentTokens.textPrimary,
            ),
        )
        Spacer(Modifier.width(ComponentTokens.spaceLg))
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
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .background(ComponentTokens.bgSurface)
            .border(
                ComponentTokens.borderWidth,
                ComponentTokens.colorDivider,
                RoundedCornerShape(ComponentTokens.bubbleRadius),
            )
            .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceMd),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    color = ComponentTokens.textPrimary,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { }),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        BasicText(
                            text = stringResource(R.string.library_search_placeholder),
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = 13.sp,
                                color = ComponentTokens.textTertiary,
                            ),
                        )
                    }
                    inner()
                },
                modifier = Modifier.weight(1f),
            )
            if (query.isNotEmpty()) {
                // 语义 lambda 非 @Composable，清空按钮读屏名先在组合层求值。
                val clearDesc = stringResource(R.string.library_search_clear)
                Spacer(Modifier.width(ComponentTokens.spaceSm))
                BasicText(
                    text = "×",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 15.sp,
                        color = ComponentTokens.textTertiary,
                    ),
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onQueryChange("") }
                        .semantics { contentDescription = clearDesc },
                )
            }
        }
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
            .padding(horizontal = ComponentTokens.spaceXl),
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
    ) {
        item {
            Chip(
                title = stringResource(R.string.library_all),
                count = categories.sumOf { it.count },
                selected = selectedKey.isEmpty(),
                onClick = { onSelect("") },
            )
        }
        // 稳定 key 取类目 key：筛选重排时芯片选中态 / 动画不串位。
        items(categories, key = { it.key }) { category ->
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
    // 皮肤色板：选中描金槽从 LocalSkin 取，不读旧 EasternTokens，也不在屏内抄裸色值。
    val palette = LocalSkin.current.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "library-chip-press",
    )
    val background = if (selected) ComponentTokens.colorGlow else ComponentTokens.bgSurface
    // 选中描边：旧 goldStroke 换皮肤描金 palette.gold1，线宽走 ComponentTokens.borderWidth。
    val stroke = if (selected) Color(palette.gold1) else ComponentTokens.colorDivider
    // 语义描述在组合层先取好 val：semantics{} 是 non-composable lambda，不能内联 stringResource。
    val chipDesc = stringResource(R.string.shared_chip_semantics, title, count)
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(background)
            .border(ComponentTokens.borderWidth, stroke, RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceMd)
            .semantics { contentDescription = chipDesc },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = title,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    color = if (selected) ComponentTokens.brandGoldDeep else ComponentTokens.textPrimary,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
            )
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            BasicText(
                text = count.toString(),
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 11.sp,
                    color = ComponentTokens.textTertiary,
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
            .padding(horizontal = ComponentTokens.spaceXl),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg),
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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "library-entry-press",
    )
    val entryDesc = stringResource(R.string.library_entry_semantics, ref.title, ref.subtitle)
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgPage)
            .border(
                ComponentTokens.borderWidth,
                ComponentTokens.colorDivider,
                RoundedCornerShape(ComponentTokens.cardRadius),
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(ComponentTokens.spaceXl)
            .semantics { contentDescription = entryDesc },
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = ref.title,
                    style = TextStyle(
                        fontFamily = InkFonts.composeTitleFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ComponentTokens.textPrimary,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!ref.pinyin.isNullOrBlank()) {
                    Spacer(Modifier.width(ComponentTokens.spaceMd))
                    BasicText(
                        text = ref.pinyin,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 12.sp,
                            color = ComponentTokens.textSecondary,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(ComponentTokens.spaceSm))
            BasicText(
                text = ref.subtitle,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 12.sp,
                    color = ComponentTokens.textSecondary,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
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
    // 详情半屏收口统一组件库 [InkHalfSheet]：遮罩 / 金杠 / 60% 限高 / 内部竖滑 / 弹簧关闭
    // 由组件单源承担，本屏不再自造 scrim + 面板壳；长本事 / 沿革 / 义项随正文滚动不被裁切。
    InkHalfSheet(
        visible = true,
        onDismiss = onDismiss,
        title = ref.title,
        content = {
            val detailDesc = stringResource(R.string.library_entry_detail_semantics, ref.title)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = detailDesc },
            ) {
                DetailBody(ref = ref)
                if (ref.kind == LibraryEntryKind.PLACE) {
                    Spacer(Modifier.height(ComponentTokens.spaceLg))
                    JumpButton(title = stringResource(R.string.library_open_in_map)) { onOpenPlace(ref.title) }
                }
                if (related.isNotEmpty()) {
                    Spacer(Modifier.height(ComponentTokens.spaceLg))
                    RelatedRow(related = related, onRelatedClick = onOpenEntry)
                }
                if (relatedDict.isNotEmpty()) {
                    Spacer(Modifier.height(ComponentTokens.spaceLg))
                    RelatedDictRow(words = relatedDict, onOpenEntry = onOpenEntry)
                }
                Spacer(Modifier.height(ComponentTokens.spaceMd))
                SourceLine(source = ref.sourceLabel)
            }
        },
    )
}

@Composable
private fun DetailBody(ref: LibraryEntryRef) {
    val unsourced = stringResource(R.string.library_unsourced)
    when (ref.kind) {
        LibraryEntryKind.DICT_CHAR -> {
            FieldLine(stringResource(R.string.library_label_radical), ref.radical ?: unsourced)
            FieldLine(stringResource(R.string.library_label_strokes), ref.strokes?.toString() ?: unsourced)
            ref.senses.forEachIndexed { index, sense ->
                FieldLine(stringResource(R.string.library_label_sense, index + 1), sense)
            }
            if (!ref.shuowen.isNullOrBlank()) FieldLine(stringResource(R.string.library_label_shuowen), ref.shuowen)
            if (ref.usage.isNotEmpty()) {
                Spacer(Modifier.height(ComponentTokens.spaceMd))
                SectionLabel(stringResource(R.string.library_section_usage_title))
                ref.usage.forEach { FieldLine(stringResource(R.string.library_label_usage), it) }
            }
        }
        LibraryEntryKind.DICT_WORD -> {
            ref.senses.forEach { FieldLine(stringResource(R.string.library_label_definition), it) }
        }
        LibraryEntryKind.PLACE -> {
            ref.era?.let { FieldLine(stringResource(R.string.library_label_era_layer), it) }
            FieldLine(stringResource(R.string.library_label_span), spanLabel(ref.fromYear, ref.toYear))
            FieldLine(stringResource(R.string.library_label_tier), ref.tierLabel ?: unsourced)
            FieldLine(stringResource(R.string.library_label_geometry), ref.kindLabel ?: "—")
            FieldLine(stringResource(R.string.library_label_confidence), ref.confidenceLabel ?: "—")
            ref.superior?.let { FieldLine(stringResource(R.string.library_label_parent_region), it) }
            if (ref.aliases.isNotEmpty()) FieldLine(stringResource(R.string.library_label_alias), ref.aliases.joinToString("、"))
            if (ref.note.isNotBlank()) FieldLine(stringResource(R.string.library_label_history), ref.note)
        }
        LibraryEntryKind.ALLUSION -> {
            ref.senses.forEach { FieldLine(stringResource(R.string.library_label_definition), it) }
            if (ref.detail.isNotBlank()) {
                Spacer(Modifier.height(ComponentTokens.spaceMd))
                SectionLabel(stringResource(R.string.library_section_origin_text))
                BasicText(
                    text = ref.detail,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = ComponentTokens.textSecondary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun FieldLine(label: String, value: String) {
    if (value.isBlank()) return
    Row(Modifier.padding(vertical = ComponentTokens.spaceXs)) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
                color = ComponentTokens.textSecondary,
            ),
        )
        Spacer(Modifier.width(ComponentTokens.spaceMd))
        BasicText(
            text = value,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
                color = ComponentTokens.textPrimary,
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
            fontFamily = InkFonts.composeTitleFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = ComponentTokens.brandGoldDeep,
        ),
    )
    Spacer(Modifier.height(ComponentTokens.spaceXs))
}

@Composable
private fun RelatedRow(
    related: List<LibraryEntryRef>,
    onRelatedClick: (LibraryEntryRef) -> Unit,
) {
    SectionLabel(stringResource(R.string.library_section_allusions))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        items(related, key = { it.id }) { item ->
            RelatedChip(title = item.title, onClick = { onRelatedClick(item) })
        }
    }
}

/** 典故 → 相关字词行：点击跨页回字典分册直达该词；关联为空不出行、不落空壳。 */
@Composable
private fun RelatedDictRow(
    words: List<LibraryEntryRef>,
    onOpenEntry: (LibraryEntryRef) -> Unit,
) {
    SectionLabel(stringResource(R.string.library_section_words))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        items(words, key = { it.id }) { item ->
            RelatedChip(title = item.title, onClick = { onOpenEntry(item) })
        }
    }
}

/** 关联条目胶囊：金辉底 + 金边，按压微缩；两行（典故 / 字词）共用同一装配。 */
@Composable
private fun RelatedChip(title: String, onClick: () -> Unit) {
    // 皮肤色板：金边从 LocalSkin 描金槽取，随皮肤切换，不直连旧 EasternTokens.goldStroke。
    val palette = LocalSkin.current.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "library-related-press",
    )
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.colorGlow)
            .border(ComponentTokens.borderWidth, Color(palette.gold1), RoundedCornerShape(ComponentTokens.cardRadius))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceMd)
            .semantics { contentDescription = title },
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
                color = ComponentTokens.textPrimary,
            ),
        )
    }
}

@Composable
private fun JumpButton(title: String, onClick: () -> Unit) {
    // 皮肤色板：金边从 LocalSkin 描金槽取，与关联胶囊同一口径，不写裸色值。
    val palette = LocalSkin.current.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "library-jump-press",
    )
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(ComponentTokens.toastRadius))
            .background(ComponentTokens.colorGlow)
            .border(ComponentTokens.borderWidth, Color(palette.gold1), RoundedCornerShape(ComponentTokens.toastRadius))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceMd)
            .semantics { contentDescription = title },
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = InkFonts.composeTitleFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = ComponentTokens.brandGoldDeep,
            ),
        )
    }
}

@Composable
private fun SourceLine(source: String) {
    val unsourced = stringResource(R.string.library_unsourced)
    BasicText(
        text = stringResource(R.string.library_source_line, source.ifBlank { unsourced }),
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = ComponentTokens.textTertiary,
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
