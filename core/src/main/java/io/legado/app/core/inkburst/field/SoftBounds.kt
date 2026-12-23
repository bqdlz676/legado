package io.legado.app.core.inkburst.field

import io.legado.app.core.inkburst.step.BurstParticle

/**
 * 矩形边界（px）：左 / 上 / 右 / 下。
 */
data class RectBounds(
    val minX: Double,
    val minY: Double,
    val maxX: Double,
    val maxY: Double,
) {
    init {
        // 边界必须正向：左 < 右、上 < 下；非有限值不构成可回弹区域。
        require(minX.isFinite() && maxX.isFinite() && minY.isFinite() && maxY.isFinite())
        require(minX < maxX && minY < maxY) { "边界矩形须正向" }
    }
}

/**
 * 边界软回弹：越界先夹回边界，速度按恢复系数反向，不销毁粒子。
 *
 * 〔为什么是软回弹〕墨粒飘出可视区应被挡回而不是删除；恢复系数 <1 在每次反弹消耗能量，
 * 避免粒子贴墙永久振荡；位置夹回边界防止下一帧穿透过深。
 *
 * 〔确定性〕回弹只由位置 / 速度 / 边界决定，无随机；同输入两次结果一致。
 */
object SoftBounds {

    /**
     * 回弹结果。
     *
     * @property particle 回弹后的粒子快照
     * @property bounced 是否触碰过任一壁
     * @property hitAxis 触碰轴："x" / "y" / "xy" / ""（未触碰）
     */
    data class BoundResult(
        val particle: BurstParticle,
        val bounced: Boolean,
        val hitAxis: String,
    )

    /**
     * 对单粒做边界回弹。
     *
     * @param p 粒子快照
     * @param bounds 可视矩形
     * @param restitution 恢复系数 [0,1]：1 全弹，0 贴墙失速
     */
    fun bounce(p: BurstParticle, bounds: RectBounds, restitution: Double): BoundResult {
        val e = restitution.coerceIn(0.0, 1.0)
        var x = p.x
        var y = p.y
        var vx = p.vx
        var vy = p.vy
        var hitX = false
        var hitY = false

        // 左右壁：越界即夹回，水平速度反向乘恢复系数。
        if (x < bounds.minX) {
            x = bounds.minX
            vx = -vx * e
            hitX = true
        } else if (x > bounds.maxX) {
            x = bounds.maxX
            vx = -vx * e
            hitX = true
        }
        // 上下壁：垂直方向同理。
        if (y < bounds.minY) {
            y = bounds.minY
            vy = -vy * e
            hitY = true
        } else if (y > bounds.maxY) {
            y = bounds.maxY
            vy = -vy * e
            hitY = true
        }

        val axis = when {
            hitX && hitY -> "xy"
            hitX -> "x"
            hitY -> "y"
            else -> ""
        }
        val bounced = hitX || hitY
        return BoundResult(p.copy(x = x, y = y, vx = vx, vy = vy), bounced, axis)
    }
}
