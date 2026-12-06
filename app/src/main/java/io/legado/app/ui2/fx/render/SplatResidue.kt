package io.legado.app.ui2.fx.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import io.legado.app.ui2.fx.particle.Particle
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 静态墨点残留：降级阶梯落到第四级时，用静止墨渍替代运动粒子，保证画面不空。
 *
 * 颜色取 `spec.palette.particleInk`；残留点无速度、无寿命衰减，仅作纸面落点。
 */
fun drawResidue(drawScope: DrawScope, spots: List<Particle>, spec: SkinSpec) {
    val ink = Color(spec.palette.particleInk)
    spots.forEach { p ->
        drawScope.drawCircle(
            color = ink.copy(alpha = 0.5f),
            radius = p.size,
            center = Offset(p.x, p.y),
        )
    }
}

/**
 * 由种子生成一份静态残留墨点（供第四级兜底）。
 * 纯整数哈希派生位置与大小，不使用 Random；count ≤ 0 返回空列表，由调用层补保底点数。
 */
fun buildResidueSpots(seed: Int, count: Int, width: Float, height: Float): List<Particle> {
    if (count <= 0 || width <= 0f || height <= 0f) return emptyList()
    val out = ArrayList<Particle>(count)
    repeat(count) { i ->
        val x = hash01(seed, i) * width
        val y = hash01(seed, i + 701) * height
        val size = 1.5f + hash01(seed, i + 907) * 3.5f
        out.add(Particle(x = x, y = y, vx = 0f, vy = 0f, life = 1f, maxLife = 1f, size = size, seed = seed))
    }
    return out
}

/** 整数哈希归一化到 0f..1f；与发射器同思路，独立一份避免跨包暴露内部实现。 */
private fun hash01(seed: Int, salt: Int): Float {
    var h = seed * 31 + salt * 17
    h = h xor (h ushr 16)
    h *= 0x45d9f3b
    h = h xor (h ushr 13)
    h *= 0x27d4eb2d
    h = h xor (h ushr 16)
    return (h and 0x7FFFFFFF).toFloat() / 2147483647f
}
