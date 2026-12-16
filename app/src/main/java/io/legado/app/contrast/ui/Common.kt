package io.legado.app.contrast.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.contrast.design.Tokens
import io.legado.app.contrast.design.drawGoldHairline

/**
 * 文本：只用系统 serif + token 字号，不引入 MaterialTheme（GL-032 关 MaterialTheme）。
 */
@Composable
fun InkText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Tokens.TextPrimary,
    sizeSp: Float = 15f,
    weight: FontWeight = FontWeight.Normal,
    lineHeightSp: Float = 22f,
    letterSpacingSp: Float = 0f,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = sizeSp.sp,
            fontWeight = weight,
            lineHeight = lineHeightSp.sp,
            letterSpacing = letterSpacingSp.sp,
            fontFamily = FontFamily.Serif,
        ),
    )
}

/** 无 ripple 点击（GL-032 禁 Material 默认 ripple）。 */
fun Modifier.tapable(onTap: () -> Unit): Modifier =
    this.pointerInput(Unit) { detectTapGestures { onTap() } }

/**
 * 墨触（设计系统契约 §四 InkButton）：按下泛朱砂 0→8%、120ms 回落，无 Material ripple。
 * 用 clickable(indication = null)：保留无障碍语义与 onClick 语义，但不画 Material 波纹。
 */
@Composable
fun Modifier.inkButton(onTap: () -> Unit, shape: Shape = RectangleShape): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val tint by animateColorAsState(
        targetValue = if (pressed) Tokens.TextAccent.copy(alpha = 0.08f) else Color.Transparent,
        animationSpec = tween(durationMillis = Tokens.DUR_MICRO),
        label = "inkTouch",
    )
    return this
        .clip(shape)
        .background(tint, shape)
        .clickable(interactionSource = source, indication = null, onClick = onTap)
}

@Composable
fun InkDivider(modifier: Modifier = Modifier) {
    Canvas(
        modifier
            .fillMaxWidth()
            .height(1.dp),
    ) {
        drawGoldHairline(size.height / 2f, alpha = 0.45f)
    }
}

/** 纸面板：上浅下深的宣纸渐层 + 金线描边（不再是一块死板的纯色矩形）。 */
@Composable
fun InkPanel(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(Tokens.RADIUS_CARD.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(listOf(Tokens.BgSurface, Tokens.BgPage.copy(alpha = 0.78f))),
                shape,
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Tokens.BrandGold.copy(alpha = 0.55f),
                        Tokens.ColorDivider,
                        Tokens.BrandGold.copy(alpha = 0.30f),
                    ),
                ),
                shape = shape,
            ),
        content = content,
    )
}

/** 朱砂小印（微歪 -3°，模拟盖章的手写气）。 */
@Composable
fun SealBadge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .graphicsLayer { rotationZ = -3f }
            .clip(RoundedCornerShape(4.dp))
            .background(Tokens.TextAccent)
            .padding(horizontal = 7.dp, vertical = 4.dp),
    ) {
        InkText(text, color = Tokens.BgPage, sizeSp = 11f, weight = FontWeight.Bold, lineHeightSp = 14f, letterSpacingSp = 1f)
    }
}

/**
 * 统一顶栏：左「‹ 书架」墨触返回、中题、右可插槽；底下一根两端透的金线。
 * 五个子屏共用，避免每一屏各写一套导致间距/字号漂移。
 */
@Composable
fun ScreenTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Tokens.SPACE_PAGE.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                InkText(
                    "‹ 书架",
                    Modifier
                        .inkButton(onBack, RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    color = Tokens.TextSecondary,
                    sizeSp = 15f,
                )
            } else {
                Spacer(Modifier.width(48.dp))
            }
            Spacer(Modifier.weight(1f))
            InkText(title, sizeSp = 17f, weight = FontWeight.SemiBold, letterSpacingSp = 2f)
            Spacer(Modifier.weight(1f))
            Box(Modifier.width(56.dp), contentAlignment = Alignment.CenterEnd) { trailing?.invoke() }
        }
        InkDivider(Modifier.padding(horizontal = Tokens.SPACE_PAGE.dp))
    }
}

/** 小节标题：左一根朱砂竖杠 + 标题 + 右侧极淡的副文。 */
@Composable
fun SectionLabel(title: String, hint: String = "", modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(3.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Tokens.TextAccent),
        )
        Spacer(Modifier.width(8.dp))
        InkText(title, sizeSp = 14f, weight = FontWeight.SemiBold, letterSpacingSp = 1.5f, lineHeightSp = 18f)
        Spacer(Modifier.weight(1f))
        if (hint.isNotEmpty()) {
            InkText(hint, color = Tokens.TextTertiary, sizeSp = 11f, lineHeightSp = 16f)
        }
    }
}

/**
 * 每屏四态模板（GL-022：不允许空白态或崩溃）：Loading / Empty / Error / Ready。
 * 对照版要求每个内容屏都经 StateFrame 出内容，缺态即编译不过（when 穷尽）。
 */
sealed class UiState {
    data object Loading : UiState()
    data object Empty : UiState()
    data class Error(val message: String) : UiState()
    data class Ready(val text: String) : UiState()
}

@Composable
fun StateFrame(
    state: UiState,
    emptyText: String = "暂无可阅内容",
    onRetry: (() -> Unit)? = null,
    content: @Composable (String) -> Unit,
) {
    when (state) {
        is UiState.Loading -> CenterHint("展卷中…")
        is UiState.Empty -> CenterHint(emptyText)
        is UiState.Error -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Tokens.SPACE_PAGE.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            InkText("未能载入 · 已兜底", color = Tokens.TextAccent, sizeSp = 16f, weight = FontWeight.SemiBold)
            Spacer(Modifier.height(Tokens.SPACE_S.dp))
            InkText(state.message, color = Tokens.TextSecondary, sizeSp = 13f)
            Spacer(Modifier.height(Tokens.SPACE_S.dp))
            InkText("经卷仍在，换一册即可继续。", color = Tokens.TextTertiary, sizeSp = 12f)
            if (onRetry != null) {
                Spacer(Modifier.height(Tokens.SPACE_CARD.dp))
                InkText(
                    "重试",
                    modifier = Modifier
                        .inkButton(onRetry, RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    color = Tokens.TextAccent,
                    sizeSp = 14f,
                )
            }
        }
        is UiState.Ready -> content(state.text)
    }
}

@Composable
fun CenterHint(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        InkText(text, color = Tokens.TextTertiary, sizeSp = 15f, letterSpacingSp = 1f)
    }
}