package io.legado.app.ui2.emptystate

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.core.emptystate.fallback.FallbackPlan
import io.legado.app.core.emptystate.text.StateCopy
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 居中兜底块：图标徽记 + 标题 + 说明 + 动作键，四件按皮肤色板落色。
 *
 * 约束：只用 [BasicText]（foundation 文本），不引 material3；颜色一律取
 * [LocalSkin.current.palette]，不硬编码色值。文案为空的行直接不渲染，不留空白行。
 *
 * @param copy 三档成品文案。
 * @param plan 兜底计划；为 null 或动作键为空时不渲染动作键。
 * @param onAction 动作键点击回调，由容器取首选动作后上抛。
 */
@Composable
fun StateBlock(
    copy: StateCopy,
    plan: FallbackPlan?,
    onAction: () -> Unit = {},
) {
    val palette = LocalSkin.current.palette

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IconBadge(title = copy.title)

            if (copy.title.isNotBlank()) {
                BasicText(
                    text = copy.title,
                    style = TextStyle(color = Color(palette.textPrimary)),
                )
            }

            if (copy.description.isNotBlank()) {
                BasicText(
                    text = copy.description,
                    style = TextStyle(color = Color(palette.textSecondary)),
                )
            }

            if (plan != null && copy.actionLabel.isNotBlank()) {
                ActionButton(label = copy.actionLabel, onAction = onAction)
            }
        }
    }
}

/** 图标徽记：浮起纸面 + 描金细边，内落标题首字；无标题时落一墨点。 */
@Composable
private fun IconBadge(title: String) {
    val palette = LocalSkin.current.palette
    val mark = title.trim().firstOrNull()?.toString() ?: "·"
    Box(
        Modifier
            .size(56.dp)
            .background(Color(palette.paperRaised), CircleShape)
            .border(1.dp, Color(palette.gold1), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(mark, style = TextStyle(color = Color(palette.textSecondary)))
    }
}

/** 动作键：浮起纸面 + 描金细边；点击回调上层，文案取净化后的动作键。 */
@Composable
private fun ActionButton(label: String, onAction: () -> Unit) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .background(Color(palette.paperRaised), CircleShape)
            .border(1.dp, Color(palette.gold1), CircleShape)
            .clickable(onClick = onAction)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        BasicText(label, style = TextStyle(color = Color(palette.textPrimary)))
    }
}
