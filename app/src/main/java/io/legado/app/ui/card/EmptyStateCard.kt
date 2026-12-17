package io.legado.app.ui.card

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EmptyAction
import io.legado.app.ui.components.emptyActionVisible
import io.legado.app.ui.components.offlineBookCountText
import io.legado.app.ui.components.rememberInkGesture
import io.legado.app.ui.components.resolveEmptyRecommendations
import io.legado.app.ui.components.resolveEventsAllowed
import io.legado.app.ui.components.contract.ComponentVisualState

/**
 * 空状态卡变体（切片-25「十一、空状态卡」三分支逐字落地，口径已按规格原文纠正）。
 *
 * - [EmptyShelf]：书脊线稿 96dp 居中（R-V-1390）+ 「还没有书」竖排 18sp 墨色 + 12sp 云灰引导 + 暖金按钮「去发现页看看」圆角 20。
 * - [NotFound]：淡暖金金点 + 三行真实推荐书名（候选为空回落搜索引导语，不伪造书名）+ 「去书架翻翻」出口键；适用：检索无结果时给替代出口。
 * - [Offline]：朱砂断环（顶部 6° 断口，描边不闭合）+ 「本地已有 N 本书可离线阅读」（N 为宿主实时统计值）+ 独立重试键；适用：断网但本地有缓存。
 *
 * 外形 / 阴影 / 圆角 / 颗粒全部走 [CardBase] 基座，色值只取 [CardTokens]；
 * 图标为 [Canvas] 自绘线稿 / 金点 / 断环，不引位图资源。
 *
 * B18 状态口径：legacy [CardState] 只承担阴影 / 抬升 / 骨架等视觉档位；「能不能点」不另立第二套布尔，
 * 由 [emptyCardVisualState] 统一映射到契约六态，事件许可取 [ComponentVisualState.eventsAllowed]。
 */
enum class EmptyKind { EmptyShelf, NotFound, Offline }

/**
 * B18：空态卡（变体 × legacy 基座态）→ 契约六态映射（纯函数，普通 JVM 单测可断言）。
 *
 * 优先级：禁用 > 离线 > 空变体 > 加载 > 默认。
 *  - [CardState.Disabled] → [ComponentVisualState.DISABLED]：整卡压淡且禁点；
 *  - [EmptyKind.Offline] → [ComponentVisualState.OFFLINE]：契约口径不压淡（contentAlpha=1f）、禁点；
 *  - [EmptyKind.NotFound] → [ComponentVisualState.EMPTY]：不压淡、允许事件；
 *  - [CardState.Loading] → [ComponentVisualState.LOADING]：不压淡、阻止事件；
 *  - 其余 → [ComponentVisualState.DEFAULT]。
 *
 * 〔0.35 裁决，B18 判据 5〕契约 OFFLINE.contentAlpha=1f 是整组件唯一透明度口径，枚举语义不得改动；
 * 旧实现把离线朱砂文字 / 断环另压 0.35f，属于与契约并存的第二套压淡来源，已移除。离线不可交互性
 * 只由事件闸表达，不再靠局部文字透明度暗示；「极淡」观感改由 1.5dp 细描边与小环几何承担。
 */
internal fun emptyCardVisualState(
    kind: EmptyKind,
    state: CardState,
): ComponentVisualState = when {
    state == CardState.Disabled -> ComponentVisualState.DISABLED
    kind == EmptyKind.Offline -> ComponentVisualState.OFFLINE
    kind == EmptyKind.NotFound -> ComponentVisualState.EMPTY
    state == CardState.Loading -> ComponentVisualState.LOADING
    else -> ComponentVisualState.DEFAULT
}

/**
 * 空状态卡：三变体共用同一居中竖向排版，线稿 / 金点 / 断环槽位 32dp，元素间距 16dp。
 *
 * @param kind 变体；内部 `when` 分派图标 / 文案 / 是否渲染行动按钮。
 * @param onAction 行动按钮回调；三变体各有一个出口键，回调由宿主接到对应导航 / 重试入口；
 *   传 null 时不渲染按钮，避免「看起来能点、点不动」。
 * @param state 基座五态；Loading 态由 [CardBase] 自绘骨架灰块 + 暖金斜光带。
 * @param modifier 外部对齐 / 边距；卡片宽度由宿主约束，本组件内只铺内容槽。
 * @param detailText 宿主注入的副文案（离线册数 / 无结果说明）；null 时回落组件兜底文案。
 *   为什么留注入位：册数与命中词只有宿主拿得到，写死在卡里就只能显示「xx 本」占位。
 * @param recommendations 宿主注入的真实推荐（书架书名 / 最近阅读 / 搜索候选）；空表回落既定搜索引导语。
 * @param localBookCount 宿主从书架数据源实时统计的本机可读册数；仅 [EmptyKind.Offline] 使用，
 *   null 表示统计尚未取到，回落无册数引导句；组件内不写死册数常量。
 * @param actionLabel 行动按钮文案覆盖（如书架空态要「导入书卷」而不是「去发现页看看」）。
 * @param onPickRecommendation 推荐词点选回调；非空时 NotFound 变体每条推荐词可点并回传对应词名，
 *   许可仍取契约事件闸；为 null 时推荐词纯展示，不挂手势、无 ripple / 无语义点击。
 */
@Composable
fun EmptyStateCard(
    kind: EmptyKind,
    onAction: (() -> Unit)? = null,
    state: CardState = CardState.Default,
    modifier: Modifier = Modifier,
    detailText: String? = null,
    recommendations: List<String> = emptyList(),
    localBookCount: Int? = null,
    actionLabel: String? = null,
    // 推荐词点选槽：末位可空，缺省纯展示；回调非空才把推荐词接到墨触闸，不另立第二套点击口径。
    onPickRecommendation: ((String) -> Unit)? = null,
) {
    // B18：唯一事件许可来源——legacy 基座态 + 变体映射到契约六态，卡片内不再另立「能不能点」布尔。
    val visual = emptyCardVisualState(kind, state)
    CardBase(
        state = state,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 16dp 内边距：规格指定空态四周留白，文案与图标不贴 16dp 圆角边缘；适用：三变体统一纸感呼吸。
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            // 16dp 元素间距：规格指定图标 / 文案 / 按钮之间的竖向间隔；适用：居中堆叠的空态排版。
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (kind) {
                EmptyKind.EmptyShelf -> {
                    // 书脊线稿（R-V-1390 / R-V-1325）：96dp 高书脊轮廓，1.5px 暖金 60% 透明、圆头端点；
                    // 不是文字提示，是线稿主视觉标识。
                    Box(contentAlignment = Alignment.BottomEnd) {
                        SpineArt()
                        // 空态主视觉叠加：STATE_EMPTY「空」字图标 24dp 压在书脊右下角，线稿构图不拆；
                        // 图标内嵌暖金原色不 tint，contentDescription=null，竖排主标题承担读屏语义。
                        StateIcons.iconFor(EmptyKind.EmptyShelf)?.let { emptyIcon ->
                            Image(
                                painter = painterResource(emptyIcon),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    // 「还没有书」竖排 18sp 墨色：规格指定主文案；逐字正立堆叠，不旋转整体文本。
                    VerticalText(
                        text = "还没有书",
                        fontSize = CardTokens.text18,
                        color = CardTokens.ink,
                        fontWeight = FontWeight.Bold,
                        family = InkFonts.composeTitleFamily,
                    )
                    BasicText(
                        text = "从发现页挑一本开始阅读吧",
                        // 两行省略：引导语是兜底文案，宿主换语言或换长句时不许把按钮挤出卡片。
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = CardTokens.cloudGray,
                            // 12sp：规格空书架引导语字号；适用：主标题之下的次级说明，规格未给文案，此为兜底。
                            fontSize = CardTokens.text12,
                            fontFamily = InkFonts.composeFamily,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    // 暖金按钮「去发现页看看」圆角 20；适用：唯一可点的空态出口，回调由 [onAction] 注入。
                    // 按钮文案取宿主注入的 [actionLabel]；未注入才回落默认引导语。
                    // 槽位闸（self-hiding-child）：onAction 为 null 时整键不落；宿主若给按钮另包容器 / 权重 /
                    // 分隔线，必须用同一个 emptyActionVisible 槽位闸把外层槽位一起 gate，不许留空格或多余分隔线。
                    onAction?.takeIf { emptyActionVisible(it) }?.let { action ->
                        EmptyActionButton(
                            label = actionLabel ?: EmptyAction.GoDiscover.label,
                            visual = visual,
                            onClick = action,
                        )
                    }
                }

                EmptyKind.NotFound -> {
                    // 未找到变体主视觉（切片-24 STATE_NOTFOUND）：淡金点 + 「无」字描边图标，内嵌规格原色不 tint；
                    // 图标 contentDescription 置 null，下方副文案承担读屏语义，避免重复播报。
                    Image(
                        painter = painterResource(StateIcons.iconFor(EmptyKind.NotFound)!!),
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                    )
                    // 副文案：宿主注入无结果说明（命中词未找到等）；未注入回落静态兜底句，保证读屏 / 空数据时不空槽。
                    BasicText(
                        text = detailText ?: "没有找到相关内容，换个说法试试",
                        // 两行省略：副文案由宿主拼接，超长时截断不撑破空态居中版式。
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = CardTokens.cloudGray,
                            fontSize = CardTokens.text12,
                            fontFamily = InkFonts.composeFamily,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    // 三行推荐词：规格未给字号，对齐搜索结果卡书名档取 14sp 墨色；
                    // 候选优先取宿主注入的真实推荐（书架书名 / 最近阅读 / 搜索候选），空表由解析器回落
                    // 既定搜索引导语，不伪造书名；最多三行。三行槽距取组件间距阶梯 8dp 档。
                    Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
                        // 推荐词点选：回调非空才挂墨触手势，逐条回传词名；回调为空保持纯展示，
                        // 手势 modifier 不附着，不造第二套点击闸 / 不带 ripple。
                        val pickRecommendation = onPickRecommendation
                        resolveEmptyRecommendations(recommendations).forEach { title ->
                            val recommendationGesture = rememberInkGesture(
                                enabled = pickRecommendation != null && visual.eventsAllowed,
                                onClick = { pickRecommendation?.invoke(title) },
                            )
                            val rowModifier = if (pickRecommendation != null) {
                                Modifier.then(recommendationGesture.gestureModifier)
                            } else {
                                Modifier
                            }
                            Box(modifier = rowModifier) {
                                BasicText(
                                    text = title,
                                    // 词名单行省略：三行推荐必须等高，长词占两行会破坏三行节奏。
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(
                                        color = CardTokens.ink,
                                        fontSize = CardTokens.text14,
                                        fontFamily = InkFonts.composeTitleFamily,
                                        textAlign = TextAlign.Center,
                                    ),
                                )
                            }
                        }
                    }
                    // 未找到出口键：回书架翻本机已藏书目；回调由宿主接到书架导航入口，onAction 为空不落键。
                    onAction?.takeIf { emptyActionVisible(it) }?.let { action ->
                        EmptyActionButton(
                            label = actionLabel ?: EmptyAction.GoShelf.label,
                            visual = visual,
                            standaloneInteractive = false,
                            onClick = action,
                        )
                    }
                }

                EmptyKind.Offline -> {
                    // 32dp 朱砂断环：规格「极淡朱砂断环」；B18 裁决：不再另压 0.35f 透明度（契约 OFFLINE=1f 单源），
                    // 极淡观感由 1.5dp 细描边 + 小环几何承担；断口 6° 对齐 ic_state_offline 口径。
                    BrokenRingIcon()
                    BasicText(
                        // 册数由宿主从书架数据源实时统计注入（[localBookCount]）或整句拼接（[detailText]）；
                        // 两者都缺时回落无册数引导句，不出现占位「xx」或假册数。
                        text = offlineBookCountText(localBookCount, detailText),
                        // 三行省略：册数文案由宿主拼接（可能带书单摘要），超长时截断不撑破空态居中版式。
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            // B18：离线文字不再局部压淡；整组件透明度统一读契约 OFFLINE.contentAlpha=1f。
                            color = CardTokens.cinnabar,
                            // 12sp：离线提示取次级字号档。
                            fontSize = CardTokens.text12,
                            fontFamily = InkFonts.composeFamily,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    // 离线重试是独立恢复入口：B17 分闸 standaloneInteractive 放行自身点击，不改动 OFFLINE 容器本体禁点语义；
                    // 回调即宿主重试入口（重走加载 / 连通性检查），onAction 为空不落键。
                    onAction?.takeIf { emptyActionVisible(it) }?.let { action ->
                        EmptyActionButton(
                            label = actionLabel ?: EmptyAction.Retry.label,
                            visual = visual,
                            standaloneInteractive = true,
                            onClick = action,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 暖金行动按钮：圆角 20dp，纸白字压暖金底。
 * 为什么实心暖金而非描边：空态出口需一眼可点，实心比描边更有召唤感；
 * 圆角 20dp 沿用规格空态按钮口径，区别于卡片 16dp 大圆角。
 *
 * B18：点击一律走 [rememberInkGesture] 墨触闸，许可来自契约 [visual]；
 * 不可点时底 / 字切云灰档并按 [ComponentVisualState.contentAlpha] 压淡，
 * 不允许「看起来能点、点不动」的静默失效。
 *
 * @param standaloneInteractive B17 分闸：仅离线重试这类独立恢复入口置 true，在 OFFLINE 容器禁点闸之外
 *   放行自身点击；不改契约 OFFLINE.eventsAllowed=false 的全局语义。
 */
@Composable
private fun EmptyActionButton(
    label: String,
    visual: ComponentVisualState,
    onClick: () -> Unit,
    standaloneInteractive: Boolean = false,
) {
    // B17 分闸：硬闸只认禁用 / 加载；契约 OFFLINE 禁点不并入硬闸，独立入口（离线重试）
    // 在未禁用、未加载时经 standaloneInteractive 分闸放行自身点击；接线对照 InkButton / ShelfInkButton。
    val disabled = visual == ComponentVisualState.DISABLED
    val loading = visual == ComponentVisualState.LOADING
    val offline = visual == ComponentVisualState.OFFLINE
    val enabled = !disabled && !loading
    val gesture = rememberInkGesture(
        enabled = enabled,
        loading = loading,
        offline = offline,
        standaloneInteractive = standaloneInteractive,
        onClick = onClick,
    )
    val eventsAllowed = resolveEventsAllowed(
        visual = visual,
        standaloneInteractive = standaloneInteractive,
        enabled = enabled,
        loading = loading,
    )
    val background = if (eventsAllowed) CardTokens.warmGold else CardTokens.cloudGray
    val foreground = if (eventsAllowed) CardTokens.cardPaper else CardTokens.ink
    Box(
        modifier = Modifier
            .then(gesture.gestureModifier)
            .clip(RoundedCornerShape(CardTokens.buttonRadius))
            .background(background)
            .alpha(visual.contentAlpha)
            // 横向 16dp / 纵向 10dp 内边距：规格只给圆角未给按钮高，纵向 10dp 为兜底值，保证文字不贴暖金块边缘。
            // F-73 待规格化：按钮内边距 16×10dp 无规格出处，为写码自拟兜底值（审计 表三#3，待重做后回填规格出处）
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            // 按钮文案单行：按钮宽随文案，但空态宽度受卡片约束，超长标签截断而不是把按钮拉出屏幕。
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = foreground,
                // 12sp：按钮内文字取次级字号，避免与 18sp 竖排主标题争抢层级；适用：暖金块上的标签。
                fontSize = CardTokens.text12,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/**
 * 书脊线稿：96dp 高窄书脊轮廓 [Canvas]，描边 1.5px、暖金 60% 透明、圆头端点（R-V-1390）。
 * 轮廓为圆角竖长矩形，不填充、不写字；装饰线稿不承载文字信息（R-V-1336 口径）。
 */
@Composable
private fun SpineArt() {
    Canvas(modifier = Modifier.size(width = 18.dp, height = 96.dp)) {
        val stroke = Stroke(
            width = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
        val inset = 1.5.dp.toPx()
        drawRoundRect(
            color = CardTokens.warmGold.copy(alpha = 0.60f),
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = stroke,
        )
    }
}

/**
 * 极淡朱砂断环：32dp [Canvas] 描边圆环，顶部居中 6° 断口，不闭合、不填充。
 * 断口口径对齐 `ic_state_offline.xml`：缺口位于正上方（θ=270°）半宽 3°，
 * 即起角 273°、扫过 354°，余 6° 留空；stroke 1.5dp、圆头端点，朱砂全色，极淡观感由细描边几何承担。
 */
@Composable
private fun BrokenRingIcon() {
    Canvas(modifier = Modifier.size(32.dp)) {
        val stroke = Stroke(
            // 1.5dp 线宽：与 ic_state_offline 描边同口径；适用：32dp 小环轮廓不糊成块、也不过细断线。
            // F-73 待规格化：断环 stroke 宽度 1.5dp 无规格出处，为写码自拟（审计 表三#3，待重做后回填规格出处）
            width = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
        val w = size.width
        val h = size.height
        drawArc(
            color = CardTokens.cinnabar,
            // B18：断环不再另压 0.35f；6° 缺口几何（273°/354°）为写码自拟兜底（F-73 待规格化）。
            // 起角 273°：断口右缘；顺时针扫 354°，到 267° 左缘收口，正上方留 6° 缺口。
            startAngle = 273f,
            sweepAngle = 354f,
            useCenter = false,
            topLeft = Offset(w * 0.2f, h * 0.2f),
            size = Size(w * 0.6f, h * 0.6f),
            style = stroke,
        )
    }
}

/**
 * 竖排文字：逐字自上而下堆叠成一列（本文件私有实现，口径照 ClassicCard.VerticalText，不改 ClassicCard）。
 *
 * 为什么不用旋转整体文本：旋转会让汉字侧倒，竖排要求字字正立、从上到下阅读；
 * 逐字 Column 堆叠保留正立字形，也便于单列截断。适用：「还没有书」短主文案。
 *
 * @param text 原始字符串；按字符拆分逐字渲染。
 * @param fontSize 字号；适用：由调用方按规格档位传入 18sp。
 * @param color 文字色；适用：取基座语义色，不在此函数内定色。
 * @param fontWeight 字重；适用：主标题传 [FontWeight.Bold]，其余为常规。
 * @param family 字体槽位；竖排主标题取标题槽，随调用方语义角色传入。
 */
@Composable
private fun VerticalText(
    text: String,
    fontSize: TextUnit,
    color: Color,
    fontWeight: FontWeight?,
    family: FontFamily,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        text.forEach { ch ->
            BasicText(
                text = ch.toString(),
                style = TextStyle(
                    color = color,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    // 宋体族：东方印刷字口径；平台 Serif 兜底，未注入定制字体时不崩。
                    fontFamily = family,
                    textAlign = TextAlign.Center,
                    // 行高 = 字号 × 1.25 兜底；适用：竖排字距不过挤也不过松，规格未给具体行距。
                    lineHeight = fontSize * 1.25f,
                ),
            )
        }
    }
}
