package io.legado.app.ui.map.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * MAP-GUIDE-01 · 引导状态机生产装配口：持久化走 [MapGuidePrefStore]，组合期重建不丢完成标志。
 */
@Composable
fun rememberMapGuideMachine(): MapGuideStateMachine {
    val store = remember { MapGuidePrefStore }
    return remember { MapGuideStateMachine(store) }
}

/**
 * 地图 / 场景引导浮层（与主渲染解耦：浮层独立挂载，不随 3D 帧节拍重建）。
 *
 * 〔口径〕首展由状态机判定；完成 / 跳过同口径落持久化，后续不再自动出现；主动重看由宿主
 * 以 `openedManually` 重新进入。浮层只承载文案与两枚动作钮，不碰相机姿态、图层开关与选中态。
 *
 * @param guideKey 引导场景键（见 [MapGuidePrefStore] 已知键）
 * @param machine 引导状态机；生产用 [rememberMapGuideMachine]
 * @param title 浮层标题
 * @param steps 分步说明文案（逐行陈列；空表只出标题与动作钮）
 */
@Composable
fun MapGuideOverlay(
    guideKey: String,
    machine: MapGuideStateMachine,
    title: String,
    steps: List<String>,
    modifier: Modifier = Modifier,
) {
    var visible by remember(guideKey) { mutableStateOf(false) }
    LaunchedEffect(guideKey) {
        if (machine.shouldShow(guideKey, openedManually = false)) {
            machine.begin(guideKey)
            visible = true
        }
    }
    if (!visible) return

    val palette = LocalSkin.current.palette
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised).copy(alpha = 0.96f))
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.cardRadius),
            )
            .padding(ComponentTokens.spaceXl),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 16.sp,
                fontFamily = InkFonts.composeTitleFamily,
            ),
        )
        steps.forEachIndexed { index, step ->
            BasicText(
                text = "${index + 1}. $step",
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GuideChip(
                label = "跳过",
                active = false,
                onClick = {
                    machine.skip(guideKey)
                    visible = false
                },
            )
            GuideChip(
                label = "知道了",
                active = true,
                onClick = {
                    machine.complete(guideKey)
                    visible = false
                },
            )
        }
    }
}

/** 浮层动作钮：暖金选中 / 茶褐未选；不挂 Material ripple，与壳内 chip 同一触觉口径。 */
@Composable
private fun GuideChip(label: String, active: Boolean, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    BasicText(
        text = label,
        style = TextStyle(
            color = if (active) Color(palette.textPrimary) else Color(palette.textSecondary),
            fontSize = 14.sp,
            fontFamily = InkFonts.composeFamily,
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(
                if (active) Color(palette.paperBase).copy(alpha = 0.6f)
                else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
    )
}
