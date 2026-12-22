package io.legado.app.ui.main.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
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
import android.content.Intent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import io.legado.app.help.artifact.ArtifactTaxonomy
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.main.RelationActivity
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 名物图鉴页（X78）。
 *
 * 三段结构：顶栏（返回 + 图鉴标题 + 关键字检索）→ 十八类类目横排 → 条目列表；
 * 点条目起详情半屏，展示种子表真实字段，挂两跳邻居与逐级可达路径跳转。
 *
 * 视觉口径：绢帛底 / 墨字 / 暖金描边 / 茶玻遮罩，颜色与圆角 / 间距只取
 * [ComponentTokens]（动效降级档取 [LocalSkin.current.motion.reduced]）；
 * 可点元素按压走 [InkMotion.pressSpring] 微缩放、`indication = null`，不挂 Material ripple；
 * 进场复用既有 [rememberSpringEnter] / [springEnter]，不另造动效体系。
 * 空结果给说明文案，不留白、不崩溃。
 *
 * @param initialArtifactId 深链条目主键；非空则起页直达详情
 * @param initialRegistrationId 深链类目登记 id；非空则起页预选该类目
 * @param initialTaxonomyWire 深链类目中文主名；与 registrationId 二选一
 */
@Composable
fun ArtifactAtlasScreen(
    initialArtifactId: String,
    initialRegistrationId: String,
    initialTaxonomyWire: String,
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var categoryKey by remember { mutableStateOf(resolveInitialCategory(initialRegistrationId, initialTaxonomyWire)) }
    var selected by remember { mutableStateOf(ArtifactCatalog.byId(initialArtifactId)) }

    val categories = remember { ArtifactCatalog.categories() }
    val entries = remember(categoryKey, query) {
        ArtifactCatalog.entries(categoryKey, query)
    }

    val context = LocalContext.current
    // 动效降级档：系统减少动画时按压弹簧退化为近瞬时档，不抖动、不过冲。
    val reduced = LocalSkin.current.motion.reduced

    // 名物 → 关系图：复用既有 [RelationActivity]，extra `name` 透传名物正名；名缺载不拉起、不崩。
    val openRelationGraph: (ArtifactItemRef) -> Unit = { item ->
        val name = item.name.trim()
        if (name.isNotBlank()) {
            val intent = Intent(context, RelationActivity::class.java).apply {
                putExtra("name", name)
            }
            context.startActivity(intent)
        }
    }

    // 名物 → 典故：跨页拉起典故名录宿主 AllusionIndexActivity，extra entryId 直达该典故条目；关联为空时详情页不出该行。
    val onOpenAllusion: (LibraryEntryRef) -> Unit = { target ->
        LibraryNavigation.openLibraryEntry(context, LibraryMode.ALLUSION, target.id)
    }

    // 页面入场 spring：复用仓内既有 rememberSpringEnter 先例（R79 发现页 / 搜索页同口径）。
    val enter = rememberSpringEnter(visible = true)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .springEnter(enter),
    ) {
        Column(Modifier.fillMaxSize()) {
            AtlasTopBar(
                title = stringResource(R.string.atlas_title),
                query = query,
                onQueryChange = { query = it },
                onBack = onBack,
            )
            Spacer(Modifier.height(ComponentTokens.spaceMd))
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
                    message = stringResource(R.string.atlas_empty_seed),
                    modifier = Modifier.fillMaxWidth(),
                )
                else -> InkEmptyState(
                    message = stringResource(R.string.library_empty_search, query.trim()),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        selected?.let { item ->
            // 邻居 / 路径 / 典故关系按条目记忆：条目切换才重算 BFS 与最短路，重组不重复走内核。
            val relations = remember(item.id) {
                Triple(
                    ArtifactCatalog.neighborsOf(item),
                    ArtifactCatalog.pathsFrom(item),
                    LibraryRelations.allusionsOfArtifact(item),
                )
            }
            DetailSheet(
                item = item,
                neighbors = relations.first,
                paths = relations.second,
                allusions = relations.third,
                onJump = { selected = it },
                onOpenGraph = openRelationGraph,
                onOpenAllusion = onOpenAllusion,
                onDismiss = { selected = null },
                reduced = reduced,
            )
        }
    }
}

/** 深链类目收口：登记 id 优先；缺省按中文主名回链 Taxonomy 取登记 id；皆空为全部。 */
private fun resolveInitialCategory(registrationId: String, taxonomyWire: String): String {
    if (registrationId.isNotBlank()) return registrationId
    if (taxonomyWire.isNotBlank()) {
        return ArtifactTaxonomy.byWire(taxonomyWire)?.registryId ?: ""
    }
    return ""
}

// ─────────────────────────── 顶栏 ───────────────────────────

@Composable
private fun AtlasTopBar(
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "atlas-back-press",
    )
    val backDesc = stringResource(R.string.back)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceXl, vertical = ComponentTokens.spaceLg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer(scaleX = scale, scaleY = scale)
                .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                .border(ComponentTokens.borderWidth, ComponentTokens.colorDivider, RoundedCornerShape(ComponentTokens.bubbleRadius))
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onBack,
                )
                .semantics { contentDescription = backDesc },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "‹",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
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
            .background(ComponentTokens.bgPage.copy(alpha = 0.72f))
            .border(ComponentTokens.borderWidth, ComponentTokens.colorDivider, RoundedCornerShape(ComponentTokens.bubbleRadius))
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceMd),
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
                            text = stringResource(R.string.atlas_search_placeholder),
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = 13.sp,
                                color = ComponentTokens.textSecondary.copy(alpha = 0.82f),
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

// ─────────────────────────── 类目树 ───────────────────────────

@Composable
private fun CategoryChips(
    categories: List<ArtifactCategoryRef>,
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
        items(categories, key = { it.registrationId }) { category ->
            // 为什么接这里：类目横排是名物 17 类在图鉴页的唯一入口，按 ArtifactAtlasIcons
            // 落 NAME_CATEGORIES 矢量图；无图标的两类保持纯文字 chip，计数与可点区域不变。
            Chip(
                title = category.displayName,
                count = category.count,
                selected = selectedKey == category.registrationId,
                iconRes = ArtifactAtlasIcons.iconFor(category),
                onClick = { onSelect(category.registrationId) },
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
    // 可选前置类目图标；null 时保持原纯文字 chip，文字与计数口径不变。
    iconRes: Int? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "atlas-chip-press",
    )
    val background = if (selected) {
        ComponentTokens.brandGold.copy(alpha = 0.16f)
    } else {
        ComponentTokens.bgSurface
    }
    val stroke = if (selected) {
        ComponentTokens.brandGold.copy(alpha = 0.45f)
    } else {
        ComponentTokens.colorDivider
    }
    // 语义描述在组合层先取好 val：semantics{} 是 non-composable lambda，不能内联 stringResource。
    val chipDesc = stringResource(R.string.shared_chip_semantics, title, count)
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(ComponentTokens.pillRadius))
            .background(background)
            .border(ComponentTokens.borderWidth, stroke, RoundedCornerShape(ComponentTokens.pillRadius))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm)
            .semantics { contentDescription = chipDesc },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(iconRes),
                    // 图标随选中态取金饰 / 正文墨色，与标题同一档位，不另立色值。
                    colorFilter = ColorFilter.tint(
                        if (selected) ComponentTokens.brandGoldDeep else ComponentTokens.textPrimary
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(ComponentTokens.spaceSm))
            }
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
    entries: List<ArtifactItemRef>,
    onEntryClick: (ArtifactItemRef) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = ComponentTokens.spaceXl),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
    ) {
        items(entries, key = { it.id }) { item ->
            EntryCard(item = item, onClick = { onEntryClick(item) })
        }
    }
}

@Composable
private fun EntryCard(
    item: ArtifactItemRef,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "atlas-entry-press",
    )
    val category = ArtifactCatalog.categoryOf(item.registrationId)?.displayName.orEmpty()
    val entryDesc = stringResource(R.string.atlas_entry_semantics, item.name, item.headline)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .border(ComponentTokens.borderWidth, ComponentTokens.colorDivider, RoundedCornerShape(ComponentTokens.cardRadius))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(ComponentTokens.spaceMd)
            .semantics { contentDescription = entryDesc },
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = item.name,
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
                if (category.isNotBlank()) {
                    Spacer(Modifier.width(ComponentTokens.spaceMd))
                    BasicText(
                        text = category,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 11.sp,
                            color = ComponentTokens.brandGoldDeep,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(ComponentTokens.spaceXs))
            BasicText(
                text = item.headline.ifBlank { item.body },
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 12.sp,
                    color = ComponentTokens.textSecondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ─────────────────────────── 详情半屏 ───────────────────────────

@Composable
private fun DetailSheet(
    item: ArtifactItemRef,
    neighbors: List<ArtifactNeighborView>,
    paths: List<ArtifactPathView>,
    allusions: List<LibraryEntryRef>,
    onJump: (ArtifactItemRef) -> Unit,
    onOpenGraph: (ArtifactItemRef) -> Unit,
    onOpenAllusion: (LibraryEntryRef) -> Unit,
    onDismiss: () -> Unit,
    reduced: Boolean,
) {
    // 名物详情收口统一半屏 [InkHalfSheet]：遮罩 / 金杠 / 60% 限高 / 弹簧关闭由组件单源承担，
    // 本屏不再自造 scrim + 面板壳；档案段 / 邻接 / 谱系 / 典故 / 关系图入口 / 出处原样落内容槽。
    InkHalfSheet(
        visible = true,
        onDismiss = onDismiss,
        title = item.name,
        content = {
            val detailDesc = stringResource(R.string.atlas_detail_semantics, item.name)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = detailDesc },
            ) {
                item.reviewTag?.takeIf { it.isNotBlank() }?.let { tag ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Badge(text = tag)
                    }
                    Spacer(Modifier.height(ComponentTokens.spaceLg))
                }
                DetailBody(item = item)

                if (neighbors.isNotEmpty()) {
                    Spacer(Modifier.height(ComponentTokens.spaceLg))
                    NeighborRow(neighbors = neighbors, onJump = onJump, reduced = reduced)
                }
                if (paths.isNotEmpty()) {
                    Spacer(Modifier.height(ComponentTokens.spaceLg))
                    PathRow(paths = paths, onJump = onJump, reduced = reduced)
                }
                if (allusions.isNotEmpty()) {
                    Spacer(Modifier.height(ComponentTokens.spaceLg))
                    AllusionRow(allusions = allusions, onOpenAllusion = onOpenAllusion, reduced = reduced)
                }
                Spacer(Modifier.height(ComponentTokens.spaceLg))
                if (item.name.isBlank()) {
                    BasicText(
                        text = stringResource(R.string.atlas_name_missing),
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 12.sp,
                            color = ComponentTokens.textSecondary.copy(alpha = 0.82f),
                        ),
                    )
                } else {
                    GraphButton(title = stringResource(R.string.atlas_open_graph), reduced = reduced) { onOpenGraph(item) }
                }
                Spacer(Modifier.height(ComponentTokens.spaceMd))
                SourceLine(source = item.source, anchor = item.sourceAnchor)
            }
        },
    )
}

@Composable
private fun DetailBody(item: ArtifactItemRef) {
    val category = ArtifactCatalog.categoryOf(item.registrationId)?.displayName.orEmpty()
    if (category.isNotBlank()) FieldLine(stringResource(R.string.atlas_label_category), category)
    FieldLine(stringResource(R.string.atlas_label_type), item.type)
    if (item.aliases.isNotEmpty()) FieldLine(stringResource(R.string.atlas_label_alias), item.aliases.joinToString("、"))
    if (item.body.isNotBlank()) {
        Spacer(Modifier.height(ComponentTokens.spaceSm))
        SectionLabel(stringResource(R.string.atlas_section_basis))
        BasicText(
            text = item.body,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = ComponentTokens.textPrimary.copy(alpha = 0.72f),
            ),
        )
    }
    if (item.detail.isNotBlank()) {
        Spacer(Modifier.height(ComponentTokens.spaceSm))
        SectionLabel(stringResource(R.string.atlas_section_detail))
        BasicText(
            text = item.detail,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = ComponentTokens.textPrimary.copy(alpha = 0.72f),
            ),
        )
    }
    item.system?.takeIf { it.isNotBlank() }?.let { FieldLine(stringResource(R.string.atlas_label_system), it) }
    item.duty.takeIf { it.isNotBlank() }?.let { FieldLine(stringResource(R.string.atlas_label_duty), it) }
    item.wuxing?.takeIf { it.isNotBlank() }?.let { FieldLine(stringResource(R.string.atlas_label_wuxing), it) }
    item.direction?.takeIf { it.isNotBlank() }?.let { FieldLine(stringResource(R.string.atlas_label_direction), it) }
    item.yueLingMonth?.takeIf { it.isNotBlank() }?.let { FieldLine(stringResource(R.string.atlas_label_yueling), it) }
    if (item.originCitation.isNotBlank()) FieldLine(stringResource(R.string.atlas_label_source), item.originCitation)
    item.disambiguation?.takeIf { it.isNotBlank() }?.let { FieldLine(stringResource(R.string.atlas_label_disambiguation), it) }
    item.variantNote?.takeIf { it.isNotBlank() }?.let { FieldLine(stringResource(R.string.atlas_label_variant), it) }
    FieldLine(stringResource(R.string.atlas_label_tier), item.tierLabel)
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
private fun Badge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.tagRadius))
            .background(ComponentTokens.brandGold.copy(alpha = 0.16f))
            .border(ComponentTokens.borderWidth, ComponentTokens.brandGold.copy(alpha = 0.45f), RoundedCornerShape(ComponentTokens.tagRadius))
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 11.sp,
                color = ComponentTokens.brandGoldDeep,
            ),
        )
    }
}

/** 邻居分桶：同桶邻居可点跳转；解析不到的邻居不出行，不落空壳。 */
@Composable
private fun NeighborRow(
    neighbors: List<ArtifactNeighborView>,
    onJump: (ArtifactItemRef) -> Unit,
    reduced: Boolean,
) {
    SectionLabel(stringResource(R.string.atlas_section_neighbors))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        neighbors.forEach { bucket ->
            items(bucket.neighbors, key = { it.name }) { node ->
                val target = ArtifactCatalog.resolveName(node.name)
                if (target != null) {
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val scale by animateFloatAsState(
                        targetValue = if (pressed) 0.97f else 1f,
                        animationSpec = InkMotion.pressSpring(reduced),
                        label = "atlas-neighbor-press",
                    )
                    val neighborDesc = stringResource(R.string.atlas_neighbor_semantics, node.name, node.hops)
                    Box(
                        modifier = Modifier
                            .graphicsLayer(scaleX = scale, scaleY = scale)
                            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                            .background(ComponentTokens.brandGold.copy(alpha = 0.16f))
                            .border(ComponentTokens.borderWidth, ComponentTokens.brandGold.copy(alpha = 0.45f), RoundedCornerShape(ComponentTokens.cardRadius))
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onJump(target) },
                            )
                            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm)
                            .semantics { contentDescription = neighborDesc },
                    ) {
                        BasicText(
                            text = node.name,
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = 13.sp,
                                color = ComponentTokens.textPrimary,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** 逐级可达路径：成句展示，点终点名跳转；目标解析不到不落行。 */
@Composable
private fun PathRow(
    paths: List<ArtifactPathView>,
    onJump: (ArtifactItemRef) -> Unit,
    reduced: Boolean,
) {
    SectionLabel(stringResource(R.string.atlas_section_relations))
    Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        paths.forEach { path ->
            val target = ArtifactCatalog.resolveName(path.target)
            if (target != null) {
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 0.98f else 1f,
                    animationSpec = InkMotion.pressSpring(reduced),
                    label = "atlas-path-press",
                )
                val hopsText = stringResource(R.string.atlas_path_hops, path.length)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer(scaleX = scale, scaleY = scale)
                        .clip(RoundedCornerShape(ComponentTokens.toastRadius))
                        .background(ComponentTokens.bgSurface)
                        .border(ComponentTokens.borderWidth, ComponentTokens.colorDivider, RoundedCornerShape(ComponentTokens.toastRadius))
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = { onJump(target) },
                        )
                        .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm)
                        .semantics { contentDescription = path.sentence.ifBlank { path.target } },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = path.sentence.ifBlank { path.target },
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = ComponentTokens.textPrimary,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(ComponentTokens.spaceMd))
                    BasicText(
                        text = hopsText,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 11.sp,
                            color = ComponentTokens.textTertiary,
                        ),
                    )
                }
            }
        }
    }
}

/** 名物 → 相关典故行：点典故跨页回典故分册直达；关联为空不出行、不落空壳。 */
@Composable
private fun AllusionRow(
    allusions: List<LibraryEntryRef>,
    onOpenAllusion: (LibraryEntryRef) -> Unit,
    reduced: Boolean,
) {
    SectionLabel(stringResource(R.string.atlas_section_allusions))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        items(allusions, key = { it.id }) { node ->
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val scale by animateFloatAsState(
                targetValue = if (pressed) 0.97f else 1f,
                animationSpec = InkMotion.pressSpring(reduced),
                label = "atlas-allusion-press",
            )
            Box(
                modifier = Modifier
                    .graphicsLayer(scaleX = scale, scaleY = scale)
                    .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                    .background(ComponentTokens.brandGold.copy(alpha = 0.16f))
                    .border(ComponentTokens.borderWidth, ComponentTokens.brandGold.copy(alpha = 0.45f), RoundedCornerShape(ComponentTokens.cardRadius))
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = { onOpenAllusion(node) },
                    )
                    .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm)
                    .semantics { contentDescription = node.title },
            ) {
                BasicText(
                    text = node.title,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 13.sp,
                        color = ComponentTokens.textPrimary,
                    ),
                )
            }
        }
    }
}

/** 关系图直达按钮：暖金描边圆角，复用既有 [RelationActivity]，不外造图形页。 */
@Composable
private fun GraphButton(title: String, reduced: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "atlas-graph-press",
    )
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(ComponentTokens.brandGold.copy(alpha = 0.16f))
            .border(ComponentTokens.borderWidth, ComponentTokens.brandGold.copy(alpha = 0.45f), RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm)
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
private fun SourceLine(source: String, anchor: String?) {
    val unsourced = stringResource(R.string.library_unsourced)
    val anchorText = anchor?.takeIf { it.isNotBlank() }
        ?.let { stringResource(R.string.atlas_source_anchor, it) }.orEmpty()
    BasicText(
        text = stringResource(R.string.library_source_line, source.ifBlank { unsourced }) + anchorText,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = ComponentTokens.textTertiary,
        ),
    )
}
