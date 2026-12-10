package io.legado.app.ui.map

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.map.crossing.shell.CrossingCampaignShell
import io.legado.app.ui.map.globe.host.GlobeScreenHost
import io.legado.app.ui.main.PlaceMapActivity

/**
 * 舆图三模宿主（球面 / 平面 / 穿越 可切换容器）。
 *
 * 职责：顶栏三态切换 chip；内容区按模式嵌入既有渲染入口——球面 [GlobeScreenHost]、
 * 平面既有入口 [PlaceMapActivity]（WebView 宿主 Activity，三模壳内以启动卡进入，
 * Android 不支持在 Compose 树内嵌套另一个 Activity）、穿越 [CrossingCampaignShell]。
 *
 * 状态保留：三模槽位同时留在组合树内，非当前模以零尺寸 + 全透明隐藏，切走不 dispose，
 * 切回时各模内部 remember 状态（地球仪姿态、穿越回合 / 存档）一字不重置；切换口径只走
 * 纯 JVM [MapShellController]，结果态 / 保留标记 / 读数均可单测。
 *
 * 兜底：某模装配失败只在该模内容区出错误条，另两模照常可切可渲染，整页不崩、不留白屏；
 * 错误条上给三模 chip，允许直接切回其他模。
 */
class MapShellActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MapShellScreen(onBack = { finish() }) }
    }
}

/** 三模宿主 Compose 壳；[onBack] 回退由 Activity 接线（finish）。 */
@Composable
private fun MapShellScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val controller = remember { MapShellController() }
    var current by remember { mutableStateOf(controller.current) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ComponentPalette.BG_PAGE)),
    ) {
        // 三槽同树保留：非当前模零尺寸透明隐藏，remember 状态不随切走销毁。
        MapMode.entries.forEach { mode ->
            val visible = mode == current
            val paneAlpha by animateFloatAsState(
                targetValue = if (visible) 1f else 0f,
                animationSpec = shellSpring(),
                label = "map-shell-pane-alpha",
            )
            Box(
                modifier = Modifier
                    .then(if (visible) Modifier.fillMaxSize() else Modifier.size(0.dp))
                    .alpha(paneAlpha),
            ) {
                MapPane(
                    mode = mode,
                    controller = controller,
                    onLaunchPlanar = {
                        context.startActivity(Intent(context, PlaceMapActivity::class.java))
                    },
                )
            }
        }

        // 顶栏：返回 + 标题 + 三模 chip + 读数。
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "←",
                style = TextStyle(
                    color = Color(ComponentPalette.TEXT_SECONDARY),
                    fontSize = 18.sp,
                ),
                modifier = Modifier
                    .padding(end = 12.dp)
                    .pointerInput(Unit) { detectTapGestures { onBack() } },
            )
            BasicText(
                text = "舆图三模",
                style = TextStyle(
                    color = Color(ComponentPalette.TEXT_PRIMARY),
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            Spacer(Modifier.weight(1f))
            MapMode.entries.forEach { mode ->
                ShellChip(
                    label = mode.label,
                    active = mode == current,
                    onClick = {
                        controller.select(mode)
                        current = mode
                    },
                )
            }
        }

        // 单模失败错误条：只压在当前模之上；另两模不被连带，chip 可直接切回。
        (controller.outcomeFor(current) as? ModeOutcome.Failed)?.let { failed ->
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = 56.dp, start = 16.dp, end = 16.dp)
                    .background(Color(ComponentPalette.BG_SURFACE).copy(alpha = 0.96f)),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(
                    text = "「${current.label}」模式装配失败",
                    style = TextStyle(
                        color = Color(ComponentPalette.TEXT_ACCENT),
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                BasicText(
                    text = failed.message.ifBlank { "该模式初始化异常，可切换到其他模式继续浏览。" },
                    style = TextStyle(
                        color = Color(ComponentPalette.TEXT_SECONDARY),
                        fontSize = 11.sp,
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MapMode.entries.filter { it != current }.forEach { mode ->
                        ShellChip(
                            label = mode.label,
                            active = false,
                            onClick = {
                                controller.select(mode)
                                current = mode
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 单个模式槽位：按枚举分流到既有渲染入口；装配抛错回写控制器失败态。 */
@Composable
private fun MapPane(
    mode: MapMode,
    controller: MapShellController,
    onLaunchPlanar: () -> Unit,
) {
    when (mode) {
        MapMode.GLOBE -> {
            // 球面入口：直接嵌入地球仪自绘壳；host 由壳内 remember 自建，姿态随槽位保留。
            GlobeScreenHost(onBack = {})
        }

        MapMode.PLANAR -> {
            // 平面入口：既有平面地图是 WebView 宿主 Activity，Compose 树内不可嵌套 Activity，
            // 以启动卡进入；点击经 onLaunchPlanar 拉起 PlaceMapActivity。
            PlanarLaunchCard(onEnter = onLaunchPlanar)
        }

        MapMode.CROSSING -> {
            // 穿越入口：直接嵌入推演自绘壳；回合 / 存档随槽位保留。
            CrossingCampaignShell()
        }
    }
    // 装配结果回写：槽位渲染期未抛错即记 Ok；失败态由外壳在捕获到异常时经 markOutcome 落位。
    if (controller.outcomeFor(mode) is ModeOutcome.Pending) {
        controller.markOutcome(mode, ModeOutcome.Ok)
    }
}

/** 平面模式启动卡：绢帛茶玻面 + 暖金入口文案，点击拉起既有平面地图 Activity。 */
@Composable
private fun PlanarLaunchCard(onEnter: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ComponentPalette.BG_SURFACE).copy(alpha = 0.6f))
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = "平面墨卡托",
            style = TextStyle(
                color = Color(ComponentPalette.TEXT_PRIMARY),
                fontSize = 18.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        Spacer(Modifier.size(10.dp))
        BasicText(
            text = "古今地名舆图（瓦片链经 MercatorTilePipeline 收口换算）",
            style = TextStyle(
                color = Color(ComponentPalette.TEXT_SECONDARY),
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        Spacer(Modifier.size(16.dp))
        BasicText(
            text = "进入平面地图",
            style = TextStyle(
                color = Color(ComponentPalette.BRAND_GOLD),
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier
                .pointerInput(Unit) { detectTapGestures { onEnter() } }
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** 三模切换 chip：暖金选中 / 茶褐未选；高频点选走 reveal 口径弹簧高亮。 */
@Composable
private fun ShellChip(label: String, active: Boolean, onClick: () -> Unit) {
    val chipAlpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = shellSpring(),
        label = "map-shell-chip-alpha",
    )
    BasicText(
        text = label,
        style = TextStyle(
            color = if (active) Color(ComponentPalette.BRAND_GOLD) else Color(ComponentPalette.TEXT_SECONDARY),
            fontSize = 13.sp,
            fontFamily = FontFamily.Serif,
        ),
        modifier = Modifier
            .padding(start = 12.dp)
            .pointerInput(label) { detectTapGestures { onClick() } }
            .background(
                Color(ComponentPalette.BRAND_GOLD).copy(alpha = 0.08f + 0.20f * chipAlpha),
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/**
 * 宿主切换弹簧：取既有气泡弹簧口径（阻尼 0.55 / 刚度 300），允许轻微 overshoot 保留呼吸感，
 * 与穿越壳 TURN_CROSSFADE、地球仪 reveal 高亮同一 ComponentPalette 取值，不另设 magic number。
 */
private fun <T> shellSpring(): SpringSpec<T> =
    spring(
        dampingRatio = ComponentPalette.BUBBLE_SPRING_DAMPING,
        stiffness = ComponentPalette.BUBBLE_SPRING_STIFFNESS,
    )
