package io.legado.app.ui.widget.dialog

import android.app.Dialog
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.components.ComponentTokens

/**
 * 等待提示弹窗（C7 贴皮迁移：旧 XML 布局 / 视图绑定 / 主题进度条已移除，
 * 改为 Compose 自绘墨色卡片：三枚蚕丝金呼吸点 + 文案；颜色只取 [ComponentTokens]，不内联 hex）。
 *
 * 对外命令式 API 与旧件逐字保留：构造 [Context]、[setText]、[show]、[dismiss]，
 * 调用方（Activity / 旧 Dialog 内的协程回调）无需改动；默认文案回落 `R.string.loading`。
 */
@Suppress("unused")
class WaitDialog(context: Context) : Dialog(context) {

    private val message = mutableStateOf(context.getString(R.string.loading))

    init {
        setCanceledOnTouchOutside(false)
        setContentView(
            ComposeView(context).apply {
                setContent { WaitLoadingContent(message.value) }
            }
        )
    }

    fun setText(text: String): WaitDialog {
        message.value = text
        return this
    }

    fun setText(res: Int): WaitDialog {
        message.value = context.getString(res)
        return this
    }

}

@Composable
private fun WaitLoadingContent(message: String) {
    Row(
        modifier = Modifier
            .background(
                ComponentTokens.bgSurface,
                RoundedCornerShape(ComponentTokens.cardRadius),
            )
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WaitLoadingDots()
        Spacer(Modifier.width(12.dp))
        BasicText(
            text = message,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 13.sp13(),
            ),
        )
    }
}

@Composable
private fun WaitLoadingDots() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { index ->
            val anim = remember(index) { Animatable(0.25f) }
            LaunchedEffect(Unit) {
                anim.animateTo(
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = keyframes {
                            durationMillis = 600
                            0.25f at 0
                            1f at 100 + index * 80
                            0.25f at 600
                        },
                        repeatMode = RepeatMode.Restart,
                    ),
                )
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        ComponentTokens.brandGold.copy(alpha = anim.value),
                        RoundedCornerShape(50),
                    ),
            )
            if (index < 2) Spacer(Modifier.width(6.dp))
        }
    }
}

private fun Int.sp13() = androidx.compose.ui.unit.TextUnit(
    this.toFloat(),
    androidx.compose.ui.unit.TextUnitType.Sp,
)
