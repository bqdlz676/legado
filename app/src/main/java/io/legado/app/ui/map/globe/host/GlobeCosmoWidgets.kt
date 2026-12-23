package io.legado.app.ui.map.globe.host

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.unit.dp
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
import io.legado.app.ui.map.globe.astro.cosmo.AstroSfxSoundPoolAdapter
import io.legado.app.ui.map.globe.astro.cosmo.AstroSfxWire
import io.legado.app.ui.map.globe.astro.ui.YuelingSheet
import io.legado.app.ui.map.globe.astro.ui.cosmo.CalendarPlate
import io.legado.app.ui.map.globe.astro.ui.cosmo.GuaStrip
import io.legado.app.ui.map.globe.astro.ui.cosmo.JieqiDial

/**
 * 道相（N-020）四挂件与月令卡挂载（从 [GlobeScreenHost] 下沉）：卦条、历法牌、节气盘、
 * 月令 Sheet 的布局落位、月令卡开关回收与系统返回键兜底。
 *
 * 〔职责〕只管挂件层的组合与本地开关：[cosmo] 为 null 时四件一律不渲染（零残留）；
 * 退出道相时月令卡开关一并回收，快照 null 后不留半张卡；卡开着时返回键先收卡再退页。
 *
 * 〔不负责〕不决定道相进入 / 退出（顶栏签调门面 enterCosmo / exitCosmo）；不读相机与选中态；
 * 降级档位由宿主逐帧经 [host] 传下，子件不自己另读控制器。
 */
@Composable
internal fun GlobeCosmoWidgets(
    host: GlobeHostController,
    cosmo: CosmoState?,
) {
    var yuelingOpen by remember { mutableStateOf(false) }
    // 退出道相时月令卡开关一并回收；快照 null 后不留半张卡（跨态约束 1：返回后相位一字不差）。
    LaunchedEffect(cosmo == null) {
        if (cosmo == null) yuelingOpen = false
    }
    // 包裹一层满屏 Box：四个挂件按 BoxScope 对齐到四缘，等价于原宿主外层 Box 的子件落位。
    Box(Modifier.fillMaxSize()) {
        if (cosmo != null) {
            // 降级 L3 只在挂件侧可观测：档位由宿主逐帧传下去，子件不自己读控制器。
            val degradeLevel = host.cosmoDegrade.level
            GuaStrip(
                state = cosmo,
                enabled = true,
                stripStatic = degradeLevel.stripStatic,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    // 高度有界才可竖滚（无界高度 + verticalScroll 会抛 infinity 约束）；
                    // 0.72 留出顶栏与底部挂件，短屏也不压到历法牌。
                    .fillMaxHeight(0.72f)
                    .padding(start = 12.dp),
            )
            CalendarPlate(
                state = cosmo,
                enabled = true,
                onOpen = { yuelingOpen = true },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 150.dp),
            )
            JieqiDial(
                state = cosmo,
                enabled = true,
                onSnapToJieqi = { jieqi ->
                    // 律徽点节气：挂节气音效生产适配器；槽位未登记 / 池未就绪由 InkSoundPool 静默 no-op。
                    AstroSfxWire.playJieqi(AstroSfxSoundPoolAdapter)
                    host.snapCosmoToJieqi(jieqi)
                },
                onResetToLive = { host.resetCosmoClock() },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 120.dp),
            )
            // 系统返回键先收卡再退页：卡开着却直接退出整页，用户会以为刚看的内容被吞了。
            BackHandler(enabled = yuelingOpen) { yuelingOpen = false }
            if (yuelingOpen) {
                // 卡外轻点即收：半屏卡的默认手势期望，否则用户只能去找那个「关闭」字。
                // 透明遮罩而不是加一层暗底：月令卡只是信息层，压暗整个球面会把道相图元一起吃掉。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures { yuelingOpen = false } },
                )
                YuelingSheet(
                    state = cosmo,
                    onDismiss = { yuelingOpen = false },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp),
                )
            }
        }
    }
}
