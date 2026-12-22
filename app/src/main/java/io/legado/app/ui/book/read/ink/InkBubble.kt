package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.bubble.contract.PERSON_LINK_PREFIX
import io.legado.app.help.bubble.BubbleCandidate
import io.legado.app.help.bubble.BubbleContent
import io.legado.app.help.bubble.BubbleKind
import io.legado.app.help.data.PackMissingHints
import io.legado.app.help.person.PersonDirectory
import io.legado.app.model.ReadBook
import io.legado.app.ui.components.HalfSheetFallback
import io.legado.app.ui.components.HalfSheetMapper
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.model.SkinPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * 字 / 词 / 典故 / 人名 / 地名 / 年号 / 干支 / 朔望 统一气泡（切片-02 §3 各类型字段 +
 * 切片-04 §1 Bubble：撕边纸片 + 金边 + spring 注入 + 义项切换点；变体结构不同、容器统一）。
 *
 * 视觉口径：绢帛磨砂纸片（[frostedSurface]）+ 1px 暖金边 + 圆角；入场走弹簧进入件
 * [rememberSpringEnter] / [springEnter]（透明度、缩放、上浮位移由进度派生，不再手写 Animatable+tween）；
 * 颜色只取 [ComponentTokens] 与 [LocalSkin.current.palette]，不套 MaterialTheme、不用默认 ripple / elevation，
 * 按压反馈由 [InkIconButton] 内部朱砂墨触封装。
 *
 * 定位口径（切片-02 §4 位置铁律）：气泡在原文上方 8dp、箭头对准原字水平中心，
 * 上方超界由 [BubblePlacer] 自动翻到下方；本组件在自身约束内测量尺寸后算出定位偏移，
 * 尖角按定位结果决定朝上 / 朝下与本地横坐标。不遮当前句；滚动 / 翻页 / 点空白关闭由
 * 宿主遮罩层负责，本组件是纯覆盖层，不触碰正文滚动状态，关闭后阅读位置 / 下划线一字不差。
 *
 * @param content  C2 冻结气泡内容协议（唯一数据结构，UI 不分别处理各 Provider 数据类）。
 * @param anchor   原字屏幕锚点（水平中心 + 所在句行边界），供定位与尖角对准。
 * @param onAction 动作分发回调；宿主缺省接 [InkActionDispatcher.dispatch]。
 * @param onCandidateSelected 候选切换回调；回传整条候选，重查用其 query（不带括号装饰），展示用 display。
 * @param onDismiss 点空白 / 关闭气泡回调；宿主据此清掉气泡状态，不留残余。
 * @param onFallback 兜底入口回调（"web" 联网检索 / "notebook" 生字本），非导航动作。
 */
@Composable
fun InkBubble(
    content: BubbleContent,
    anchor: BubbleAnchor,
    onAction: (Action) -> Unit,
    onCandidateSelected: (BubbleCandidate) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onFallback: (String) -> Unit = {},
) {
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        // BoxWithConstraintsScope 只暴露 maxWidth/maxHeight（Dp）；定位锚点与 BubblePlacer 全按 px 口径，
        // 故经 density 转 px。旧版臆造的 maxWidthPx/maxHeightPx 在此作用域不存在，会编译失败。
        val viewW = with(density) { maxWidth.toPx() }
        val viewH = with(density) { maxHeight.toPx() }
        var bubbleSize by remember { mutableStateOf(IntSize.Zero) }

        // 气泡与原字间距：8dp 取组件库 bubbleGap token，不在本件内联裸 dp（间距阶梯统一收口，便于整站调呼吸）。
        val gapPx = with(density) { ComponentTokens.bubbleGap.toPx() }
        // 底部保留高度：底栏 60dp 属阅读壳布局常量，沿用 InkTokens.BOTTOM_BAR_HEIGHT（非取色项，皮肤色板不覆盖壳层高度）。
        val bottomReservedPx = with(density) { InkTokens.BOTTOM_BAR_HEIGHT.toPx() }
        // 气泡左右离屏边最小间距：12dp 取 spaceLg 阶梯档，避免边距值在各组件间各写一份。
        val marginPx = with(density) { ComponentTokens.spaceLg.toPx() }

        // 测量出自家宽高后再定位：尖角对字心、上方超界翻下方、不遮当前句，全部收口在 [BubblePlacer]。
        val placement = remember(anchor, bubbleSize, viewW, viewH) {
            BubblePlacer.place(
                anchor = anchor,
                bubbleW = bubbleSize.width.toFloat().coerceAtLeast(1f),
                bubbleH = bubbleSize.height.toFloat().coerceAtLeast(1f),
                viewW = viewW,
                viewH = viewH,
                gapPx = gapPx,
                topSafePx = 0f,
                bottomReservedPx = bottomReservedPx,
                marginPx = marginPx,
            )
        }

        Box(
            modifier = Modifier.offset {
                IntOffset(placement.x.roundToInt(), placement.y.roundToInt())
            },
        ) {
            BubbleCard(
                content = content,
                placement = placement,
                onAction = onAction,
                onCandidateSelected = onCandidateSelected,
                onFallback = onFallback,
                modifier = Modifier.onSizeChanged { bubbleSize = it },
            )
        }
    }

    // 半屏详情 Sheet：独立窗口覆盖层，不滚动正文；关闭后阅读位置 / 下划线状态一字不差。
    // 整颗气泡的关闭由宿主手势遮罩在点空白 / 翻页 / 滚动时调 [onDismiss]；
    // 本组件不自行消费关闭回调，避免与宿主手势层重复判点。
}

@Composable
private fun BubbleCard(
    content: BubbleContent,
    placement: BubblePlacement,
    onAction: (Action) -> Unit,
    onCandidateSelected: (BubbleCandidate) -> Unit,
    onFallback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 入场弹簧：进度驱动 alpha/缩放/上浮位移，规格走组件库进入件；不再手写 Animatable + 固定时长 tween。
    val enter = rememberSpringEnter(visible = true)

    // 候选循环状态：气泡内容（候选列表）切换后回到首个候选；空列表不出切换行。
    val cycle = remember(content) { CandidateCycle(content.candidates) }
    var sheetOpen by remember(content) { mutableStateOf(false) }

    // X67：查典半屏（释义卡）独立状态，与既有详情半屏互不抢占；查询走 InkLexiconBridge 唯一数据层。
    var lexiconSheetOpen by remember(content) { mutableStateOf(false) }

    // X67：引文出处判定；句段不足 / 台账未登记时落 Unattributed，页面不渲染硬标。
    var quoteOutcome by remember(content.token) { mutableStateOf<QuoteOutcome?>(null) }
    LaunchedEffect(content.token) {
        quoteOutcome = withContext(Dispatchers.Default) {
            runCatching { InkLexiconBridge.attribute(content.token) }.getOrNull()
        }
    }

    // Q-799 人物出场摘要：首帧先占位（不读表、不阻塞气泡入场），后台协程算完回主线程回填；
    // personId 取既有 OpenPerson 动作携带的主键，为空说明档案未命中，落兜底态不凭姓名猜身份。
    val openPerson = content.actions.firstOrNull { it is Action.OpenPerson } as? Action.OpenPerson
    var summaryText by remember(content.token) { mutableStateOf("出场统计加载中") }
    var summaryEnabled by remember(content.token) { mutableStateOf(false) }

    LaunchedEffect(content.token, openPerson?.personId) {
        val pid = openPerson?.personId?.takeIf { it.isNotBlank() }
        if (pid == null) {
            // personId 空：无档案主键可查，直接兜底不可点，不进读表分支。
            summaryText = "暂无出场统计"
            summaryEnabled = false
            return@LaunchedEffect
        }
        val stats = withContext(Dispatchers.Default) {
            // 读表离主线程：出场表自持锁纯读；整段 runCatching 收敛异常，不抛穿渲染层。
            runCatching {
                val bookUrl = ReadBook.book?.bookUrl.orEmpty()
                // 当前书不可定位：空串不拿去做 bookId 匹配，直接落兜底。
                if (bookUrl.isEmpty()) return@runCatching null
                val records = PersonDirectory.appearancesOf(pid)
                // 表空（该人物无任何出场记录）：无统计可显，落兜底不可点。
                if (records.isEmpty()) return@runCatching null
                // N 按当前书过滤计数：覆盖键是 bookId + chapterId（每人每章最多一条），
                // 故 count 得到的是「本书章数」而非出场次数，量词用「章」不用「次」。
                val n = records.count { it.bookId == bookUrl }
                // M 取真值共现人数：只计数接口不构造 Pair 列表、不排序、不做 999 封顶截断。
                val m = PersonDirectory.coAppearedCount(pid)
                n to m
            }.getOrNull()
        }
        if (stats == null) {
            summaryText = "暂无出场统计"
            summaryEnabled = false
        } else {
            summaryText = "本书出现 ${stats.first} 章 · 同现 ${stats.second} 人"
            summaryEnabled = true
        }
    }

    val arrowLocalX = (placement.arrowX - placement.x).roundToInt()
    // 气泡表面（底 / 边 / 文字 / 金饰）随当前皮肤色板；不另立第二套色值。色板字段为 ARGB Long，经 Color(...) 转 Compose Color。
    val palette = LocalSkin.current.palette
    val accent = variantAccent(content.kind, palette)

    Column(modifier = modifier.springEnter(enter)) {
        // 翻到下方时，尖角在气泡顶部（朝上指回原字）。
        if (!placement.above) {
            ArrowRow(above = false, localArrowX = arrowLocalX)
        }

        Box {
            Column(
                modifier = Modifier
                    .frostedSurface(RoundedCornerShape(ComponentTokens.bubbleRadius))
                    // 描边宽度取 borderWidth 发丝档（1dp），金边色取皮肤 gold1；圆角半径取 bubbleRadius token。
                    .border(ComponentTokens.borderWidth, Color(palette.gold1), RoundedCornerShape(ComponentTokens.bubbleRadius))
                    // 卡片内边距：横向 spaceLg、纵向 spaceMd，间距走阶梯档不在此内联裸 dp。
                    .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceMd),
                // 卡片内各行间隔：spaceSm 档，呼吸感与全站卡片一致。
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
            ) {
                // 注音栏：无读音数据时整行隐藏，不猜读音、不留空白占位行。
                if (!content.phonetic.isNullOrBlank()) {
                    BasicText(
                        text = content.phonetic.trim(),
                        style = TextStyle(
                            fontFamily = InkFonts.composeSansFamily,
                            fontSize = ComponentTokens.fontSize10,
                            // 注音小字属次阶文字，取 textSecondary，不与标题墨色抢层级。
                            color = ComponentTokens.textSecondary,
                        ),
                    )
                }

                // 标题行：加粗墨色 headline，右侧变体标签（字 / 词 / 人名 / 地名…）。
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        text = content.headline.ifBlank { content.token },
                        style = TextStyle(
                            fontFamily = InkFonts.composeTitleFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = ComponentTokens.fontSize14,
                            // 标题正文墨色取 textPrimary，层级最高。
                            color = ComponentTokens.textPrimary,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    BasicText(
                        text = content.kind,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = ComponentTokens.fontSize10,
                            // 变体标签强调色由 variantAccent 分派：人名朱砂 accent，词 / 典故 / 地名金饰 gold1，其余墨色。
                            color = accent,
                        ),
                    )
                }

                // 候选切换行（切片-02 §4：顶部一行「还有 N 种解释」，点击循环）。
                if (cycle.hasCandidates()) {
                    InkIconButton(onClick = {
                        val picked = cycle.next()
                        // 回传整条候选：宿主重查走 query（裸词），展示走 display（带括号装饰）。
                        if (picked != null) onCandidateSelected(picked)
                    }) {
                        BasicText(
                            text = candidateLabel(cycle),
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = ComponentTokens.fontSize12,
                                // 候选引导文案走金饰 gold1，与可点金钮语义一致。
                                color = Color(palette.gold1),
                            ),
                            // 按钮内边距：横 spaceSm、纵 spaceXs，按阶梯档取值。
                            modifier = Modifier.padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
                        )
                    }
                }

                // 分隔细线：取 colorDivider 发丝分隔色，不复制半透明金色（分隔线语义统一收口）。
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = ComponentTokens.spaceXs),
                ) {
                    drawLine(
                        color = ComponentTokens.colorDivider,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = ComponentTokens.borderWidth.toPx(),
                    )
                }

                // 气泡内 2~3 行解释；body 缺省回退 detail，不出空气泡。
                BasicText(
                    text = resolveBody(content),
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = ComponentTokens.fontSize13,
                        // 正文释义为次阶文字，取 textSecondary；lineHeight 保持原版 19sp 行高口径。
                        color = ComponentTokens.textSecondary,
                        lineHeight = ComponentTokens.lineHeight19,
                    ),
                )

                // 出处标注：每条数据必须带来源与版本（数据可信 = 命）。
                if (content.source.isNotBlank()) {
                    BasicText(
                        text = sourceAnnotated(content.source),
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = ComponentTokens.fontSize10,
                            // 出处脚注为最次阶文字，取 textSecondary，不压过释义正文。
                            color = ComponentTokens.textSecondary,
                        ),
                    )
                }

                // X67：引文出处行；不可考态不出文字，无出处不硬标。
                quoteOutcome?.let { outcome ->
                    QuoteAttributionRow(outcome)
                }

                // Q-799 人物出场摘要行：独立 View，仅人物气泡渲染；点击复用既有 onAction 通道
                // （与动作 chip 同一回调 → InkActionDispatcher.dispatch → PersonDetailActivity），不另造跳转。
                if (content.kind == BubbleKind.PERSON) {
                    PersonSummaryRow(
                        text = summaryText,
                        enabled = summaryEnabled,
                        onClick = { openPerson?.let { onAction(it) } },
                    )
                }

                // 动作 chips + 兜底入口；动作无可接通消费方时置灰不可点。
                val fallbackChips = buildList {
                    if (content.allowWebSearch) add("联网" to "web")
                    if (content.allowNotebook) add("生字本" to "notebook")
                }
                val hasDetail = content.detail.isNotBlank()
                // X67：字 / 词 / 典故 / 未识四类气泡出「查典」入口；人物 / 地名 / 纪年 / 干支 / 朔望不走字词典。
                val showLexicon = content.kind in LEXICON_KINDS

                if (content.actions.isNotEmpty() || fallbackChips.isNotEmpty() || hasDetail || showLexicon) {
                    Row(
                        // 动作行与上方释义的间隔取 spaceXs；chip 之间横距 spaceMd。
                        modifier = Modifier.padding(top = ComponentTokens.spaceXs),
                        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        content.actions.forEach { action ->
                            ActionChip(
                                label = actionLabel(action),
                                enabled = InkActionDispatcher.canDispatch(action),
                                onClick = { onAction(action) },
                            )
                        }
                        if (showLexicon) {
                            ActionChip(label = "查典", enabled = true) { lexiconSheetOpen = true }
                        }
                        fallbackChips.forEach { (label, kind) ->
                            ActionChip(label = label, enabled = true) { onFallback(kind) }
                        }
                        if (hasDetail) {
                            ActionChip(label = "详情 ›", enabled = true) { sheetOpen = true }
                        }
                    }
                }
            }
        }

        // 在原文上方时，尖角在气泡底部（朝下指回原字）。
        if (placement.above) {
            ArrowRow(above = true, localArrowX = arrowLocalX)
        }
    }

    // 半屏详情 Sheet：复用统一 [InkHalfSheet]，按 kind 分派人物 / 字词两套固定顺序；
    // 纯覆盖层，不滚动正文；关闭后阅读位置 / 下划线状态一字不差（切片-11 §5.4）。
    val halfSheetModel = remember(content) { HalfSheetMapper.build(content) }
    InkHalfSheet(
        visible = sheetOpen,
        onDismiss = { sheetOpen = false },
        dialog = true,
        title = content.headline.ifBlank { content.token },
        source = content.source,
        model = halfSheetModel,
        onLinkSelected = { query ->
            // 分区行点击：候选回传裸 query 交宿主按候选重查；person:<主键> 为同场人物行，
            // 复用既有 OpenPerson 动作通道派人物详情，不另造跳转分支。
            content.candidates.firstOrNull { it.query == query }?.let { picked ->
                if (query.startsWith(PERSON_LINK_PREFIX)) {
                    val pid = query.removePrefix(PERSON_LINK_PREFIX).takeIf { it.isNotBlank() }
                    onAction(Action.OpenPerson(picked.display, pid))
                } else {
                    onCandidateSelected(picked)
                }
            }
        },
        content = { BubbleRawDetail(content = content) },
    )

    // X67：查典释义半屏。数据与呈现全部走 [LexiconLookupPanel] / [InkLexiconBridge]，
    // 与发现页「字典」条目页面同一套；未收录时「去数据馆补齐」发数据馆事件，不另造跳转。
    InkHalfSheet(
        visible = lexiconSheetOpen,
        onDismiss = { lexiconSheetOpen = false },
        dialog = true,
        title = "查典 · ${content.token}",
        source = content.source,
        content = {
            LexiconLookupPanel(
                initialQuery = content.token,
                onSupplement = {
                    PackMissingHints.requestOpenDataStore(
                        packId = null,
                        reason = "「${content.token}」本地未收录，待数据馆补齐",
                    )
                },
            )
        },
    )
}

/**
 * 自定义内容槽：地名 / 纪年 / 干支 / 朔望 / 未识等不在 §5.2 / §5.3 两套固定顺序内的
 * 气泡，原样展示拼音 + detail（缺省回退 body）；不另造分区模型，出处脚注由 [InkHalfSheet] 统一渲染。
 */
@Composable
private fun BubbleRawDetail(content: BubbleContent) {
    // 条目纵向间隔 spaceMd，与气泡正文行距口径一致。
    Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        if (!content.phonetic.isNullOrBlank()) {
            BasicText(
                text = content.phonetic.trim(),
                style = TextStyle(
                    fontFamily = InkFonts.composeSansFamily,
                    fontSize = ComponentTokens.fontSize12,
                    // 注音小字次阶，取 textSecondary。
                    color = ComponentTokens.textSecondary,
                ),
            )
        }
        val lines = content.detail.ifBlank { content.body }
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) {
            BasicText(
                text = HalfSheetFallback.MISSING_TEXT,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize14,
                    // 无载兜底文案仍属次阶，取 textSecondary，不冒充正文墨色。
                    color = ComponentTokens.textSecondary,
                ),
            )
        } else {
            lines.forEach { line ->
                BasicText(
                    text = line,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = ComponentTokens.fontSize14,
                        // 半屏正文墨色取 textPrimary；lineHeight 保持原版 22sp 行高口径。
                        color = ComponentTokens.textPrimary,
                        lineHeight = ComponentTokens.lineHeight22,
                    ),
                )
            }
        }
    }
}

/** 出处串：`#编号`（CBDB Person ID 等）走等宽角色；无 `#` 时整段原样返回，不出空白态。 */
private fun sourceAnnotated(source: String): AnnotatedString = buildAnnotatedString {
    append("出处 · ")
    val hash = source.indexOf('#')
    if (hash < 0) {
        append(source)
        return@buildAnnotatedString
    }
    append(source.substring(0, hash))
    withStyle(SpanStyle(fontFamily = InkFonts.composeMonoFamily)) {
        append(source.substring(hash))
    }
}

@Composable
private fun ActionChip(label: String, enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    InkIconButton(
        onClick = onClick,
        enabled = enabled,
        // 禁用态整体压淡：走 disabledAlpha 30% 档，文字另取三级灰褐 textTertiary，双保险避免禁用件仍像可点。
        modifier = Modifier.alpha(if (enabled) 1f else ComponentTokens.disabledAlpha),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize12,
                // 可点金饰 gold1；禁用回落 textTertiary，不借次阶墨色冒充可用态。
                color = if (enabled) Color(palette.gold1) else ComponentTokens.textTertiary,
            ),
            // chip 内边距：横 spaceMd、纵 spaceSm。
            modifier = Modifier.padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
        )
    }
}

/**
 * Q-799 人物气泡出场摘要行：独立可点 View（不与既有正文 / 出处拼串）。
 *
 * 文案由宿主协程回填：加载中 / 兜底态 [enabled] = false，文字走 tertiary 置灰不可点；
 * 可点态文字走金饰色。点击只转发既有 [onAction] 通道，跳转路由与 extra 口径完全复用
 * 既有动作 chip，本组件不持有 Context、不构造 Intent。
 */
@Composable
private fun PersonSummaryRow(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 可点判定单点定义：点击使能与读屏播报同源，避免两处判断漂移；
    // 本组件 onClick 为非空 lambda，动作是否存在已由宿主 summaryEnabled 收敛（openPerson 为空即不可点）。
    val clickable = enabled
    val palette = LocalSkin.current.palette
    InkIconButton(
        onClick = onClick,
        enabled = clickable,
        modifier = modifier
            // 禁用态整体压淡：走 disabledAlpha 30% 档，与动作 chip 同口径。
            .alpha(if (enabled) 1f else ComponentTokens.disabledAlpha)
            .semantics {
                // 可点态播报动作目标；不可点态如实播报当前状态文案（加载中/暂无统计），不播报不可执行的动作。
                contentDescription = if (clickable) "查看人物档案" else text
            },
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize12,
                // 可点金饰 gold1；禁用三级灰褐 textTertiary。
                color = if (enabled) Color(palette.gold1) else ComponentTokens.textTertiary,
            ),
            // 摘要行内边距：横 spaceSm、纵 spaceXs。
            modifier = Modifier.padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        )
    }
}

@Composable
private fun ArrowRow(above: Boolean, localArrowX: Int) {
    // 尖角宽 / 高取组件库箭头 token（bubbleArrowWidth / bubbleArrowHeight），不内联裸 dp。
    val arrowW = ComponentTokens.bubbleArrowWidth
    val arrowH = ComponentTokens.bubbleArrowHeight
    // 尖角路径复用：单组合槽位内 reset 后重建，避免每次重绘新建 Path。
    val path = remember { Path() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(arrowH),
    ) {
        Canvas(
            modifier = Modifier
                .offset {
                    IntOffset(localArrowX - arrowW.roundToPx() / 2, 0)
                }
                .size(arrowW, arrowH),
        ) {
            val w = arrowW.toPx()
            val h = arrowH.toPx()
            path.reset()
            if (above) {
                // 尖角朝下（气泡在原文上方）
                path.moveTo(0f, 0f)
                path.lineTo(w, 0f)
                path.lineTo(w / 2f, h)
            } else {
                // 尖角朝上（气泡翻到原文下方）
                path.moveTo(0f, h)
                path.lineTo(w, h)
                path.lineTo(w / 2f, 0f)
            }
            path.close()
            // 尖角填色取绢帛面 bgSurface，与气泡磨砂面同色系，不另配浮层色。
            drawPath(path, ComponentTokens.bgSurface)
        }
    }
}

/** X67：可进字词典查询的气泡类型；其余类型（人名 / 地名 / 纪年 / 干支 / 朔望）走各自专用通道。 */
private val LEXICON_KINDS = setOf(BubbleKind.CHAR, BubbleKind.WORD, BubbleKind.ALLUSION, BubbleKind.MISSING)

/** 变体强调色：人名朱砂保留；典故 / 词 / 地名金饰随预设，其余墨色随预设。容器结构统一，只换强调色。 */
private fun variantAccent(kind: String, palette: SkinPalette): Color = when (kind) {
    // 人名朱砂取皮肤 accent 槽；词 / 典故 / 地名取金饰 gold1；其余回落正文墨色 textPrimary。
    BubbleKind.PERSON -> Color(palette.accent)
    BubbleKind.ALLUSION, BubbleKind.WORD -> Color(palette.gold1)
    BubbleKind.PLACE -> Color(palette.gold1)
    else -> ComponentTokens.textPrimary
}

private fun actionLabel(action: Action): String = when (action) {
    is Action.OpenMap -> "地图"
    is Action.OpenPerson -> "人物"
    is Action.OpenTimeline -> "纪年"
    is Action.OpenRelation -> "关系"
    is Action.OpenArtifact -> "名物"
}

private fun resolveBody(content: BubbleContent): String {
    // 正文 / 详情双空时落无载占位文案，不出空气泡解释行（C3 不空屏兜底）。
    if (content.kind == BubbleKind.MISSING) {
        return content.body.ifBlank { HalfSheetFallback.MISSING_TEXT }
    }
    return content.body.ifBlank { content.detail }.ifBlank { HalfSheetFallback.MISSING_TEXT }
}
