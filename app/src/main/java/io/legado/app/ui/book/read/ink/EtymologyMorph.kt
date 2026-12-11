package io.legado.app.ui.book.read.ink

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.EtymologyTokens as Tokens

/**
 * 字源形变卡片（Y-04）：一字五体（甲骨 → 金文 → 小篆 → 隶书 → 楷书）逐点插值形变。
 *
 * 形变口径：两体先各自经 [EtymologyGlyphs.resampleGlyph] 拉成等长点集（每笔
 * [EtymologyTokens.RESAMPLE_POINTS] 点），再按笔索引逐点线性插值，过渡 400ms；
 * 不引三方字体 / SVG，不读 assets，轮廓全部来自 [EtymologyGlyphs] 内置手写近似 Path。
 *
 * 兜底口径：[char] 查表未命中（含空串、纯空白、多字串）时回落「日」的字形集，
 * 角标显示 [EtymologyTokens.FALLBACK_LABEL]，任何情况都不出空白态、不抛异常。
 *
 * @param char 待展示的汉字；单字优先，整串未命中时取首字符，仍未命中走兜底。
 * @param reduceMotion 减少动效开关：开启时跳过补间动画，直接落终态帧（无障碍 / 低端机）。
 * @param modifier 宿主布局修饰符；卡片尺寸由宿主约束决定，极窄宽度下字形按比例收缩不溢出。
 */
@Composable
fun EtymologyMorphCard(
    char: String,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    // 解析与命中判定只算一次：字符切换时整体复位到首体，不沿用上一字的体序。
    val resolved = remember(char) { EtymologyGlyphs.resolveChar(char) }
    val known = remember(char) { EtymologyGlyphs.isKnown(char) }

    var fromStage by remember(resolved) { mutableStateOf(0) }
    var toStage by remember(resolved) { mutableStateOf(0) }

    // 形变进度 0f（起态）→ 1f（终态）。静止时 from==to，进度停在 1f，字形完整呈现。
    val progress = remember { Animatable(1f) }

    // 字符 / 动效开关变化时复位到首体完整帧；静止进度恒为 1f，字形不缺位。
    LaunchedEffect(resolved, reduceMotion) {
        fromStage = 0
        toStage = 0
        progress.snapTo(1f)
    }

    // 体间过渡：非减少动效时从 0f 补间到 1f；减少动效分支直接落终态帧，不起动画。
    LaunchedEffect(toStage, reduceMotion) {
        if (reduceMotion) {
            progress.snapTo(1f)
        } else if (fromStage != toStage) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = Tokens.MORPH_DURATION_MS,
                    easing = InkTokens.cardEnterEasing,
                ),
            )
        }
    }

    // 笔锋感按压反馈：按下轻微收缩、抬起回弹；时长远短于形变主动画，只作顿笔提示。
    var pressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) Tokens.PRESS_SCALE_MIN else Tokens.PRESS_SCALE_MAX,
        animationSpec = tween(Tokens.PRESS_FEEDBACK_MS),
        label = "etymology-press-scale",
    )

    // 点击循环下一体（五体闭环）；进度补间 / 直切终态由上方 LaunchedEffect 按
    // reduceMotion 分支统一收口，点击回调只负责推进体序，不直接碰动画状态。
    val cycle: () -> Unit = {
        fromStage = toStage
        toStage = (toStage + 1) % Tokens.STAGE_NAMES.size
    }

    Column(
        modifier = modifier
            .scale(pressScale)
            .background(InkTokens.BG_SURFACE, RoundedCornerShape(Tokens.CARD_CORNER_DP.dp))
            .border(Tokens.CARD_BORDER_DP.dp, InkTokens.BRAND_GOLD, RoundedCornerShape(Tokens.CARD_CORNER_DP.dp))
            .padding(Tokens.CARD_PADDING_DP.dp)
            .pointerInput(resolved) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { cycle() },
                )
            },
        verticalArrangement = Arrangement.spacedBy(Tokens.CARD_ROW_GAP_DP.dp),
    ) {
        // 顶行：当前体序名；右侧留字位，窄屏时体名先行不折行抢位。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = EtymologyGlyphs.stageName(toStage),
                style = TextStyle(
                    fontFamily = InkFonts.composeSansFamily,
                    fontSize = Tokens.LABEL_FONT_SP.sp,
                    color = InkTokens.TEXT_SECONDARY,
                ),
            )
            BasicText(
                text = resolved,
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = Tokens.CHAR_FONT_SP.sp,
                    color = InkTokens.TEXT_PRIMARY,
                ),
            )
        }

        // 字形绘制区：等比映射 1000×1000 归一化坐标到画布，内边距由 token 比例给出。
        MorphCanvas(
            resolved = resolved,
            fromStage = fromStage,
            toStage = toStage,
            progress = progress.value,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )

        // 底行：未知字兜底角标；命中字不额外占位，不出空白提示行。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            if (!known) {
                BasicText(
                    text = Tokens.FALLBACK_LABEL,
                    style = TextStyle(
                        fontFamily = InkFonts.composeSansFamily,
                        fontSize = Tokens.LABEL_FONT_SP.sp,
                        color = InkTokens.TEXT_TERTIARY,
                    ),
                )
            }
        }
    }
}

/**
 * 形变字形画布：取起 / 终两体重采样点集，按 [progress] 逐点插值后描边。
 *
 * 为什么在绘制前重采样：两体原始顶点数不一，必须先拉成等长点集才能逐点对应；
 * 重采样结果按当前两体缓存于读取路径，每帧只做线性插值，不重复弧长计算。
 */
@Composable
private fun MorphCanvas(
    resolved: String,
    fromStage: Int,
    toStage: Int,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val source = remember(resolved, fromStage) {
        EtymologyGlyphs.resampleGlyph(EtymologyGlyphs.glyphFor(resolved, fromStage))
    }
    val target = remember(resolved, toStage) {
        EtymologyGlyphs.resampleGlyph(EtymologyGlyphs.glyphFor(resolved, toStage))
    }
    val drawn = EtymologyGlyphs.interpolateGlyph(source, target, progress.coerceIn(0f, 1f))

    Canvas(modifier = modifier) {
        // 画布尺寸退化（极窄 / 未测量）时直接跳过描边，不除零、不抛异常。
        if (size.width <= 1f || size.height <= 1f) return@Canvas

        val inset = size.minDimension * Tokens.GLYPH_INSET_RATIO
        val availW = (size.width - inset * 2f).coerceAtLeast(1f)
        val availH = (size.height - inset * 2f).coerceAtLeast(1f)
        val strokeWidth = size.minDimension * Tokens.STROKE_WIDTH_RATIO

        drawn.forEach { stroke ->
            if (stroke.isEmpty()) return@forEach
            val path = Path()
            stroke.forEachIndexed { index, pt ->
                // 归一化 1000×1000 → 画布 px；x/y 各自按可用宽高映射，保持字形不拉伸变形。
                val px = inset + pt.x / Tokens.GLYPH_GRID * availW
                val py = inset + pt.y / Tokens.GLYPH_GRID * availH
                if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(
                path = path,
                color = InkTokens.TEXT_PRIMARY,
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}
