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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 空态三变体（规格 S-25 缺口补齐）。
 *
 * 为什么必须分三档：同一屏空消息里「还没收录」「搜了没有」「查不到 / 断了」是三种成因，
 * 动作出口与可点性各不相同；页面若各自拼一套，会出现同义异名、按钮缺失的空白屏。本枚举
 * 是页面空态的唯一入口，文案 / 图标 / 主按钮 / 可点性按变体一次定死，页面只传变体与回调。
 *
 * - [FirstRun] 首次无内容：当前范围本就没有条目。实心暖金圆徽记，描金主按钮「刷新」可点。
 * - [SearchNoResult] 检索无果：带明确查询词但命中为零。半透明暖金圆徽记，无主按钮，整块不可点。
 * - [Unavailable] 不可用：缺数据 / 离线 / 加载失败。朱砂断环徽记，块体禁点，仅独立重试键可点。
 */
enum class EmptyVariant {

    /** 首次无内容：范围为空，不是查询失败；主按钮就地刷新，引导稍后再来翻看。 */
    FirstRun,

    /** 检索无果：有查询词但命中为零；不给就地动作键，引导换词或清空筛选。 */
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
 * 变体外观描述（纯 JVM 可断言）：把「有没有主按钮」「块体能不能点」从 Compose 绘制里
 * 抽出来，单测可逐变体核对，不必实例化界面。
 *
 * @param icon 徽记画法。
 * @param hasAction 是否渲染主按钮（检索无果变体不渲染任何动作键）。
 * @param blockInteractive 整块是否响应点击；不可用变体仅重试键独立放行，块体本身禁点。
 */
internal data class EmptyVariantDescriptor(
    val icon: VariantIcon,
    val hasAction: Boolean,
    val blockInteractive: Boolean,
)

/** 枚举 → 外观描述的唯一映射；新增变体只补本 when 一行。 */
internal val EmptyVariant.descriptor: EmptyVariantDescriptor
    get() = when (this) {
        EmptyVariant.FirstRun -> EmptyVariantDescriptor(
            icon = VariantIcon.SolidGoldDot,
            hasAction = true,
            blockInteractive = false,
        )
        EmptyVariant.SearchNoResult -> EmptyVariantDescriptor(
            icon = VariantIcon.SoftGoldDot,
            hasAction = false,
            blockInteractive = false,
        )
        EmptyVariant.Unavailable -> EmptyVariantDescriptor(
            icon = VariantIcon.CinnabarRing,
            hasAction = true,
            blockInteractive = false,
        )
    }

/** 变体默认文案三档；允许页面用 [EmptyStateVariants] 的 title / description / actionLabel 覆盖。 */
internal data class VariantCopy(
    val title: String,
    val description: String,
    val actionLabel: String?,
)

internal val EmptyVariant.defaultCopy: VariantCopy
    get() = when (this) {
        EmptyVariant.FirstRun -> VariantCopy(
            title = "还没有内容",
            description = "典籍与典故正在汇编，稍后再来翻看",
            actionLabel = "刷新",
        )
        EmptyVariant.SearchNoResult -> VariantCopy(
            title = "未找到相关内容",
            description = "换个书名或关键词再试，也可清空筛选查看全部",
            actionLabel = null,
        )
        EmptyVariant.Unavailable -> VariantCopy(
            title = "暂时无法查看",
            description = "数据缺失或网络断开，可重试一次；本机留存的最近内容仍可翻阅",
            actionLabel = "重试",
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
 */
@Composable
fun EmptyStateVariants(
    variant: EmptyVariant,
    modifier: Modifier = Modifier,
    title: String? = null,
    description: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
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
            .padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        VariantIcon(descriptor.icon)

        BasicText(
            text = resolvedTitle,
            style = TextStyle(
                color = titleColor,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
            ),
        )

        if (resolvedDescription.isNotBlank()) {
            BasicText(
                text = resolvedDescription,
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontFamily = FontFamily.Serif,
                    fontSize = 13.sp,
                ),
            )
        }

        if (descriptor.hasAction && !resolvedAction.isNullOrBlank() && onAction != null) {
            VariantActionButton(
                variant = variant,
                label = resolvedAction,
                onAction = onAction,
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
            .size(56.dp)
            .background(Color(palette.paperRaised), CircleShape)
            .border(1.dp, Color(palette.gold1), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp)) {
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
 * 主按钮：首启空架走描金浅底；不可用走强调实心底。检索无果变体不渲染本按钮。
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
    val shape = RoundedCornerShape(BUTTON_RADIUS_DP.dp)

    Box(
        Modifier
            .then(
                if (filled) Modifier.clip(shape)
                else Modifier.border(BUTTON_BORDER_DP.dp, Color(palette.gold1), shape),
            )
            .background(background, shape)
            .clickable(onClick = onAction)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontFamily = FontFamily.Serif,
                fontSize = 14.sp,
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

/** 按钮圆角 dp：空态动作键口径，区别于卡片 16dp 大圆角。 */
private const val BUTTON_RADIUS_DP: Int = 20

/** 描边按钮边框宽度 dp：首启空架键的描金细线。 */
private const val BUTTON_BORDER_DP: Int = 1
