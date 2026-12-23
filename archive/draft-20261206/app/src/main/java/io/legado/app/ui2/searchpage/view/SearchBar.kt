package io.legado.app.ui2.searchpage.view

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 全库搜索输入框：自绘 [BasicTextField]，单行，暖金细边随聚焦弹簧过渡。
 *
 * 状态与点击后果：
 * - [query] 为受控输入串；每次改字回调 [onQuery]，由上层持有输入态；
 * - 输入法搜索键 / 提交动作回调 [onSubmit]，上层据此发起检索；
 * - 关键词非空时右侧出现清空键，点击回调 [onClear]，只清输入、不发检索；
 * - 聚焦时描金边由弹簧（参数取皮肤 motion）淡入，失焦回落到细线；reduced 动效由弹簧参数自身兜底。
 * 颜色全部取自 `LocalSkin.current.palette`，组件内不硬编码色值。
 */
@Composable
fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }

    val focusProgress by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = spring(
            stiffness = spec.motion.springStiffness,
            dampingRatio = spec.motion.springDamping,
        ),
        label = "search-bar-focus",
    )
    val borderColor = Color(spec.palette.gold1).copy(alpha = 0.35f + 0.55f * focusProgress)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(spec.palette.paperSunken), RoundedCornerShape(12.dp))
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontSize = 15.sp,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { innerTextField ->
                if (query.isEmpty()) {
                    BasicText(
                        text = "搜索全库…",
                        style = TextStyle(
                            color = Color(spec.palette.textTertiary),
                            fontSize = 15.sp,
                        ),
                    )
                }
                innerTextField()
            },
        )
        if (query.isNotEmpty()) {
            BoxClearButton(onClear = onClear)
        }
    }
}

/** 清空键：浮起纸面小钮，点击回调上层清空输入；不持状态。 */
@Composable
private fun BoxClearButton(onClear: () -> Unit) {
    val spec = LocalSkin.current
    Row(
        Modifier
            .clickable(onClick = onClear)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "✕",
            style = TextStyle(
                color = Color(spec.palette.textSecondary),
                fontSize = 14.sp,
            ),
        )
    }
}
