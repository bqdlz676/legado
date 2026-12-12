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
import android.content.Intent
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
import io.legado.app.help.artifact.ArtifactTaxonomy
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.main.RelationActivity

/**
 * 名物图鉴页（X78）。
 *
 * 三段结构：顶栏（返回 + 图鉴标题 + 关键字检索）→ 十八类类目横排 → 条目列表；
 * 点条目起详情半屏，展示种子表真实字段，挂两跳邻居与逐级可达路径跳转。
 *
 * 视觉口径：绢帛底 / 墨字 / 暖金描边 / 茶玻遮罩，颜色只取 [EasternTokens]；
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EasternTokens.paper),
    ) {
        Column(Modifier.fillMaxSize()) {
            AtlasTopBar(
                title = "名物图录",
                query = query,
                onQueryChange = { query = it },
                onBack = onBack,
            )
            Spacer(Modifier.height(10.dp))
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
                    message = "名物种子表暂未收录条目",
                    modifier = Modifier.fillMaxWidth(),
                )
                else -> InkEmptyState(
                    message = "未检索到「${query.trim()}」，换个关键字试试",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        selected?.let { item ->
            DetailSheet(
                item = item,
                neighbors = ArtifactCatalog.neighborsOf(item),
                paths = ArtifactCatalog.pathsFrom(item),
                allusions = LibraryRelations.allusionsOfArtifact(item),
                onJump = { selected = it },
                onOpenGraph = openRelationGraph,
                onOpenAllusion = onOpenAllusion,
                onDismiss = { selected = null },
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
                        text = "检索名物 / 别称 / 本事",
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
        items(categories, key = { it.registrationId }) { category ->
            Chip(
                title = category.displayName,
                count = category.count,
                selected = selectedKey == category.registrationId,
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
    entries: List<ArtifactItemRef>,
    onEntryClick: (ArtifactItemRef) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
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
    val category = ArtifactCatalog.categoryOf(item.registrationId)?.displayName.orEmpty()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(EasternTokens.paper)
            .border(1.dp, EasternTokens.inkDivider, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .semantics { contentDescription = "${item.name}，${item.headline}" },
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = item.name,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EasternTokens.ink,
                    ),
                )
                if (category.isNotBlank()) {
                    Spacer(Modifier.width(10.dp))
                    BasicText(
                        text = category,
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontSize = 11.sp,
                            color = EasternTokens.gold,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            BasicText(
                text = item.headline.ifBlank { item.body },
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
    item: ArtifactItemRef,
    neighbors: List<ArtifactNeighborView>,
    paths: List<ArtifactPathView>,
    allusions: List<LibraryEntryRef>,
    onJump: (ArtifactItemRef) -> Unit,
    onOpenGraph: (ArtifactItemRef) -> Unit,
    onOpenAllusion: (LibraryEntryRef) -> Unit,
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
                .semantics { contentDescription = "${item.name} 详情" },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = item.name,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EasternTokens.ink,
                    ),
                )
                item.reviewTag?.takeIf { it.isNotBlank() }?.let { tag ->
                    Spacer(Modifier.width(10.dp))
                    Badge(text = tag)
                }
            }
            Spacer(Modifier.height(12.dp))
            DetailBody(item = item)

            if (neighbors.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                NeighborRow(neighbors = neighbors, onJump = onJump)
            }
            if (paths.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                PathRow(paths = paths, onJump = onJump)
            }
            if (allusions.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                AllusionRow(allusions = allusions, onOpenAllusion = onOpenAllusion)
            }
            Spacer(Modifier.height(14.dp))
            if (item.name.isBlank()) {
                BasicText(
                    text = "名物名缺载，关系图无法定位",
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = 12.sp,
                        color = EasternTokens.mutedSoft,
                    ),
                )
            } else {
                GraphButton(title = "在关系图中查看") { onOpenGraph(item) }
            }
            Spacer(Modifier.height(8.dp))
            SourceLine(source = item.source, anchor = item.sourceAnchor)
        }
    }
}

@Composable
private fun DetailBody(item: ArtifactItemRef) {
    val category = ArtifactCatalog.categoryOf(item.registrationId)?.displayName.orEmpty()
    if (category.isNotBlank()) FieldLine("类目", category)
    FieldLine("类型", item.type)
    if (item.aliases.isNotEmpty()) FieldLine("别称", item.aliases.joinToString("、"))
    if (item.body.isNotBlank()) {
        Spacer(Modifier.height(6.dp))
        SectionLabel("本事")
        BasicText(
            text = item.body,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = EasternTokens.inkSoft,
            ),
        )
    }
    if (item.detail.isNotBlank()) {
        Spacer(Modifier.height(6.dp))
        SectionLabel("详述")
        BasicText(
            text = item.detail,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = EasternTokens.inkSoft,
            ),
        )
    }
    item.system?.takeIf { it.isNotBlank() }?.let { FieldLine("神谱系统", it) }
    item.duty.takeIf { it.isNotBlank() }?.let { FieldLine("职司", it) }
    item.wuxing?.takeIf { it.isNotBlank() }?.let { FieldLine("五行", it) }
    item.direction?.takeIf { it.isNotBlank() }?.let { FieldLine("方位", it) }
    item.yueLingMonth?.takeIf { it.isNotBlank() }?.let { FieldLine("月令", it) }
    if (item.originCitation.isNotBlank()) FieldLine("史源", item.originCitation)
    item.disambiguation?.takeIf { it.isNotBlank() }?.let { FieldLine("同名消歧", it) }
    item.variantNote?.takeIf { it.isNotBlank() }?.let { FieldLine("异文诸说", it) }
    FieldLine("置信分层", item.tierLabel)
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
private fun Badge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(EasternTokens.goldGlow)
            .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = 11.sp,
                color = EasternTokens.gold,
            ),
        )
    }
}

/** 邻居分桶：同桶邻居可点跳转；解析不到的邻居不出行，不落空壳。 */
@Composable
private fun NeighborRow(
    neighbors: List<ArtifactNeighborView>,
    onJump: (ArtifactItemRef) -> Unit,
) {
    SectionLabel("相关名物")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        neighbors.forEach { bucket ->
            items(bucket.neighbors, key = { it.name }) { node ->
                val target = ArtifactCatalog.resolveName(node.name)
                if (target != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(EasternTokens.goldGlow)
                            .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(16.dp))
                            .clickable { onJump(target) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .semantics { contentDescription = "${node.name}，距 ${node.hops} 跳" },
                    ) {
                        BasicText(
                            text = node.name,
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
    }
}

/** 逐级可达路径：成句展示，点终点名跳转；目标解析不到不落行。 */
@Composable
private fun PathRow(
    paths: List<ArtifactPathView>,
    onJump: (ArtifactItemRef) -> Unit,
) {
    SectionLabel("关系脉络")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        paths.forEach { path ->
            val target = ArtifactCatalog.resolveName(path.target)
            if (target != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(EasternTokens.paperFrost)
                        .border(1.dp, EasternTokens.inkDivider, RoundedCornerShape(14.dp))
                        .clickable { onJump(target) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = path.sentence.ifBlank { path.target },
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = EasternTokens.ink,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    BasicText(
                        text = "${path.length} 跳",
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
}

/** 名物 → 相关典故行：点典故跨页回典故分册直达；关联为空不出行、不落空壳。 */
@Composable
private fun AllusionRow(
    allusions: List<LibraryEntryRef>,
    onOpenAllusion: (LibraryEntryRef) -> Unit,
) {
    SectionLabel("相关典故")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(allusions, key = { it.id }) { node ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(EasternTokens.goldGlow)
                    .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(16.dp))
                    .clickable { onOpenAllusion(node) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                BasicText(
                    text = node.title,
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

/** 关系图直达按钮：暖金描边圆角，复用既有 [RelationActivity]，不外造图形页。 */
@Composable
private fun GraphButton(title: String, onClick: () -> Unit) {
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
private fun SourceLine(source: String, anchor: String?) {
    val anchorText = anchor?.takeIf { it.isNotBlank() }?.let { " · 锚点 $it" }.orEmpty()
    BasicText(
        text = "出处：${source.ifBlank { "无载" }}$anchorText",
        style = TextStyle(
            fontFamily = FontFamily.Serif,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = EasternTokens.mutedSoft,
        ),
    )
}
