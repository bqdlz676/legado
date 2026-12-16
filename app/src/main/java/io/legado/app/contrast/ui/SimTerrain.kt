package io.legado.app.contrast.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import io.legado.app.contrast.design.Tokens
import io.legado.app.contrast.sim.TerrainGrid
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * 绢帛军图 3D 隆起 —— 纯绘制辅助（不碰 Composable 状态、不碰引擎）。
 *
 * 投影口径：等距斜视（X-Y 横展、X+Y 纵深、高程 Z 向屏幕上方隆起）；
 * 画家算法由远（x+y 小）到近（x+y 大）逐格铺四边面片；
 * 颜色只从 Tokens 派生（lerp / copy(alpha)），不在本文件写裸 hex。
 */

/** 入场时间线总长（ms）：0–400 经纬网浮出 → 400–800 地形隆起 → 800–1000 雾气沉谷 → 1000–1200 棋子落定涟漪。 */
internal const val SIM_INTRO_MS = 1200f

/** 回放每回合间隔（ms）。 */
internal const val SIM_TURN_MS = 140L

/** 绢帛织物细线：固定种子预生成，单帧只做乘法，不 new 随机对象。 */
private data class FabricThread(val ax: Float, val ay: Float, val bx: Float, val by: Float, val alpha: Float)

private val FABRIC_THREADS: List<FabricThread> = Random(20261217).let { r ->
    List(90) {
        val x = r.nextFloat()
        val y = r.nextFloat()
        val len = 0.02f + r.nextFloat() * 0.05f
        val ang = 0.55f + r.nextFloat() * 0.25f
        FabricThread(
            ax = x,
            ay = y,
            bx = x + cos(ang) * len,
            by = y + sin(ang) * len,
            alpha = 0.02f + r.nextFloat() * 0.03f,
        )
    }
}

/**
 * 地形投影器：按画布尺寸与网格边长算单位格距，把格坐标 + 高程投到屏幕。
 * [raise] 是隆起系数（0 = 平铺纸面，1 = 完整海拔），入场动画驱动。
 */
internal class TerrainProjection(
    private val w: Float,
    private val h: Float,
    private val n: Int,
    private val raise: Float,
) {
    private val unit = min(w / (n * 2.15f), h / (n * 1.55f))
    private val originX = w / 2f
    private val originY = h * 0.60f

    /** 格点 (x, y)（可为浮点）+ 高程 elev(0..9) → 屏幕坐标。 */
    fun project(x: Float, y: Float, elev: Float): Offset {
        val isoX = (x - y) * unit
        val isoY = (x + y) * unit * 0.5f - elev * unit * 0.38f * raise
        return Offset(originX + isoX, originY + isoY)
    }
}

/** 回合进度截到 0..1。 */
internal fun phase(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

/** ease-in-out（隆起段用：先缓后稳再缓）。 */
internal fun easeInOut(p: Float): Float {
    val x = p.coerceIn(0f, 1f)
    return if (x < 0.5f) 2f * x * x else 1f - (-2f * x + 2f) * (-2f * x + 2f) / 2f
}

/**
 * 画整幅地形：暗底绢帛 → 面片（河/陆分色 + 左上暖光明暗）→ 金色经纬网 → 织物纹理 → 山腰雾气。
 * 复用单条 Path，避免每帧按格 new 对象。
 */
internal fun DrawScope.drawSimTerrain(
    proj: TerrainProjection,
    grid: TerrainGrid,
    gridAlpha: Float,
    mist: Float,
) {
    val n = grid.size
    drawRect(Tokens.TerrainDark.copy(alpha = 0.92f))

    val quad = Path()
    for (y in 0 until n) {
        for (x in 0 until n) {
            val h = grid.h(x, y)
            if (h < 0) continue
            val p0 = proj.project(x.toFloat(), y.toFloat(), h.toFloat())
            val p1 = proj.project((x + 1).toFloat(), y.toFloat(), h.toFloat())
            val p2 = proj.project((x + 1).toFloat(), (y + 1).toFloat(), h.toFloat())
            val p3 = proj.project(x.toFloat(), (y + 1).toFloat(), h.toFloat())
            quad.reset()
            quad.moveTo(p0.x, p0.y)
            quad.lineTo(p1.x, p1.y)
            quad.lineTo(p2.x, p2.y)
            quad.lineTo(p3.x, p3.y)
            quad.close()

            if (grid.isRiver(x, y)) {
                // 河道：液态金线半透底 + 格心亮金点串成水脉。
                drawPath(quad, Tokens.BrandGold.copy(alpha = 0.20f))
                val mid = Offset((p0.x + p2.x) / 2f, (p0.y + p2.y) / 2f)
                drawCircle(Tokens.BrandGold.copy(alpha = 0.34f), 1.6f, mid)
            } else {
                drawPath(quad, cellShade(grid, x, y, h))
            }
        }
    }

    if (gridAlpha > 0f) drawLattice(proj, n, gridAlpha)

    // 绢帛织物斜线纹理（极淡，2px 量级）。
    for (t in FABRIC_THREADS) {
        drawLine(
            Tokens.SplashInk.copy(alpha = t.alpha * 0.5f),
            Offset(t.ax * size.width, t.ay * size.height),
            Offset(t.bx * size.width, t.by * size.height),
            strokeWidth = 0.8f,
        )
    }

    if (mist > 0f) {
        // 山腰雾气沉谷：白带 + 暖金带，两端透。
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, Tokens.MistWhite.copy(alpha = 0.30f * mist), Color.Transparent),
            ),
            topLeft = Offset(0f, size.height * 0.34f),
            size = Size(size.width, size.height * 0.16f),
        )
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, Tokens.BrandGold.copy(alpha = 0.10f * mist), Color.Transparent),
            ),
            topLeft = Offset(0f, size.height * 0.58f),
            size = Size(size.width, size.height * 0.11f),
        )
    }
}

/** 单格明暗：谷底青灰 → 暗底 → 山顶受光；朝左上抬升受光，下坡背光。 */
private fun cellShade(grid: TerrainGrid, x: Int, y: Int, h: Int): Color {
    val t = h / 9f
    val base = if (t < 0.5f) {
        lerp(Tokens.TerrainValley, Tokens.TerrainDark, t * 2f)
    } else {
        lerp(Tokens.TerrainDark, Tokens.TerrainPeak, (t - 0.5f) * 2f)
    }
    val rise = (h - grid.h(x - 1, y).coerceAtLeast(0)) + (h - grid.h(x, y - 1).coerceAtLeast(0))
    return when {
        rise > 1 -> lerp(base, Tokens.TerrainPeak, 0.16f)
        rise < -1 -> lerp(base, Tokens.TerrainDark, 0.24f)
        else -> base
    }
}

/** 金色经纬网：两套格线叠在地形之上，随入场进度由暗到亮。 */
private fun DrawScope.drawLattice(proj: TerrainProjection, n: Int, alpha: Float) {
    val line = Tokens.BrandGold.copy(alpha = 0.34f * alpha)
    for (k in 0..n) {
        val kf = k.toFloat()
        drawLine(line, proj.project(0f, kf, 0f), proj.project(n.toFloat(), kf, 0f), strokeWidth = 0.7f)
        drawLine(line, proj.project(kf, 0f, 0f), proj.project(kf, n.toFloat(), 0f), strokeWidth = 0.7f)
    }
}

/**
 * 画一枚军队棋子：落地进度 [drop]（0 悬空 → 1 落定），涟漪进度 [ripple]（0 未起 → 1 散尽）。
 * 底部发光环 + 三角箭形主体；elite 加一根向上渐隐的暖金光柱。
 */
internal fun DrawScope.drawArmyToken(
    center: Offset,
    color: Color,
    elite: Boolean,
    drop: Float,
    ripple: Float,
    radius: Float,
) {
    val landY = center.y
    val pos = Offset(center.x, landY - (1f - drop) * radius * 6f)

    if (ripple > 0f) {
        val rr = radius * (1f + ripple * 2.4f)
        drawCircle(
            Tokens.BrandGold.copy(alpha = 0.40f * (1f - ripple)),
            rr,
            pos,
            style = Stroke(width = 1.2f),
        )
    }

    // 底部发光环。
    drawCircle(
        Brush.radialGradient(listOf(color.copy(alpha = 0.30f), Color.Transparent)),
        radius * 1.5f,
        pos,
    )

    if (elite) {
        // 名将/主力：向上渐隐的暖金光柱。
        drawRect(
            brush = Brush.verticalGradient(listOf(Tokens.BrandGold.copy(alpha = 0.34f), Color.Transparent)),
            topLeft = Offset(pos.x - radius * 0.22f, pos.y - radius * 4.5f),
            size = Size(radius * 0.44f, radius * 4.5f),
        )
    }

    // 三角箭形主体。
    val body = Path().apply {
        moveTo(pos.x, pos.y - radius)
        lineTo(pos.x + radius * 0.85f, pos.y + radius * 0.7f)
        lineTo(pos.x, pos.y + radius * 0.25f)
        lineTo(pos.x - radius * 0.85f, pos.y + radius * 0.7f)
        close()
    }
    drawPath(body, color)
    drawCircle(color.copy(alpha = 0.9f), radius * 0.22f, Offset(pos.x, pos.y - radius * 0.1f))
}

/**
 * 棋子分色：楚/赵 → 朱砂 Accent，其余 → 铜色；spec 里的 color 串兜底解析，解析失败回退分色，不崩。
 */
internal fun armyColor(side: String, specColor: String?): Color {
    val base = when (side) {
        "chu", "zhao" -> Tokens.TextAccent
        else -> Tokens.BrandCopper
    }
    val parsed = runCatching {
        if (specColor != null && specColor.startsWith("#") && specColor.length == 7) {
            Color(android.graphics.Color.parseColor(specColor))
        } else {
            null
        }
    }.getOrNull()
    return parsed ?: base
}
