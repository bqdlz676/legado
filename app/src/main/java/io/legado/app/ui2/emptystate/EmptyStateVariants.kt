package io.legado.app.ui2.emptystate

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EmptyAction
import io.legado.app.ui.components.EMPTY_RECOMMENDATION_LIMIT
import io.legado.app.ui.components.emptyActionVisible
import io.legado.app.ui.components.offlineBookCountText
import io.legado.app.ui.components.resolveEmptyRecommendations
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 空态三变体（规格 S-25 缺口补齐）。
 *
 * 为什么必须分三档：同一屏空消息里「还没收录」「搜了没有」「查不到 / 断了」是三种成因，
 * 动作出口与可点性各不相同；页面若各自拼一套，会出现同义异名、按钮缺失的空白屏。本枚举
 * 是页面空态的唯一入口，文案 / 图标 / 主按钮 / 可点性按变体一次定死，页面只传变体与回调。
 *
 * - [FirstRun] 首次无内容：当前范围本就没有条目。实心暖金圆徽记，描金主按钮「去发现页看看」可点。
 * - [SearchNoResult] 检索无果：带明确查询词但命中为零。半透明暖金圆徽记，动作键「去搜索换词」，
 *   下方给三行真实推荐（候选为空回落搜索引导语，不伪造书名）。
 * - [Unavailable] 不可用：缺数据 / 离线 / 加载失败。朱砂断环徽记，独立重试键可点，附本机可读册数。
 */
enum class EmptyVariant {

    /** 首次无内容：范围为空，不是查询失败；主按钮去发现页，引导稍后再来翻看。 */
    FirstRun,

    /** 检索无果：有查询词但命中为零；动作出口是回搜索框换词 / 清空筛选。 */
    SearchNoResult,

    /** 不可用：数据缺失、链路断开或读取失败；重试键独立于块体事件闸，可单独放行点击。 */
    Unavailable,
}

/** 变体徽记画法（纯 JVM 枚举，供单测逐例核对三变体图标差异）。 */
internal enum class VariantIcon {

    /** 实心暖金圆：首启空架，主视觉是一颗落定的金点。 */
    SolidGoldDot,

    /** 半透明暖金圆：检索无果，金点降淡，表达「无结果但非错误」。 */
    SoftGoldDot,

    /** 朱砂断环：不可用，断口朝上的不闭合描边，表达链路 / 数据缺口。 */
    CinnabarRing,
}

/**
 * 变体外观描述（纯 JVM 可断言）：把「有没有主按钮」「块体能不能点」「出口动作键」从 Compose 绘制里
 * 抽出来，单测可逐变体核对，不必实例化界面。
 *
 * @param icon 徽记画法。
 * @param action 出口动作键；三变体各有一个可点动作，禁止留只能看的死页面。
 * @param blockInteractive 整块是否响应点击；不可用变体仅重试键独立放行，块体本身禁点。
 */
internal data class EmptyVariantDescriptor(
    val icon: VariantIcon,
    val action: EmptyAction,
    val blockInteractive: Boolean,
)

/** 枚举 → 外观描述的唯一映射；新增变体只补本 when 一行。 */
internal val EmptyVariant.descriptor: EmptyVariantDescriptor
    get() = when (this) {
        EmptyVariant.FirstRun -> EmptyVariantDescriptor(
            icon = VariantIcon.SolidGoldDot,
            action = EmptyAction.GoDiscover,
            blockInteractive = false,
        )
        EmptyVariant.SearchNoResult -> EmptyVariantDescriptor(
            icon = VariantIcon.SoftGoldDot,
            action = EmptyAction.GoSearch,
            blockInteractive = false,
        )
        EmptyVariant.Unavailable -> EmptyVariantDescriptor(
            icon = VariantIcon.CinnabarRing,
            action = EmptyAction.Retry,
            blockInteractive = false,
        )
    }

/** 变体默认文案三档；允许页面用 [EmptyStateVariants] 的 title / description / actionLabel 覆盖。 */
internal data class VariantCopy(
    val title: String,
    val description: String,
    val actionLabel: String,
)

internal val EmptyVariant.defaultCopy: VariantCopy
    get() = when (this) {
        EmptyVariant.FirstRun -> VariantCopy(
            title = "还没有内容",
            description = "典籍与典故正在汇编，稍后再来翻看",
            actionLabel = EmptyAction.GoDiscover.label,
        )
        EmptyVariant.SearchNoResult -> VariantCopy(
            title = "未找到相关内容",
            description = "换个书名或关键词再试，也可清空筛选查看全部",
            actionLabel = EmptyAction.GoSearch.label,
        )
        EmptyVariant.Unavailable -> VariantCopy(
            title = "暂时无法查看",
            description = "数据缺失或网络断开，可重试一次；本机留存的最近内容仍可翻阅",
            actionLabel = EmptyAction.Retry.label,
        )
    }

/**
 * 页面空态统一入口：所有页面的空 / 无果 / 不可用三档都走本组件，禁止页面再各自拼徽记与按钮。
 *
 * 颜色一律取 [LocalSkin.current.palette]，不硬编码色值；动效复用 [StateBlockMotion] 的入场规格，
 * 降级（reduced）时位移与时长归零，瞬切不抛异常。文案为空的行直接不渲染，不留空白行。
 *
 * @param variant 三变体之一，决定徽记、文案档、动作键与可点性。
 * @param title 覆盖默认标题；空白或 null 回落变体默认文案。
 * @param description 覆盖默认说明；空白或 null 回落变体默认文案。
 * @param actionLabel 覆盖默认动作键；显式传空串表示不渲染按钮；null 取变体默认键。
 * @param onAction 主按钮点击回调；为 null 时不渲染按钮，避免「看起来能点、点不动」。
 * @param recommendations 宿主注入的真实候选（书架书名 / 最近阅读 / 历史搜索词）；
 *   仅 [EmptyVariant.SearchNoResult] 渲染三行，空表回落既定搜索引导语，不伪造书名。
 * @param localBookCount 宿主从书架数据源实时统计的本机可读册数；仅 [EmptyVariant.Unavailable]
 *   用于离线册数文案；null 表示统计尚未取到，回落无册数引导句，组件内不写死册数常量。
 */
@Composable
fun EmptyStateVariants(
    variant: EmptyVariant,
    modifier: Modifier = Modifier,
    title: String? = null,
    description: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    recommendations: List<String> = emptyList(),
    localBookCount: Int? = null,
) {
    val skin = LocalSkin.current
    val palette = skin.palette
    val descriptor = variant.descriptor
    val copy = variant.defaultCopy

    val resolvedTitle = title?.takeIf { it.isNotBlank() } ?: copy.title
    val resolvedDescription = description?.takeIf { it.isNotBlank() } ?: copy.description
    val resolvedAction = actionLabel ?: copy.actionLabel

    // 入场动效：淡入 + 上抬回弹；规格内部已按 reduced 归一，这里不再另判降级。
    val motion = StateBlockMotion.rememberSpec(reduced = skin.motion.reduced)
    val riseAnimated by animateFloatAsState(
        targetValue = motion.riseOffsetPx.toFloat(),
        animationSpec = StateBlockMotion.riseSpring(motion),
        label = "emptyVariantRise",
    )
    val alphaAnimated by animateFloatAsState(
        targetValue = 1f,
        animationSpec = StateBlockMotion.fadeIn(motion),
        label = "emptyVariantFade",
    )

    val titleColor = when (variant) {
        EmptyVariant.FirstRun -> Color(palette.textPrimary)
        EmptyVariant.SearchNoResult -> Color(palette.textSecondary)
        EmptyVariant.Unavailable -> Color(palette.warn)
    }

    Column(
        modifier
            .fillMaxWidth()
            .background(Color(palette.paperBase))
            .graphicsLayer(alpha = alphaAnimated, translationY = riseAnimated) // riseOffsetPx 已是 px，不要再 .dp（会把 Dp 传给 Float 形参）
            .padding(horizontal = EMPTY_HORIZONTAL_PADDING_DP, vertical = ComponentTokens.space2Xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXl),
    ) {
        VariantIcon(descriptor.icon)

        BasicText(
            text = resolvedTitle,
            style = TextStyle(
                color = titleColor,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = CardTokens.text18,
            ),
        )

        if (resolvedDescription.isNotBlank()) {
            BasicText(
                text = resolvedDescription,
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontFamily = InkFonts.composeFamily,
                    fontSize = CardTokens.text12,
                    textAlign = TextAlign.Center,
                ),
            )
        }

        if (variant == EmptyVariant.SearchNoResult) {
            // 三行真实推荐：候选来自书架 / 最近阅读 / 搜索词；空表由解析器回落引导语，不渲染空白行。
            RecommendationLines(resolveEmptyRecommendations(recommendations))
        }

        if (variant == EmptyVariant.Unavailable) {
            // 册数由宿主实时统计注入；取不到时回落无册数引导句，不出现占位「xx」或假册数。
            BasicText(
                text = offlineBookCountText(localBookCount, null),
                style = TextStyle(
                    color = Color(palette.warn),
                    fontFamily = InkFonts.composeFamily,
                    fontSize = CardTokens.text12,
                    textAlign = TextAlign.Center,
                ),
            )
        }

        // 槽位闸（self-hiding-child）：onAction 为 null 时整键不落；宿主另包容器 / 权重 / 分隔线时，
        // 必须用同一个 emptyActionVisible 槽位闸 gate 外层槽位，不留空格或多余分隔线。
        onAction?.takeIf { !resolvedAction.isNullOrBlank() && emptyActionVisible(it) }?.let { action ->
            VariantActionButton(
                variant = variant,
                label = resolvedAction,
                onAction = action,
            )
        }
    }
}

/** 三行推荐词条：等高三行，长词单行省略；间距取组件间距阶梯档。 */
@Composable
private fun RecommendationLines(titles: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        titles.take(EMPTY_RECOMMENDATION_LIMIT).forEach { item ->
            BasicText(
                text = item,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = Color(LocalSkin.current.palette.textPrimary),
                    fontFamily = InkFonts.composeFamily,
                    fontSize = CardTokens.text14,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

/** 徽记：浮起纸面圆徽 + 描金细边，内部按变体画金点 / 淡金点 / 断环。 */
@Composable
private fun VariantIcon(icon: VariantIcon) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .size(ICON_SIZE_DP)
            .background(Color(palette.paperRaised), CircleShape)
            .border(ComponentTokens.borderWidth, Color(palette.gold1), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(ICON_INNER_SIZE_DP)) {
            when (icon) {
                VariantIcon.SolidGoldDot -> drawCircle(
                    color = Color(palette.gold1),
                    radius = size.minDimension / 2f,
                )
                VariantIcon.SoftGoldDot -> drawCircle(
                    color = Color(palette.gold1).copy(alpha = SOFT_DOT_ALPHA),
                    radius = size.minDimension / 2f,
                )
                VariantIcon.CinnabarRing -> {
                    val ringStroke = Stroke(
                        width = RING_STROKE_DP.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    val inset = size.minDimension * 0.18f
                    drawArc(
                        color = Color(palette.warn),
                        startAngle = RING_GAP_START_ANGLE,
                        sweepAngle = RING_SWEEP_ANGLE,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2, size.height - inset * 2),
                        style = ringStroke,
                    )
                }
            }
        }
    }
}

/**
 * 主按钮：首启空架走描金浅底；不可用走强调实心底；检索无果走描金浅底。
 * 点击回调由调用方上抛；不可用重试是独立动作键，不依赖块体事件闸。
 */
@Composable
private fun VariantActionButton(
    variant: EmptyVariant,
    label: String,
    onAction: () -> Unit,
) {
    val palette = LocalSkin.current.palette
    val filled = variant == EmptyVariant.Unavailable
    val background = if (filled) Color(palette.accent) else Color(palette.paperRaised)
    val shape = RoundedCornerShape(CardTokens.buttonRadius)

    Box(
        Modifier
            .then(
                if (filled) Modifier.clip(shape)
                else Modifier.border(ComponentTokens.borderWidth, Color(palette.gold1), shape),
            )
            .background(background, shape)
            .clickable(onClick = onAction)
            .padding(horizontal = BUTTON_PADDING_H_DP, vertical = BUTTON_PADDING_V_DP),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontFamily = InkFonts.composeFamily,
                fontSize = CardTokens.text14,
            ),
        )
    }
}

/** 半透明金点降淡档：介于实心金与纸白之间，表达「无结果但非错误」。 */
private const val SOFT_DOT_ALPHA: Float = 0.55f

/** 断环描边宽度 dp：与空态卡断环同口径，细描边不糊成块。 */
private const val RING_STROKE_DP: Float = 1.5f

/** 断口起角：正上方 6° 缺口，起角 273°、顺时针扫 354°（对齐离线断环口径）。 */
private const val RING_GAP_START_ANGLE: Float = 273f
private const val RING_SWEEP_ANGLE: Float = 354f

/** 徽记外径 dp：空态圆徽主视觉尺寸；token 间距阶梯未覆盖该档，私有兜底。 */
private val ICON_SIZE_DP = 56.dp

/** 徽记内画直径 dp：金点 / 断环在圆徽内的留边口径。 */
private val ICON_INNER_SIZE_DP = 28.dp

/** 空态横向内边距 dp：token 间距阶梯未覆盖 32 档，私有兜底，保证文案不贴屏边。 */
private val EMPTY_HORIZONTAL_PADDING_DP = 32.dp

/** 按钮横向内边距 dp：动作键文字两侧气口，区别于卡片栅格间距。 */
private val BUTTON_PADDING_H_DP = 20.dp

/** 按钮纵向内边距 dp：动作键上下气口，兜底值保证文字不贴暖金块边缘。 */
private val BUTTON_PADDING_V_DP = 10.dp
