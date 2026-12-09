package io.legado.app.ui2.emptystate

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin

/** 空搜索结果：带明确查询词但命中为零时出现；必须与「书架本来就空」分档，不给就地动作键，引导换词或清空筛选。 */
@Composable
fun EmptySearchResultsState(
    modifier: Modifier = Modifier,
    query: String? = null,
    title: String = "未找到相关内容",
    description: String? = "换个书名或关键词再试，也可清空筛选查看全部",
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val skin = LocalSkin.current
    val palette = skin.palette

    // 入场规格复用 [StateBlockMotion]；reduced 时位移 / 时长归一为 0，瞬切不抛异常。
    val motion = StateBlockMotion.rememberSpec(reduced = skin.motion.reduced)
    val riseAnimated by animateFloatAsState(
        targetValue = motion.riseOffsetPx.toFloat(),
        animationSpec = StateBlockMotion.riseSpring(motion),
        label = "emptySearchRise",
    )
    val alphaAnimated by animateFloatAsState(
        targetValue = 1f,
        animationSpec = StateBlockMotion.fadeIn(motion),
        label = "emptySearchFade",
    )

    Column(
        modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .graphicsLayer(alpha = alphaAnimated, translationY = riseAnimated)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SearchMedallion()

        if (title.isNotBlank()) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                ),
            )
        }

        val resolvedDescription = description ?: queryDescription(query)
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

        // 检索无果默认不渲染动作键；显式传入标签与回调时才放行，避免「看起来能点、点不动」。
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            ActionButton(label = actionLabel, onClick = onAction)
        }
    }
}

/** 检索无果徽记：虚线放大镜圆环 + 斜柄，圆心落一颗半透明淡金点，表达「无结果但非错误」。 */
@Composable
private fun SearchMedallion() {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .size(56.dp)
            .background(Color(palette.paperRaised), CircleShape)
            .border(1.dp, Color(palette.gold1), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp)) {
            val line = 1.1.dp.toPx()
            val w = size.width
            val h = size.height
            val ringCenter = Offset(w * 0.46f, h * 0.42f)
            val ringRadius = w * 0.20f

            drawCircle(
                Color(palette.ink3),
                radius = ringRadius,
                center = ringCenter,
                style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))),
            )
            // 斜柄：圆环右下向外延长。
            drawLine(
                Color(palette.ink3),
                start = Offset(w * 0.60f, h * 0.56f),
                end = Offset(w * 0.74f, h * 0.70f),
                strokeWidth = line,
            )
            // 半透明淡金点：金阶降淡一档，区别于首启实心金点。
            drawCircle(
                Color(palette.gold1).copy(alpha = SOFT_DOT_ALPHA),
                radius = w * 0.06f,
                center = ringCenter,
            )
        }
    }
}

/** 描金动作键：浮起纸面 + 描金细边；仅在显式传入时渲染。 */
@Composable
private fun ActionButton(label: String, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .background(Color(palette.paperRaised), CircleShape)
            .border(1.dp, Color(palette.gold1), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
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

/** 有查询词时在副文案里回显关键词；空白查询词回落通用提示。 */
private fun queryDescription(query: String?): String =
    if (!query.isNullOrBlank()) "未找到「$query」相关内容，换个关键词再试试"
    else "换个书名或关键词再试，也可清空筛选查看全部"

/** 半透明金点降淡档：介于实心金与纸白之间，表达「无结果但非错误」。 */
private const val SOFT_DOT_ALPHA: Float = 0.55f
