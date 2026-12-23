package io.legado.app.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.map.crossing.shell.CrossingCampaignShell
import io.legado.app.ui.map.guide.MapGuideOverlay
import io.legado.app.ui.map.guide.MapGuidePrefStore
import io.legado.app.ui.map.guide.MapGuideStateMachine
import io.legado.app.ui.map.guide.rememberMapGuideMachine
import io.legado.app.ui.map.globe.astro.contract.SkyViewMode
import io.legado.app.ui.map.globe.host.GlobeHostController
import io.legado.app.ui.map.globe.host.GlobeScreenHost
import io.legado.app.ui.map.globe.host.MapLayerToggles
import io.legado.app.ui.map.sandbox.SandboxScreenHost
import io.legado.app.ui2.skin.compose.LocalSkin

/** 单个模式槽位：按枚举分流到既有渲染入口；装配抛错回写控制器失败态。 */
@Composable
internal fun MapPane(
    mode: MapMode,
    controller: MapShellController,
    active: Boolean,
    layerToggles: MapLayerToggles,
    request: MapShellEntry.Request,
    onLaunchPlanar: () -> Unit,
    onSwitchGlobe: () -> Unit,
    onSwitchSky: () -> Unit,
    onSwitchCrossing: () -> Unit,
) {
    // 引导状态机：平面 / 穿越 / 沙盘三槽复用同一浮层与持久化口；完成 / 跳过标志落偏好，后续不再自动弹出。
    val guideMachine = rememberMapGuideMachine()
    when (mode) {
        MapMode.GLOBE -> {
            // 球面入口：直接嵌入地球仪自绘壳；host 由壳内 remember 自建，姿态随槽位保留。
            // onOpenSky 把「星图」改成切槽位而不是另起 Activity：天球星空是同一壳的第四视图（N-019）。
            // host 由壳内 remember 自建但带共享开关：状态随槽位保留，开关跨槽一致。
            // 壳内自建的两个 host 要自己把「网络档位 + 随包素材登记」补齐：这两件事原先只在
            // GlobeActivity 里做，壳里漏做的话，在线用户也会被当成离线走缓存/程序化兜底。
            // 宿主工厂包一层 runCatching：装配期异常若直接冒泡，Compose 会把整页炸掉（用户看到闪退，
            // 而不是「这一页坏了」）。收成 Failed 态后，失败条与 chip 重试接手，整页不崩。
            val globeHost = remember {
                runCatching {
                    GlobeHostController(layerToggles = layerToggles).apply { primeHostForShell() }
                }.getOrNull()
            }
            if (globeHost == null) {
                LaunchedEffect(mode) {
                    controller.markOutcome(mode, ModeOutcome.Failed("球面宿主初始化异常"))
                }
                PaneFailureCard(reason = "球面宿主初始化异常")
                return
            }
            // 入口定位键：地名气泡 / 专题卡带来的经纬度要真的把镜头飞过去，
            // 否则「点鄢陵进来」和「随手点地图进来」看到的是同一张默认视角，入口等于没带参数。
            LaunchedEffect(request) {
                val lat = request.lat
                val lng = request.lng
                if (request.hasFocus && lat != null && lng != null) globeHost.flyTo(lat, lng)
            }
            GlobeScreenHost(
                host = globeHost,
                onBack = {},
                onOpenSky = { onSwitchSky() },
                onOpenReplay = { onSwitchCrossing() },
                hostedInShell = true,
                active = active,
                guideKey = MapGuidePrefStore.KEY_GLOBE,
            )
        }

        MapMode.PLANAR -> {
            // 平面入口：既有平面地图是 WebView 宿主 Activity，Compose 树内不可嵌套 Activity，
            // 以启动卡进入；点击经 onLaunchPlanar 拉起 PlaceMapActivity。
            Box(Modifier.fillMaxSize()) {
                PlanarLaunchCard(onEnter = onLaunchPlanar, onSwitchGlobe = onSwitchGlobe)
                SlotGuideOverlay(
                    guideKey = MapGuidePrefStore.KEY_PLANAR,
                    machine = guideMachine,
                    title = "平面导引",
                    steps = listOf(
                        "进入平面地图查看古今地名舆图。",
                        "断网时可先切球面，程序化底图离线也能看。",
                    ),
                )
            }
        }

        MapMode.CROSSING -> {
            // 穿越入口：直接嵌入推演自绘壳；回合 / 存档随槽位保留。
            Box(Modifier.fillMaxSize()) {
                CrossingCampaignShell()
                SlotGuideOverlay(
                    guideKey = MapGuidePrefStore.KEY_CROSSING,
                    machine = guideMachine,
                    title = "推演导引",
                    steps = listOf(
                        "进入推演战役，通过军令面板下达进攻、外交指令。",
                        "回合推进查看势力消长与回执提示。",
                    ),
                )
            }
        }

        MapMode.SANDBOX -> {
            // 沙盘入口：3D 地形沙盘自绘壳，相机 / 焦点随槽位 remember 保留，切回不重置姿态。
            Box(Modifier.fillMaxSize()) {
                SandboxScreenHost(modifier = Modifier.fillMaxSize())
                SlotGuideOverlay(
                    guideKey = MapGuidePrefStore.KEY_SANDBOX,
                    machine = guideMachine,
                    title = "沙盘导引",
                    steps = listOf(
                        "拖动平移、双指缩放地形沙盘，点选节点查看要点。",
                        "双击复位视角；相机姿态随槽位保留，切回不重置。",
                    ),
                )
            }
        }

        MapMode.SKY -> {
            // 星空入口：同一地球壳，进来先 enterSky 切到天外态；槽位常驻使星空选中星在切走后仍在。
            val skyHost = remember {
                // 走宿主级 enterSky：它带模式互斥（在道相时先退道相），直接摸门面会绕过互斥。
                runCatching {
                    GlobeHostController(layerToggles = layerToggles).apply {
                        primeHostForShell()
                        enterSky(SkyViewMode.SKY_HEAVEN)
                    }
                }.getOrNull()
            }
            if (skyHost == null) {
                LaunchedEffect(mode) {
                    controller.markOutcome(mode, ModeOutcome.Failed("星空宿主初始化异常"))
                }
                PaneFailureCard(reason = "星空宿主初始化异常")
                return
            }
            GlobeScreenHost(
                host = skyHost,
                onBack = {},
                // 星空槽里的「星图」签再点一次就是「还在星空」：给一个切槽位的空转实现，
                // 而不是留 null 让宿主去起 SkyActivity——壳里再起一个星空页，返回栈会多一层。
                onOpenSky = { onSwitchSky() },
                onOpenReplay = { onSwitchCrossing() },
                hostedInShell = true,
                active = active,
                guideKey = MapGuidePrefStore.KEY_SKY,
            )
        }
    }
    // 装配结果回写：槽位渲染期未抛错即记 Ok；失败态由失败分支在 return 之前经 markOutcome 落位。
    // 为什么放进 LaunchedEffect 而不是组合体直写：组合阶段改 snapshot 状态是 Compose 明令禁止的，
    // 且五个槽同帧装配时会互相触发无意义的重组合；副作用交还 Effect，槽位渲染本身保持纯读。
    LaunchedEffect(mode) {
        if (controller.outcomeFor(mode) is ModeOutcome.Pending) {
            controller.markOutcome(mode, ModeOutcome.Ok)
        }
    }
}

/**
 * 单槽装配失败的占位卡：不空白、不灰屏，明说「哪一槽坏了 + 怎么办」。
 *
 * 为什么不是整页错误页：五个槽位是同一壳里的兄弟，一槽坏只该占自己那一格；
 * 用户还能直接点顶栏切到别的槽（失败条上的 chip 就是给这一步用的）。
 * 为什么文字里要说「切到别的视图」：坏了的时候用户不知道壳还有别的槽可用，会以为整个舆图打不开。
 */
@Composable
internal fun PaneFailureCard(reason: String) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised).copy(alpha = 0.72f))
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.cardRadius),
            )
            .padding(ComponentTokens.space2Xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                text = reason,
                style = TextStyle(
                    color = Color(palette.warn),
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.size(ComponentTokens.spaceMd))
            BasicText(
                text = "可点顶部其它视图继续浏览，或再点本视图标签重试一次",
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

/**
 * 槽位引导浮层装配口：平面 / 穿越 / 沙盘三槽同口径挂载，底部让位与壳内球面 / 星空一致（176dp），
 * 不压图层 chips 与控制台；浮层不读相机姿态、不碰图层开关与选中态。
 */
@Composable
private fun BoxScope.SlotGuideOverlay(
    guideKey: String,
    machine: MapGuideStateMachine,
    title: String,
    steps: List<String>,
) {
    MapGuideOverlay(
        guideKey = guideKey,
        machine = machine,
        title = title,
        steps = steps,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(start = 16.dp, end = 16.dp, bottom = 176.dp),
    )
}
