package io.legado.app.ui.map.replay

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import io.legado.app.help.audio.bgm.BgmController
import io.legado.app.help.audio.bgm.BgmSwitch
import io.legado.app.service.AudioPlayService
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * BGM 三态喇叭（切片-22:70 沙盘页右上角）：ON 全开 / LOW 低音量 / OFF 静音，点一下轮转。
 *
 * 为什么放本壳：BGM 喂入与 duck 都在 ReplayScreenHost 链路，喇叭与阶段轨同层，不另设设置页入口。
 * 档位经 [BgmController.cycleSwitch] 立即落盘（AppConfig.bgmSwitch）；重进页面由持久化 store
 * 读回一致状态。用户音乐在播时显式显示「已让位给你的音乐」，不让用户误以为喇叭故障。
 * 失败时怎样：控制器桩未绑 / 偏好缺失时 [BgmController.currentSwitch] 回退 ON；点击轮转不抛异常到 UI。
 */
@Composable
internal fun BgmSpeakerButton(modifier: Modifier = Modifier) {
    val palette = LocalSkin.current.palette
    // 本地镜像档位：点击轮转后立即刷新图标；初始值从控制器（已绑持久化 store）读回。
    var switch by remember { mutableStateOf(BgmController.currentSwitch) }
    // 用户音乐优先闸：落文播放器在播时 BGM 池不启新轨；每帧重组时重读，状态变化即刷新提示。
    val userMusicPlaying = AudioPlayService.isPlaying
    val icon = when (switch) {
        BgmSwitch.ON -> "🔊"
        BgmSwitch.LOW -> "🔈"
        BgmSwitch.OFF -> "🔇"
    }
    val stateLabel = when {
        userMusicPlaying -> "已让位给你的音乐"
        // 素材缺失 / 解码失败的弱提示（切片-22:82）：不假装有声，图标文字同时给出降级原因。
        BgmController.bgmDegraded -> "BGM 素材缺失，仅音效"
        switch == BgmSwitch.ON -> "BGM 开"
        switch == BgmSwitch.LOW -> "BGM 低音量"
        else -> "BGM 关"
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "replay-speaker-press",
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            .background(
                if (pressed) Color(palette.surfaceOverlay) else Color(palette.paperRaised),
            )
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .semantics {
                contentDescription = "$stateLabel；点击切换 BGM 档位（开 / 低音量 / 关）"
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                switch = BgmController.cycleSwitch()
            }
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = stateLabel,
            style = TextStyle(
                color = Color(palette.textTertiary),
                fontSize = ComponentTokens.fontSize11,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        Spacer(Modifier.width(ComponentTokens.spaceSm))
        BasicText(
            text = icon,
            style = TextStyle(color = Color(palette.gold1), fontSize = 16.sp),
        )
    }
}
