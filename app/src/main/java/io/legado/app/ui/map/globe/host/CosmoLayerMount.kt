package io.legado.app.ui.map.globe.host

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.geo.Geo
import io.legado.app.ui.map.globe.astro.layer.CosmoLayer
import io.legado.app.ui.map.globe.astro.layer.GeoLine
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
import io.legado.app.ui.map.globe.render.FrameSnapshot

/**
 * 道相图元挂载点：把 [CosmoLayer] 的回归线 / 直射点 / 五方锚点 / 物候线并进既有地球 pass
 * 的画线通道（同一 Canvas、同一 DrawScope），不新增 draw pass。
 * 为什么单列一个对象：绘制层持有几何缓存，需要跨帧复用；放在 pass 外可避免每帧重建。
 * 适用条件：仅 snapshot.cosmo 非 null 时出图元；null 时一行不画（切回地相零残留）。
 */
internal object CosmoLayerMount {

    /** 回归线采样步数：33 点足够贴合纬度圆，又不至于每帧多算。 */
    private const val LINE_STEPS = 33

    /** 锚点直径 8dp 的一半折算：半透明底点 + 当令实心点两层。 */
    private const val ANCHOR_DOT_PX = 4f

    /** 直射点比锚点略大，暖金光点要能被一眼看到。 */
    private const val SUBSOLAR_DOT_PX = 5f

    private val layer = CosmoLayer()

    /**
     * 直射点光晕层数：L0–L3 为点 + 外圈光晕两层，L4 降为单层（只留本体亮点）。
     * 为什么单列函数：光晕层数只在 DrawScope 内可数，抽成纯函数才能单测断言 L4 真被消费。
     */
    fun glowLayers(level: CosmoDegrade.Level): Int = if (level.singleGlow) 1 else 2

    /**
     * 当前应画图元数：null→0，非 null→2 回归线 + 1 物候线 + 1 直射点 + 5 锚点 = 9。
     * L1 起锚点归零、L2 起物候线归零——降级档位必须真的减图元，否则阶梯只是空转。
     * 单独暴露给单测，避免为了断言去搭 DrawScope。
     */
    fun primitiveCount(
        state: CosmoState?,
        level: CosmoDegrade.Level = CosmoDegrade.Level.L0,
    ): Int {
        if (state == null) return 0
        layer.bind(state)
        var n = layer.tropicLines().size
        if (!level.anchorsHidden) n += layer.anchorDots().size
        if (!level.houLineHidden && layer.houFrontierLine() != null) n += 1
        if (layer.subsolarDot() != null) n += 1
        return n
    }

    /** 纬度圆 / 短弧采样：按经纬线性插值，回归线与物候线都是低纬度短段，够用。 */
    internal fun sampleLine(line: GeoLine, steps: Int = LINE_STEPS): List<Pair<Double, Double>> {
        if (steps < 2) return emptyList()
        val out = ArrayList<Pair<Double, Double>>(steps)
        for (i in 0 until steps) {
            val t = i.toDouble() / (steps - 1)
            out.add(line.latA + (line.latB - line.latA) * t to line.lngA + (line.lngB - line.lngA) * t)
        }
        return out
    }

    /**
     * 进入 pass 的唯一入口；cosmo 为 null 时立即返回，不产生任何绘制与状态。
     * [level] 由宿主 [CosmoDegrade] 传入：L1 隐五方锚点、L2 隐物候线、L4 光晕单层，
     * 四档都在本函数内真的少画图元（降级要有像素级后果，不能只改档位数字）。
     */
    fun draw(
        scope: DrawScope,
        proj: GlobeProjection,
        snapshot: FrameSnapshot,
        level: CosmoDegrade.Level = CosmoDegrade.Level.L0,
    ) {
        val state = snapshot.cosmo ?: return
        layer.bind(state)
        val gold = Color(GlobeTokens.brandGold)
        val glow = Color(GlobeTokens.colorGlow)

        layer.tropicLines().forEach { line ->
            drawGeoLine(scope, proj, line, gold.copy(alpha = 0.45f))
        }
        if (!level.houLineHidden) {
            layer.houFrontierLine()?.let { line ->
                drawGeoLine(scope, proj, line, glow.copy(alpha = 0.55f))
            }
        }

        layer.subsolarDot()?.let { dot ->
            val p = proj.project(dot.direction)
            if (p.visible) {
                scope.drawCircle(gold, radius = SUBSOLAR_DOT_PX, center = Offset(p.x, p.y))
                // 第二层只在外圈光晕未被降级时画：L4 留单层，直射点本体照旧可见。
                if (glowLayers(level) > 1) {
                    scope.drawCircle(
                        glow,
                        radius = SUBSOLAR_DOT_PX * 2f,
                        center = Offset(p.x, p.y),
                        alpha = 0.25f,
                    )
                }
            }
        }

        if (level.anchorsHidden) return
        layer.anchorDots().forEach { dot ->
            val p = proj.project(dot.direction)
            if (!p.visible) return@forEach
            val center = Offset(p.x, p.y)
            // 底层淡环常驻，当令一方实心加亮：五行方位靠亮度区分，不靠新色号。
            scope.drawCircle(gold, radius = ANCHOR_DOT_PX, center = center, alpha = 0.55f)
            if (dot.active) {
                scope.drawCircle(gold, radius = ANCHOR_DOT_PX, center = center, alpha = 1f)
            }
        }
    }

    private fun drawGeoLine(scope: DrawScope, proj: GlobeProjection, line: GeoLine, color: Color) {
        val pts = sampleLine(line)
        var prev: ProjectedPoint? = null
        for ((lat, lng) in pts) {
            val cur = proj.project(Geo.direction(lat, lng))
            val last = prev
            if (last != null && last.visible && cur.visible) {
                scope.drawLine(color, Offset(last.x, last.y), Offset(cur.x, cur.y), strokeWidth = 1.2f)
            }
            prev = cur
        }
    }
}
