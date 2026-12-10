package io.legado.app.ui.book.read.ink

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 落文 · 多注本拼接注释条（Y-04 未实现项之一）。
 *
 * 〔职责边界〕本件只负责「注释文本怎么呈现」：多注本条目按序拼接、注本名前缀、
 * 折叠单行省略 / 展开全文、毛玻璃底栏观感、展开收起动效。注释里的关键词跳查词典 /
 * 书内检索由 [io.legado.app.help.annot.AnnotationKeywordRouter] 收口，本件不引用它、
 * 不抢路由职责；接线到阅读页由调度方统一处理，本件是纯展示组件。
 *
 * 〔毛玻璃口径〕背景走三层叠加：半透暖白绢帛面 + 1dp 暖金描边 + 顶部 1px 内阴影高线。
 * 真高斯模糊（RenderEffect backdrop blur）需 API 31+；本组件主轴不依赖 RenderEffect，
 * 低版本走半透明叠加 + 金线高线，观感一致不塌、不伪造 backdrop 采样。若宿主层需要
 * 真模糊，由阅读页统一在背板叠磨砂修饰符，本件只给半透面与描边。
 *
 * 〔不变式〕
 *  - 空态：[notes] 为空（或全部条目无有效文本）时整条不渲染、高度 0，不输出空白条、不崩；
 *  - 拼接逻辑抽成顶层纯函数 [joinNotes]，不碰 Compose 运行时，可离线 JVM 单测；
 *  - 数值（条高 / 描边 / 字号 / spring 参数 / 分隔符 / 阈值）全部收进 [NoteFooterTokens]，
 *    组件内不写字面量；颜色只取 [InkTokens] 12 色语义 token；
 *  - [leadingSlot] 是给调用方预留的可组合位（用于塞字源形变卡等），本件不引用任何其他
 *    新组件，避免循环依赖。
 */

/** 单条注释：[editionName] 为注本名（可能为空串 / 纯空白），[text] 为注释正文（原样透传）。 */
data class NoteEntry(
    val editionName: String,
    val text: String,
)

/**
 * 多注本拼接纯函数：多条 [notes] 按列表顺序拼成一行，条目之间用 [NoteFooterTokens.SEPARATOR] 分隔。
 *
 * 边界确定行为（渲染层之外的拼接口径，单测逐条锁定）：
 *  - 空列表 → 空串；
 *  - [showEditionPrefix] 为真且注本名非空白时，每条前加「〔注本名〕」；注本名 trim 后入括号；
 *  - 注本名为空串或纯空白：前缀省略，不输出空括号「〔〕」，正文仍保留；
 *  - 注本名重复：不去重、不合并，按原序逐条并列展示；
 *  - 单条正文超过 [NoteFooterTokens.LONG_TEXT_THRESHOLD] 字：拼接层不截断、不摘要、不 hash，
 *    超长只发生在渲染层（折叠态单行省略号），展开态全文呈现；
 *  - 既无名又无正文的整条空白条目：不进拼接，不产生孤立分隔符；
 *  - [text] 原样保留，不裁首尾空白、不改写标点。
 */
fun joinNotes(notes: List<NoteEntry>, showEditionPrefix: Boolean): String {
    if (notes.isEmpty()) return ""
    return notes.mapNotNull { entry ->
        val prefix = if (showEditionPrefix && entry.editionName.isNotBlank()) {
            "〔${entry.editionName.trim()}〕"
        } else {
            ""
        }
        val segment = prefix + entry.text
        if (segment.isBlank()) null else segment
    }.joinToString(NoteFooterTokens.SEPARATOR)
}

/**
 * 注释条视觉 / 行为 token（本件独占，数值单源；组件内禁止另写字面量）。
 *
 * 颜色真值仍取 [InkTokens] 12 色语义色；本对象只存本件专属的几何、字号、透明度、
 * spring 物理与文案阈值，不另立色值。
 */
object NoteFooterTokens {

    // ── 几何（dp） ──

    /** 未展开条高 40dp，吸底显示。 */
    val COLLAPSED_HEIGHT_DP: Dp = 40.dp

    /** 暖金描边宽 1dp。 */
    val BORDER_WIDTH_DP: Dp = 1.dp

    /** 顶部内阴影高线宽 1px（dp 口径 1）。 */
    val TOP_HAIRLINE_DP: Dp = 1.dp

    /** 条体圆角 12dp，与阅读页气泡 / 卡片圆角同档。 */
    val CORNER_RADIUS_DP: Dp = 12.dp

    /** 左右内边距 12dp。 */
    val PADDING_H_DP: Dp = 12.dp

    /** 展开态上下内边距 8dp；折叠态垂直居中，不另加纵向 padding。 */
    val PADDING_V_DP: Dp = 8.dp

    /** [leadingSlot] 与注释正文之间的横向间距 8dp。 */
    val LEADING_GAP_DP: Dp = 8.dp

    /** 正文列与箭头之间的横向间距 10dp。 */
    val TRAILING_GAP_DP: Dp = 10.dp

    /** 收起动作文字与正文之间的纵向间距 6dp。 */
    val ACTION_GAP_V_DP: Dp = 6.dp

    /** 箭头自绘容器尺寸 16dp。 */
    val ARROW_SIZE_DP: Dp = 16.dp

    /** 箭头描线宽 1.5dp。 */
    val ARROW_STROKE_DP: Dp = 1.5.dp

    // ── 字号（sp） ──

    /** 注释正文小字 13sp，茶褐墨色，衬线兜底。 */
    val CONTENT_SP: TextUnit = 13.sp

    /** 收起动作提示 11sp，灰褐辅助色。 */
    val ACTION_SP: TextUnit = 11.sp

    // ── 透明度（色值取 InkTokens，本件只叠 alpha） ──

    /** 半透暖白绢帛面透明度：低版本无模糊时靠这层叠出磨砂观感，不做纯透明。 */
    const val SURFACE_ALPHA: Float = 0.72f

    /** 暖金描边透明度：细线不抢正文层级。 */
    const val BORDER_ALPHA: Float = 0.55f

    /** 顶部 1px 内阴影高线透明度：暖金微光压在条体上沿。 */
    const val TOP_HAIRLINE_ALPHA: Float = 0.35f

    /** 折叠态内容透明度基线；展开进度从该基线升到全不透明。 */
    const val COLLAPSED_CONTENT_ALPHA: Float = 0.85f

    // ── spring 物理 ──

    /** 展开 / 收起弹簧刚度：MediumLow 档，起落从容不弹眼。 */
    const val SPRING_STIFFNESS: Float = Spring.StiffnessMediumLow

    /** 弹簧阻尼比：略欠阻尼，箭头翻转留一丝轻回弹。 */
    const val SPRING_DAMPING_RATIO: Float = 0.72f

    // ── 行为与文案 ──

    /** 条目拼接分隔符「·」。 */
    const val SEPARATOR: String = "·"

    /** 单条正文超长阈值（字）：超过该值拼接层仍不截断，仅渲染层折叠省略。 */
    const val LONG_TEXT_THRESHOLD: Int = 2000

    /** 折叠态正文最大行数 1；超出单行省略号。 */
    const val COLLAPSED_MAX_LINES: Int = 1

    /** 收起动作文案。 */
    const val COLLAPSE_LABEL: String = "收起"
}

/**
 * 多注本拼接注释条入口。
 *
 * @param notes 注释条目列表；为空时整条不占位。
 * @param showEditionPrefix 是否在每条前加「〔注本名〕」前缀。
 * @param expandable 是否允许展开全文；false 时不可展开、不显示箭头，正文按全文呈现。
 * @param leadingSlot 调用方预留的可组合位（字源形变卡等），本件不内嵌任何新组件。
 * @param modifier 外层修饰符；吸底摆放由调用方布局决定，本件只给条体尺寸与质感。
 * @param reduceMotion 减少动效档：为真时展开 / 收起瞬时切换，不走 spring；默认 false。
 */
@Composable
fun NoteFooterBar(
    notes: List<NoteEntry>,
    showEditionPrefix: Boolean,
    expandable: Boolean = true,
    leadingSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
) {
    // 空态：列表为空不渲染任何节点，高度 0；leadingSlot 随条一并隐藏，不输出空白条。
    if (notes.isEmpty()) return

    val joined = remember(notes, showEditionPrefix) {
        joinNotes(notes, showEditionPrefix)
    }
    // 全部条目空白时拼接结果为空串：同样按空态收口，避免一条只有描边没有字的空条。
    if (joined.isBlank()) return

    var expanded by remember { mutableStateOf(false) }
    // 是否真可展开：调用方允许且拼接结果非空；不可展开时不响应点击、不渲染箭头。
    val interactable = expandable && joined.isNotBlank()

    // 展开进度：0 = 折叠，1 = 展开；spring 驱动箭头翻转与内容淡入。
    val progress = remember { Animatable(0f) }
    LaunchedEffect(expanded, reduceMotion) {
        val target = if (expanded) 1f else 0f
        if (reduceMotion) {
            // 减少动效：瞬时落到目标值，不跑弹簧。
            progress.snapTo(target)
        } else {
            progress.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = NoteFooterTokens.SPRING_DAMPING_RATIO,
                    stiffness = NoteFooterTokens.SPRING_STIFFNESS,
                ),
            )
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    // 不可展开态按全文行数呈现：长文本不靠省略号收口，否则无法展开等于砍功能。
    val maxLines = when {
        !interactable -> Int.MAX_VALUE
        expanded -> Int.MAX_VALUE
        else -> NoteFooterTokens.COLLAPSED_MAX_LINES
    }
    // 折叠到展开的淡入：基线透明度随进度升起，避免内容突然跳显。
    val contentAlpha = NoteFooterTokens.COLLAPSED_CONTENT_ALPHA +
        (1f - NoteFooterTokens.COLLAPSED_CONTENT_ALPHA) * progress.value
    val contentColor = InkTokens.TEXT_SECONDARY.copy(alpha = contentAlpha)
    val shape = RoundedCornerShape(NoteFooterTokens.CORNER_RADIUS_DP)
    val surface = InkTokens.BG_PAGE.copy(alpha = NoteFooterTokens.SURFACE_ALPHA)
    val borderColor = InkTokens.BRAND_GOLD.copy(alpha = NoteFooterTokens.BORDER_ALPHA)
    val hairlineColor = InkTokens.BRAND_GOLD.copy(alpha = NoteFooterTokens.TOP_HAIRLINE_ALPHA)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (expanded) {
                    Modifier.heightIn(min = NoteFooterTokens.COLLAPSED_HEIGHT_DP)
                } else {
                    Modifier.height(NoteFooterTokens.COLLAPSED_HEIGHT_DP)
                },
            )
            .clip(shape)
            // 第一层：半透暖白绢帛面。
            .background(surface, shape)
            // 第三层前置：顶部 1px 内阴影高线（画在描边之内，不溢出圆角）。
            .drawBehind {
                val hairlinePx = NoteFooterTokens.TOP_HAIRLINE_DP.toPx()
                drawRect(
                    color = hairlineColor,
                    topLeft = Offset(0f, 0f),
                    size = size.copy(height = hairlinePx),
                )
            }
            // 第二层：1dp 暖金描边。
            .border(NoteFooterTokens.BORDER_WIDTH_DP, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null, // 自绘墨触口径，禁用 Material ripple。
                enabled = interactable,
                onClick = { expanded = !expanded },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = NoteFooterTokens.PADDING_H_DP,
                    vertical = NoteFooterTokens.PADDING_V_DP,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingSlot != null) {
                leadingSlot()
                Spacer(Modifier.width(NoteFooterTokens.LEADING_GAP_DP))
            }

            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    text = joined,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        color = contentColor,
                        fontSize = NoteFooterTokens.CONTENT_SP,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                if (expanded) {
                    Spacer(Modifier.height(NoteFooterTokens.ACTION_GAP_V_DP))
                    BasicText(
                        text = NoteFooterTokens.COLLAPSE_LABEL,
                        style = TextStyle(
                            color = InkTokens.TEXT_TERTIARY,
                            fontSize = NoteFooterTokens.ACTION_SP,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
            }

            if (interactable) {
                Spacer(Modifier.width(NoteFooterTokens.TRAILING_GAP_DP))
                NoteFooterChevron(progress = progress.value)
            }
        }
    }
}

/**
 * 折叠 / 展开箭头：自绘朝下 chevron，随展开进度绕中心翻转 180° 成朝上；
 * 不依赖字体箭头字形，避免衬线兜底缺字。
 */
@Composable
private fun NoteFooterChevron(progress: Float) {
    Box(
        modifier = Modifier
            .height(NoteFooterTokens.ARROW_SIZE_DP)
            .width(NoteFooterTokens.ARROW_SIZE_DP)
            .then(
                Modifier.graphicsLayer {
                    rotationZ = 180f * progress
                }
            )
            .drawBehind {
                val stroke = NoteFooterTokens.ARROW_STROKE_DP.toPx()
                val topY = size.height * 0.32f
                val midY = size.height * 0.68f
                val leftX = size.width * 0.24f
                val midX = size.width * 0.5f
                val rightX = size.width * 0.76f
                val color = InkTokens.BRAND_COPPER
                drawLine(
                    color = color,
                    start = Offset(leftX, topY),
                    end = Offset(midX, midY),
                    strokeWidth = stroke,
                )
                drawLine(
                    color = color,
                    start = Offset(midX, midY),
                    end = Offset(rightX, topY),
                    strokeWidth = stroke,
                )
            },
    )
}
