package io.legado.app.ui.codex

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.model.bookshelf.BundledBookCatalog
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.config.backuptool.BackupToolPanelHost
import io.legado.app.ui.config.backuptool.BackupToolRoute
import io.legado.app.ui.config.diag.DiagnosticPanelHost
import io.legado.app.ui.config.diag.DiagnosticPanelRoute
import io.legado.app.ui.config.readercore.ReaderCorePanelHost
import io.legado.app.ui.config.readercore.ReaderCorePanelRoute
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.main.library.LibraryCatalog
import io.legado.app.ui.main.library.LibraryMode
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 法典（器谱二级页）：设置页内嵌的馆藏总目浏览层。
 *
 * 〔口径〕
 *  - 三分组：典籍（内置公版书目）/ 术语（字典训释种子）/ 章法（阅读核心注册能力）；
 *    条目全部取真实资产或内核索引，不在本页编造条目。
 *  - 数据兜底：任一组装载异常 / 资产缺件都回落空列表，页面落 [InkEmptyState] 可读提示，
 *    不留白页、不抛异常到宿主；检索只做归一化包含匹配。
 *  - 视觉：绢帛底 / 墨字 / 暖金描边 / 茶玻遮罩，颜色只取 [LocalSkin] 当前皮肤色板，
 *    圆角与间距取 [ComponentTokens]；版式与 X71 馆藏页同套卡片与分组件，不另造第二套视觉。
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

    // 章法直达：在场面板条目（非空即面板盖在法典页上）；路由解析失败落可读提示，不留白、不外抛。
    var activeRule by remember { mutableStateOf<CodexEntry?>(null) }
    var ruleError by remember { mutableStateOf<String?>(null) }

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

    // 章法条目点击：按归族路由打开既有面板 host；条目缺族 / 缺路由 id 时落可读提示，不崩。
    fun openRule(entry: CodexEntry) {
        val family = entry.family
        val routeId = entry.routeId
        if (family == null || routeId.isNullOrBlank()) {
            ruleError = "「${entry.title}」未登记面板路由，暂无法直达"
            activeRule = null
            return
        }
        ruleError = null
        activeRule = entry
    }

    // 返回优先级：面板在场先摘面板子树（法典页分组 / 检索状态保留）；面板关闭才回上一级。
    BackHandler(enabled = activeRule != null || ruleError != null) {
        activeRule = null
        ruleError = null
    }

    val enter = rememberSpringEnter(visible = true)
    val palette = LocalSkin.current.palette

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .springEnter(enter),
    ) {
        Column(Modifier.fillMaxSize()) {
            CodexTopBar(
                title = "法典",
                count = source.size,
                onBack = onBack,
            )
            Spacer(Modifier.height(ComponentTokens.spaceLg))
            CodexSearchField(
                query = query,
                onQueryChange = { query = it },
            )
            Spacer(Modifier.height(ComponentTokens.spaceLg))
            CodexGroupTabs(
                selected = group,
                counts = mapOf(
                    CodexGroup.CANON to canonEntries.size,
                    CodexGroup.TERM to termEntries.size,
                    CodexGroup.RULE to ruleEntries.size,
                ),
                onSelect = { group = it },
            )
            Spacer(Modifier.height(ComponentTokens.spaceLg))
            when {
                shown.isNotEmpty() -> CodexEntryList(entries = shown, onOpenRule = ::openRule)
                else -> InkEmptyState(
                    message = group.emptyMessage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }

        // 章法面板叠渲染：条目非空即盖在法典页上；onBack 只摘面板，退回法典页原位。
        activeRule?.let { rule ->
            CodexRulePanelOverlay(rule = rule, onBack = { activeRule = null })
        }
        ruleError?.let { message ->
            CodexMessageOverlay(message = message, onBack = { ruleError = null })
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

/** 章法面板归族：决定条目点击分发到哪一族既有 host；与三族路由枚举一一对应。 */
private enum class RuleFamily { READER_CORE, BACKUP_TOOL, DIAGNOSTIC }

/**
 * 法典条目只读视图：主标题 / 一行副题 / 出处标注。
 *
 * 典籍 / 术语条目 [routeId] / [family] 为 null（纯浏览展示）；章法条目携带稳定路由 id 与归族，
 * 点击经 [RuleFamily] 分发到既有面板 host，不在法典页内新造面板。
 */
private data class CodexEntry(
    val title: String,
    val subtitle: String,
    val footnote: String,
    val routeId: String? = null,
    val family: RuleFamily? = null,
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

/**
 * 章法：阅读核心注册能力（三族面板路由清单），条目标题 / 摘要 / 检索别名 + 归族与稳定路由 id。
 *
 * 三族与 [RuleFamily] 一一对应：阅读核心族 [ReaderCorePanelRoute]、备份工具族 [BackupToolRoute]、
 * 诊断族 [DiagnosticPanelRoute]；条目名 / id / 摘要 / 别名全部回源枚举，不在法典页编造。
 */
private fun loadRules(): List<CodexEntry> = runCatching {
    ReaderCorePanelRoute.entries.map { route ->
        CodexEntry(
            title = route.title,
            subtitle = route.summary,
            footnote = route.keywords.joinToString(" / "),
            routeId = route.id,
            family = RuleFamily.READER_CORE,
        )
    } + BackupToolRoute.entries.map { route ->
        CodexEntry(
            title = route.title,
            subtitle = route.summary,
            footnote = route.keywords.joinToString(" / "),
            routeId = route.id,
            family = RuleFamily.BACKUP_TOOL,
        )
    } + DiagnosticPanelRoute.entries.map { route ->
        CodexEntry(
            title = route.title,
            subtitle = route.summary,
            footnote = route.keywords.joinToString(" / "),
            routeId = route.id,
            family = RuleFamily.DIAGNOSTIC,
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
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "codex-back-press",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "codex-back-scale",
    )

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
                .border(
                    ComponentTokens.borderWidth,
                    Color(palette.strokeHairline),
                    RoundedCornerShape(ComponentTokens.bubbleRadius),
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onBack,
                )
                .semantics { contentDescription = "返回" },
            contentAlignment = Alignment.Center,
        ) {
            if (overlayAlpha > 0f) {
                Box(
                    Modifier.matchParentSize()
                        .background(Color(palette.gold1).copy(alpha = 0.10f * overlayAlpha)),
                )
            }
            BasicText(
                text = "‹",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 20.sp,
                    color = Color(palette.textPrimary),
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
                color = Color(palette.textPrimary),
            ),
        )
        Spacer(Modifier.weight(1f))
        BasicText(
            text = "共 $count 条",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
                color = Color(palette.textTertiary),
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
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceXl)
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .background(Color(palette.paperRaised))
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.bubbleRadius),
            )
            .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceMd),
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
                color = Color(palette.textPrimary),
            ),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    BasicText(
                        text = "检索典籍 / 字头 / 章法",
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 13.sp,
                            color = Color(palette.textTertiary),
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
            .padding(horizontal = ComponentTokens.spaceXl),
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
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
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "codex-chip-press",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "codex-chip-scale",
    )

    val background = if (selected) Color(palette.glowWarm) else Color(palette.paperRaised)
    val stroke = Color(palette.strokeHairline)
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(background)
            .border(
                ComponentTokens.borderWidth,
                stroke,
                RoundedCornerShape(ComponentTokens.buttonRadius),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceSm)
            .semantics { contentDescription = "$title，$count 条" },
    ) {
        if (overlayAlpha > 0f) {
            Box(
                Modifier.matchParentSize()
                    .background(Color(palette.gold1).copy(alpha = 0.10f * overlayAlpha)),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = title,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    color = if (selected) Color(palette.gold1) else Color(palette.textPrimary),
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
            )
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            BasicText(
                text = count.toString(),
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 11.sp,
                    color = Color(palette.textTertiary),
                ),
            )
        }
    }
}

// ─────────────────────────── 条目列表 ───────────────────────────

@Composable
private fun ColumnScope.CodexEntryList(entries: List<CodexEntry>, onOpenRule: (CodexEntry) -> Unit) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(horizontal = ComponentTokens.spaceXl),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg),
    ) {
        items(entries, key = { "${it.title}::${it.subtitle}" }) { entry ->
            CodexEntryCard(
                entry = entry,
                onClick = { if (entry.family != null) onOpenRule(entry) },
            )
        }
    }
}

@Composable
private fun CodexEntryCard(entry: CodexEntry, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "codex-card-press",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "codex-card-scale",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised))
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.cardRadius),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(ComponentTokens.spaceLg)
            .semantics { contentDescription = "${entry.title}，${entry.subtitle}" },
    ) {
        if (overlayAlpha > 0f) {
            Box(
                Modifier.matchParentSize()
                    .background(Color(palette.gold1).copy(alpha = 0.10f * overlayAlpha)),
            )
        }
        Column {
            BasicText(
                text = entry.title,
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(palette.textPrimary),
                ),
            )
            Spacer(Modifier.height(ComponentTokens.spaceSm))
            BasicText(
                text = entry.subtitle,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 12.sp,
                    color = Color(palette.textSecondary),
                ),
            )
            if (entry.footnote.isNotBlank()) {
                Spacer(Modifier.height(ComponentTokens.spaceXs))
                BasicText(
                    text = entry.footnote,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 11.sp,
                        color = Color(palette.textTertiary),
                    ),
                )
            }
        }
    }
}

// ─────────────────────────── 章法面板直达 ───────────────────────────

/**
 * 章法面板叠层：按 [RuleFamily] 分发到三族既有面板 host，不新造第二套面板。
 *
 * 归族依据：READER_CORE → [ReaderCorePanelHost]（[ReaderCorePanelRoute]）；
 * BACKUP_TOOL → [BackupToolPanelHost]（[BackupToolRoute]）；DIAGNOSTIC →
 * [DiagnosticPanelHost]（[DiagnosticPanelRoute]）。host 签名均为 `(route, onBack)`，
 * 与 B3 设置页注册行挂载口径一致。路由 id 在族内反查落空时落 [UnknownPanelBody] 可读提示。
 */
@Composable
private fun CodexRulePanelOverlay(rule: CodexEntry, onBack: () -> Unit) {
    val palette = LocalSkin.current.palette
    val enter = rememberSpringEnter(visible = true)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .springEnter(enter),
    ) {
        Column(Modifier.fillMaxSize()) {
            PanelReturnRow(onBack = onBack)
            val routeId = rule.routeId.orEmpty()
            when (rule.family) {
                RuleFamily.READER_CORE -> ReaderCorePanelRoute.byId(routeId)?.let { route ->
                    ReaderCorePanelHost(route = route, onBack = onBack)
                } ?: UnknownPanelBody(title = rule.title)

                RuleFamily.BACKUP_TOOL -> BackupToolRoute.byId(routeId)?.let { route ->
                    BackupToolPanelHost(route = route, onBack = onBack)
                } ?: UnknownPanelBody(title = rule.title)

                RuleFamily.DIAGNOSTIC -> DiagnosticPanelRoute.byId(routeId)?.let { route ->
                    DiagnosticPanelHost(route = route, onBack = onBack)
                } ?: UnknownPanelBody(title = rule.title)

                null -> UnknownPanelBody(title = rule.title)
            }
        }
    }
}

/** 面板内返回行：‹ 返回法典；点击只摘面板子树，法典页分组与检索状态保留。 */
@Composable
private fun PanelReturnRow(onBack: () -> Unit) {
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "codex-return-press",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "codex-return-scale",
    )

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
                .border(
                    ComponentTokens.borderWidth,
                    Color(palette.strokeHairline),
                    RoundedCornerShape(ComponentTokens.bubbleRadius),
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onBack,
                )
                .semantics { contentDescription = "返回法典" },
            contentAlignment = Alignment.Center,
        ) {
            if (overlayAlpha > 0f) {
                Box(
                    Modifier.matchParentSize()
                        .background(Color(palette.gold1).copy(alpha = 0.10f * overlayAlpha)),
                )
            }
            BasicText(
                text = "‹",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 20.sp,
                    color = Color(palette.textPrimary),
                ),
            )
        }
        Spacer(Modifier.width(ComponentTokens.spaceLg))
        BasicText(
            text = "返回法典",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 14.sp,
                color = Color(palette.textSecondary),
            ),
        )
    }
}

/** 未知 / 未登记路由兜底：不空壳、不崩，说明该条目面板无法打开。 */
@Composable
private fun UnknownPanelBody(title: String) {
    InkEmptyState(
        message = "「$title」面板路由未登记，暂无法直达",
        modifier = Modifier.fillMaxWidth(),
        compact = true,
    )
}

/** 路由解析失败提示叠层：可读文案 + 返回行，关闭后回到法典页。 */
@Composable
private fun CodexMessageOverlay(message: String, onBack: () -> Unit) {
    val palette = LocalSkin.current.palette
    val enter = rememberSpringEnter(visible = true)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .springEnter(enter),
    ) {
        Column(Modifier.fillMaxSize()) {
            PanelReturnRow(onBack = onBack)
            InkEmptyState(
                message = message,
                modifier = Modifier.fillMaxWidth(),
                compact = true,
            )
        }
    }
}
