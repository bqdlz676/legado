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
import io.legado.app.ui.perf.AppStartupTrace
import io.legado.app.ui.splash.contract.SplashParams
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.model.SkinPalette
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.sin

/**
 * X40 开场动画场景（ui/main/splash 独占）：按切片-01 固定 2.8s 时间线自绘。
 *
 * 〔时间线〕墨滴坠落 → 炸裂墨屑 → 悬停回聚成竖排「落 / 文」→ 金粉爆 → 远山雾气 →
 *  暖金线扫过收束金点 → 落款小字 → 整体淡出收口。阶段数值全部来自 [X40SplashController]
 *  快照，本层只取状态绘制，不写第二套时钟 / 补间。
 *
 * 〔首帧口径〕首帧组合即画纯黑底（#0A0C14，规格写死例外色），不出白屏；粒子待视口尺寸
 *  上报后再出生，避免 0 尺寸除零错位。
 *
 * 〔打断口径〕整幅画面响应任意按下 / 拖动：[X40SplashController.requestFinish] 立即收口
 *  直进主界面，不等时间线走完、不等粒子排空。
 *
 * 〔清理口径〕帧循环随组合离开自动取消；[DisposableEffect] 退出时 [X40SplashController.dispose]
 *  清空在场表；控制器不持协程作用域、不注册监听 / 生命周期回调，退出后无常驻开销。
 *
 * @param onFinish 收口回调（进主界面的导航接线由宿主 Activity 完成）
 * @param controller 时间线桥接控制器；默认 remember 持一份，随组合生命周期销毁
 */
@Composable
fun X40SplashScene(
    onFinish: () -> Unit,
    controller: X40SplashController = remember { X40SplashController() },
) {
    val density = LocalDensity.current.density
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    // 帧节拍：帧回调推进控制器后自增，组合读它才按帧重绘（对齐欢迎场景长整型状态口径）。
    var frameTick by remember { mutableIntStateOf(0) }
    // 一次性收口闸门：只放行一次，避免组合重建导致「主界面闪一下又回启动页」。
    val finishGate = remember { X40FinishGate() }

    LaunchedEffect(Unit) {
        // 启动首帧打点：与书架首帧配对，供「首帧 → 书架可见」分段耗时对账（切片-08 红线口径）。
        AppStartupTrace.mark(AppStartupTrace.Mark.SPLASH_FIRST_FRAME)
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

    // 视口上报后回写控制器边界；尺寸非法时控制器沿用旧边界，不抛穿透。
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
                        // 点击 / 滑动任意按下即打断：Press 覆盖点按，Drag 覆盖滑动起手。
                        if (event.type == PointerEventType.Press || event.type == PointerEventType.Drag) {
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

// —— 绘制层私有扩展（不进控制器，避免引入 Android 图形依赖到时间线层）——

/**
 * 整帧绘制：纯黑底 → 远山雾气（底）→ 墨屑 / 墨滴 → 竖排双字 → 金粉 → 暖金线 / 金点 → 落款。
 * 颜色只取组合期透传的 [SkinPalette] 槽位或契约 token；唯一裸 hex 是规格写死的黑底
 * [SplashParams.SPLASH_BG_HEX]，其余不在画面里另写色值 / 尺寸副本。
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSplash(
    snap: X40SplashController.Snapshot,
    density: Float,
    palette: SkinPalette,
) {
    // 规格写死的纯黑底（切片-01:16）：例外色，不经 12 色 token。
    drawRect(Color(SplashParams.SPLASH_BG_HEX))
    if (size.width <= 0f || size.height <= 0f) return

    val w = size.width
    val h = size.height
    val cx = w / 2f
    val ink = Color(palette.textPrimary)
    val gold = Color(palette.gold1)
    val hillInk = Color(palette.textSecondary)

    // —— 远山 + 山腰雾气（最底层，浓度 ≤0.25，不抢字面）——
    if (snap.hillAlpha > 0.01f) {
        drawHill(w, h, snap.hillAlpha, snap.mistShift, hillInk)
    }

    // —— 墨滴坠落：边缘带撕裂感的浓墨滴，先慢后快落到视口中心 ——
    if (snap.dropVisible) {
        val dropR = DROP_RADIUS_DP * density
        drawTornDrop(cx, snap.dropY, dropR, ink)
    }

    // —— 墨屑：圆粒 / 飞白细丝 / 大块溅墨，半径上限 60dp ——
    for (p in snap.ink) {
        if (p.alpha <= 0.01f) continue
        drawInkParticle(p, density, ink)
    }

    // —— 竖排双字「落 / 文」：从墨迹渗出，先淡如水渍再凝成浓墨 ——
    if (snap.glyphInk > 0.01f) {
        drawGlyphs(cx, h, snap, density, palette, gold)
    }

    // —— 金粉：字面飞出的暖金微粒，飘 0.5s 亮度衰减到 0 ——
    for (p in snap.gold) {
        if (p.alpha <= 0.01f) continue
        drawGoldParticle(p, density, gold)
    }

    // —— 暖金线扫过：山与文字之间，带顿挫；到位收成一粒金点 ——
    if (snap.sweep > 0.01f) {
        drawSweep(w, h, snap.sweep, snap.goldDot, density, gold)
    }

    // —— 落款小字：12sp 云灰，不加粗不加斜 ——
    if (snap.sloganAlpha > 0.01f) {
        drawSlogan(cx, h, snap.sloganAlpha, density, Color(SplashParams.textTertiary))
    }
}

/** 远山轮廓：只勾线不填色；两道山脊折线 + 一条半透明白雾腰带左右飘动。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHill(
    w: Float,
    h: Float,
    alpha: Float,
    mistShift: Float,
    hillInk: Color,
) {
    val ridgePaint = hillPaint.apply {
        clearShadowLayer()
        color = hillInk.toArgb()
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 1.1f * density
        strokeCap = android.graphics.Paint.Cap.ROUND
    }
    val baseY = h * HILL_BASE_FRACTION
    // 两道起伏山脊：峰位按屏宽比例落档，只描轮廓线。
    val path = android.graphics.Path().apply {
        moveTo(0f, baseY)
        lineTo(w * 0.18f, baseY - h * 0.05f)
        lineTo(w * 0.36f, baseY - h * 0.02f)
        lineTo(w * 0.55f, baseY - h * 0.075f)
        lineTo(w * 0.74f, baseY - h * 0.03f)
        lineTo(w * 0.92f, baseY - h * 0.055f)
        lineTo(w, baseY)
    }
    ridgePaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
    drawContext.canvas.nativeCanvas.drawPath(path, ridgePaint)

    // 雾带：半透明白，沿山腰左右缓慢飘动，透明度随山浓度走。
    val mistPaint = mistPaint.apply {
        clearShadowLayer()
        color = Color.White.copy(alpha = alpha * MIST_ALPHA).toArgb()
    }
    val mistY = baseY - h * 0.02f
    drawContext.canvas.nativeCanvas.drawRect(
        mistShift, mistY,
        w + mistShift, mistY + h * 0.028f,
        mistPaint,
    )
}

/** 撕裂墨滴：主圆 + 三枚周边撕瓣，边缘不规整，像饱蘸毛笔垂落的一滴。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTornDrop(
    cx: Float,
    cy: Float,
    radius: Float,
    ink: Color,
) {
    drawCircle(ink, radius, Offset(cx, cy))
    val lobes = floatArrayOf(0.3f, 2.1f, 4.0f)
    lobes.forEachIndexed { i, angle ->
        val lx = cx + cos(angle) * radius * 0.85f
        val ly = cy + sin(angle) * radius * 0.85f
        drawCircle(ink, radius * (0.32f + i * 0.08f), Offset(lx, ly))
    }
}

/** 墨屑按形态分画：圆粒 / 飞白细丝（旋转细线）/ 大块溅墨（主粒 + 卫星小点）。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawInkParticle(
    p: X40SplashController.Particle,
    density: Float,
    ink: Color,
) {
    val base = INK_BASE_RADIUS_DP * density * p.size
    when (p.kind) {
        KIND_THREAD -> {
            val len = base * 2.6f
            val dx = cos(p.rotation) * len * 0.5f
            val dy = sin(p.rotation) * len * 0.5f
            threadPaint.apply {
                color = ink.copy(alpha = p.alpha * 0.85f).toArgb()
                strokeWidth = 0.9f * density
            }
            drawContext.canvas.nativeCanvas.drawLine(
                p.x - dx, p.y - dy, p.x + dx, p.y + dy, threadPaint,
            )
        }
        KIND_SPLAT -> {
            drawCircle(ink.copy(alpha = p.alpha * 0.95f), base * 1.7f, Offset(p.x, p.y))
            drawCircle(ink.copy(alpha = p.alpha * 0.7f), base * 0.5f, Offset(p.x + base, p.y - base * 0.6f))
        }
        else -> drawCircle(ink.copy(alpha = p.alpha * 0.92f), base, Offset(p.x, p.y))
    }
}

/** 竖排双字：落上、文下；各自透明度独立（文捺最后消失），扫光期间背后投 40dp 金辉。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlyphs(
    cx: Float,
    h: Float,
    snap: X40SplashController.Snapshot,
    density: Float,
    palette: SkinPalette,
    gold: Color,
) {
    val titleSize = SplashParams.TITLE_FONT_SIZE_SP * density
    glyphPaint.apply {
        clearShadowLayer()
        textSize = titleSize
        isFakeBoldText = false
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.SERIF
    }
    val luoY = h * LUO_Y_FRACTION
    val wenY = h * WEN_Y_FRACTION

    // 扫光期间字面轮廓背后投 40dp 金色辉光（对齐拍板 GLOW_RADIUS_DP=40）。
    if (snap.sweep > 0.01f) {
        val halo = haloPaint.apply {
            clearShadowLayer()
            color = Color(palette.glowWarm).copy(alpha = snap.sweep * 0.5f).toArgb()
            setShadowLayer(
                SplashParams.GLOW_RADIUS_DP * density,
                0f, 0f,
                gold.toArgb(),
            )
        }
        drawContext.canvas.nativeCanvas.drawCircle(cx, h * 0.5f, titleSize * 0.9f, halo)
    }

    if (snap.luoAlpha > 0.01f) {
        glyphPaint.color = Color(palette.textPrimary).copy(alpha = snap.luoAlpha).toArgb()
        drawContext.canvas.nativeCanvas.drawText(
            GLYPH_LUO, cx, luoY + titleSize * 0.36f, glyphPaint,
        )
    }
    if (snap.wenAlpha > 0.01f) {
        glyphPaint.color = Color(palette.textPrimary).copy(alpha = snap.wenAlpha).toArgb()
        drawContext.canvas.nativeCanvas.drawText(
            GLYPH_WEN, cx, wenY + titleSize * 0.36f, glyphPaint,
        )
    }
}

/** 金粉微粒：暖金圆点带金辉，随 alpha 衰减。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGoldParticle(
    p: X40SplashController.Particle,
    density: Float,
    gold: Color,
) {
    val radius = GOLD_BASE_RADIUS_DP * density * p.size
    val paint = goldPaint.apply {
        clearShadowLayer()
        color = gold.copy(alpha = p.alpha).toArgb()
        setShadowLayer(GOLD_HALO_DP * density, 0f, 0f, gold.toArgb())
    }
    drawContext.canvas.nativeCanvas.drawCircle(p.x, p.y, radius, paint)
}

/** 暖金线：左→右带轻微顿挫；到位后在末捺末端收成一粒金点。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSweep(
    w: Float,
    h: Float,
    sweep: Float,
    goldDot: Boolean,
    density: Float,
    gold: Color,
) {
    val lineY = h * SWEEP_Y_FRACTION
    val margin = w * 0.12f
    // 顿挫：对进度做轻微量化起伏，像毛笔在纸上走，不做匀速滑线。
    val stuttered = sweep - 0.025f * sin(sweep * 8.0 * Math.PI).toFloat()
    val endX = margin + (w - margin * 2f) * stuttered.coerceIn(0f, 1f)

    val linePaint = sweepPaint.apply {
        clearShadowLayer()
        color = gold.copy(alpha = 0.9f).toArgb()
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 1.2f * density
        strokeCap = android.graphics.Paint.Cap.ROUND
        setShadowLayer(SplashParams.GLOW_RADIUS_DP * density, 0f, 0f, gold.toArgb())
    }
    drawContext.canvas.nativeCanvas.drawLine(margin, lineY, endX, lineY, linePaint)

    if (goldDot) {
        val dotPaint = goldPaint.apply {
            clearShadowLayer()
            color = gold.toArgb()
            setShadowLayer(GOLD_HALO_DP * density, 0f, 0f, gold.toArgb())
        }
        // 金点收束在「文」字末捺末端（右下），像句号收束。
        drawContext.canvas.nativeCanvas.drawCircle(
            w * WEN_Y_DOT_X_FRACTION, h * WEN_Y_DOT_Y_FRACTION,
            GOLD_DOT_RADIUS_DP * density, dotPaint,
        )
    }
}

/** 落款：12sp 云灰，不加粗不加斜，居中压在画面底部。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSlogan(
    cx: Float,
    h: Float,
    alpha: Float,
    density: Float,
    sloganColor: Color,
) {
    sloganPaint.apply {
        clearShadowLayer()
        textSize = SplashParams.SLOGAN_FONT_SIZE_SP * density
        textAlign = android.graphics.Paint.Align.CENTER
        isFakeBoldText = false
        color = sloganColor.copy(alpha = alpha).toArgb()
        typeface = android.graphics.Typeface.SERIF
    }
    drawContext.canvas.nativeCanvas.drawText(
        SLOGAN_TEXT, cx, h * SLOGAN_Y_FRACTION, sloganPaint,
    )
}

// —— 复用画笔：每帧 new 一颗 Paint 是启动期 GC 抖动；绘制在 UI 线程串行，复用实例安全 ——

private val hillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
private val mistPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
private val threadPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
private val glyphPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
private val haloPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
private val goldPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
private val sweepPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
private val sloganPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

private const val DROP_RADIUS_DP: Float = 10f
private const val INK_BASE_RADIUS_DP: Float = 3.0f
private const val GOLD_BASE_RADIUS_DP: Float = 1.8f
private const val GOLD_HALO_DP: Float = 8f
private const val GOLD_DOT_RADIUS_DP: Float = 3.5f

/** 墨屑形态常量（与控制器 KIND_* 同口径，绘制层本地副本）。 */
private const val KIND_THREAD: Int = 1
private const val KIND_SPLAT: Int = 2

private const val HILL_BASE_FRACTION: Float = 0.78f
private const val MIST_ALPHA: Float = 0.16f
private const val SWEEP_Y_FRACTION: Float = 0.66f
private const val SLOGAN_Y_FRACTION: Float = 0.86f
private const val LUO_Y_FRACTION: Float = 0.42f
private const val WEN_Y_FRACTION: Float = 0.58f

/** 金点收束位置（「文」末捺末端，右下）。 */
private const val WEN_Y_DOT_X_FRACTION: Float = 0.60f
private const val WEN_Y_DOT_Y_FRACTION: Float = 0.62f

private const val GLYPH_LUO: String = "落"
private const val GLYPH_WEN: String = "文"
private const val SLOGAN_TEXT: String = "读其文，知其人，通其时。"
