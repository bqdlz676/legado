package io.legado.app.contrast.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.contrast.design.Tokens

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
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = sizeSp.sp,
            fontWeight = weight,
            lineHeight = lineHeightSp.sp,
            fontFamily = FontFamily.Serif,
        ),
    )
}

/** 无 ripple 点击（GL-032 禁 Material 默认 ripple）。 */
fun Modifier.tapable(onTap: () -> Unit): Modifier =
    this.pointerInput(Unit) { detectTapGestures { onTap() } }

@Composable
fun InkDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Tokens.ColorDivider),
    )
}

@Composable
fun InkPanel(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(Tokens.RADIUS_CARD.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(Tokens.BgSurface)
            .border(1.dp, Tokens.ColorDivider, shape),
        content = content,
    )
}

/** 朱砂小印。 */
@Composable
fun SealBadge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
            .background(Tokens.TextAccent)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        InkText(text, color = Tokens.BgPage, sizeSp = 11f, weight = FontWeight.Bold, lineHeightSp = 14f)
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
                InkText("重试", modifier = Modifier.tapable(onRetry).padding(Tokens.SPACE_S.dp), color = Tokens.TextAccent, sizeSp = 14f)
            }
        }
        is UiState.Ready -> content(state.text)
    }
}

@Composable
fun CenterHint(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        InkText(text, color = Tokens.TextTertiary, sizeSp = 15f)
    }
}