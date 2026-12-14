package io.legado.app.ui.main.splash

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.model.SkinPalette
import kotlinx.coroutines.isActive

/**
 * X40 开场动画场景（ui/main/splash 独占）：墨爆 → 绢帛横向展开 → 暖金辉光沿展开边缘扫过。
 *
 * 〔物理驱动〕画面全部数值来自 [X40SplashController] 快照：绢帛展开 / 辉光 / 墨爆释放由 core
 * 弹簧阻尼积分推进，墨粒由 core/inkburst 内核欧拉步进；本层只取状态绘制，不写第二套积分 / 补间。
 *
 * 〔首帧口径〕首帧组合即画深墨绢底，不出白屏；粒子待视口尺寸上报后再出生，避免 0 尺寸除零错位。
 * 重活（字典 / 内核装配 / 字体子集）仍在 App 既有后台协程，本场景主线程只做帧推进与绘制。
 *
 * 〔打断口径〕整幅画面响应任意按下 / 拖动：[X40SplashController.requestFinish] 立即收口直进主界面，
 * 不等弹簧静止、不等粒子排空。
 *
 * 〔清理口径〕帧循环随组合离开自动取消；[DisposableEffect] 退出时 [X40SplashController.dispose]
 * 清空在场表；控制器不持协程作用域、不注册监听 / 生命周期回调，退出后无常驻开销。
 *
 * @param onFinish 收口回调（进主界面的导航接线由宿主 Activity 完成）
 * @param controller 物理桥接控制器；默认 remember 持一份，随组合生命周期销毁
 */
@Composable
fun X40SplashScene(
    onFinish: () -> Unit,
    controller: X40SplashController = remember { X40SplashController() },
) {
    val density = LocalDensity.current.density
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    // 帧节拍：帧回调推进控制器后自增，组合读它才按帧重绘（对齐 welcome 场景长整型状态口径）。
    var frameTick by remember { mutableIntStateOf(0) }
    // 一次性收口闸门：只放行一次，避免组合重建导致「主界面闪一下又回启动页」。
    val finishGate = remember { X40FinishGate() }

    LaunchedEffect(Unit) {
        var lastNanos = System.nanoTime()
        while (isActive) {
            withFrameNanos { now ->
                val dtSec = (now - lastNanos) / 1_000_000_000.0
                lastNanos = now
                controller.step(dtSec)
                frameTick++
            }
            if (controller.isDone) break
        }
        if (finishGate.tryFire()) onFinish()
    }

    // 视口上报后回写控制器边界与档位；尺寸非法时控制器沿用旧边界，不抛穿透。
    LaunchedEffect(viewport, density) {
        controller.resize(viewport.width, viewport.height, density)
    }

    DisposableEffect(Unit) {
        onDispose { controller.dispose() }
    }

    // 读帧节拍注册重绘订阅；快照在组合期取，绘制期不再推进引擎（防同帧多次 draw 重复推进）。
    @Suppress("UNUSED_VARIABLE") val tick = frameTick
    // 组合期取当前皮肤色板槽，透传给私有绘制扩展；DrawScope 非组合期，自身不读 LocalSkin.current。
    val palette = LocalSkin.current.palette
    val snap = controller.snapshot()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewport = it }
            // 无障碍：整幅启动动画是纯 Canvas，无可读文本节点；给根节点一句等价文案，
            // 让读屏用户知道「正在进入落文」，不会以为 App 卡死。
            .semantics { contentDescription = "落文，正在进入书架" }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        // 点击 / 滑动任意按下即打断：Press 覆盖点按按下，Move 覆盖滑动途中的指针移动。
                        if (event.type == PointerEventType.Press || event.type == PointerEventType.Move) {
                            controller.requestFinish()
                        }
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawSplash(snap, density, palette)
        }
    }
}

/** 一次性收口闸门：同一实例只放行一次回调；宿主重建时可据此直接收口，不再等动画。 */
private class X40FinishGate {
    private var fired = false

    /** @return true 表示这一次应回调 onFinish；之后恒为 false。 */
    fun tryFire(): Boolean {
        if (fired) return false
        fired = true
        return true
    }
}

// —— 绘制层私有扩展（不进控制器，避免引入 Android 图形依赖到物理层）——

/**
 * 整帧绘制：深墨底 → 绢帛面板中心横向展开 → 墨粒 → 暖金辉光沿右展开边缘扫过。
 * 颜色只取组合期透传的 [SkinPalette] 槽位，不在画面里另写色值 / 尺寸副本。
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSplash(
    snap: X40SplashController.Snapshot,
    density: Float,
    palette: SkinPalette,
) {
    // 首帧 / 视口未上报：只画绢底，不出粒子，避免 0 尺寸下除零与错位。
    drawRect(Color(palette.textPrimary))
    if (size.width <= 0f || size.height <= 0f) return

    val w = size.width
    val h = size.height
    val cx = w / 2f

    // 绢帛面板：unfold 0 为居中窄帛带，1 为满幅；上下留深墨边。
    val halfWidth = w * (SILK_MIN_HALF + (1f - SILK_MIN_HALF) * snap.unfold)
    val panelTop = h * SILK_TOP_FRACTION
    val panelHeight = h * SILK_HEIGHT_FRACTION
    val panelLeft = cx - halfWidth
    val panelRight = cx + halfWidth

    drawRect(
        color = Color(palette.paperBase),
        topLeft = Offset(panelLeft, panelTop),
        size = Size(halfWidth * 2f, panelHeight),
    )

    // 帛面两侧暗边：绢帛厚薄感，取 surface 微黄，压在帛面左右窄条。
    val edgeStrip = w * SILK_EDGE_STRIP_FRACTION
    drawRect(
        color = Color(palette.paperRaised).copy(alpha = 0.55f),
        topLeft = Offset(panelLeft, panelTop),
        size = Size(edgeStrip, panelHeight),
    )
    drawRect(
        color = Color(palette.paperRaised).copy(alpha = 0.55f),
        topLeft = Offset(panelRight - edgeStrip, panelTop),
        size = Size(edgeStrip, panelHeight),
    )

    // 墨粒：墨色圆粒，粒幅随活力分化，透明度随剩余寿命衰减。
    for (p in snap.particles) {
        if (p.alpha <= 0.01f) continue
        val radius = PARTICLE_BASE_RADIUS_DP * p.size * density
        drawCircle(
            color = Color(palette.textPrimary).copy(alpha = p.alpha * 0.92f),
            radius = radius,
            center = Offset(p.x, p.y),
        )
    }

    // 暖金辉光：沿右展开边缘扫过；辉光强度随 glow 弹簧，边缘暖金细线 + 40dp 金色光晕。
    val glowAlpha = snap.glow.coerceIn(0f, 1f)
    if (glowAlpha > 0.01f) {
        val edgeX = panelRight
        val edgeY = panelTop + panelHeight / 2f

        val haloPaint = glowPaint.apply {
            clearShadowLayer()
            color = Color(palette.glowWarm).copy(alpha = glowAlpha * 0.5f).toArgb()
            setShadowLayer(
                GLOW_RADIUS_DP * density,
                0f,
                0f,
                Color(palette.gold1).toArgb(),
            )
        }
        drawContext.canvas.nativeCanvas.drawCircle(edgeX, edgeY, HALO_CORE_RADIUS_DP * density, haloPaint)

        val linePaint = inkPaint.apply {
            clearShadowLayer()
            color = Color(palette.gold1).copy(alpha = 0.9f * glowAlpha).toArgb()
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 1.05f * density
            strokeCap = android.graphics.Paint.Cap.ROUND
        }
        drawContext.canvas.nativeCanvas.drawLine(
            edgeX, panelTop,
            edgeX, panelTop + panelHeight,
            linePaint,
        )
    }
}

/** 复用画笔：每帧 new 一颗 Paint 是启动期 GC 抖动；绘制在 UI 线程串行，复用实例安全。 */
private val inkPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
private val glowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

private const val SILK_MIN_HALF: Float = 0.09f
private const val SILK_TOP_FRACTION: Float = 0.10f
private const val SILK_HEIGHT_FRACTION: Float = 0.80f
private const val SILK_EDGE_STRIP_FRACTION: Float = 0.03f

/** 粒子基准半径 dp：活力 [0.5,1.0] 在基准上分化粒幅。 */
private const val PARTICLE_BASE_RADIUS_DP: Float = 3.2f

/** 辉光光晕半径 dp（对齐启动动画拍板 40dp 口径）。 */
private const val GLOW_RADIUS_DP: Int = 40

/** 光晕核心圆半径 dp：shadowLayer 之外的实心暖金核。 */
private const val HALO_CORE_RADIUS_DP: Float = 6.0f
