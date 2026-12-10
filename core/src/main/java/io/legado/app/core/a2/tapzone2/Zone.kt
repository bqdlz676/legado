package io.legado.app.core.a2.tapzone2

/** 点击五区：左右侧栏、上下栏、中央。 */
enum class TapZone { LEFT, RIGHT, TOP, BOTTOM, CENTER }

/** 区域划分结果：规格合法带尺寸供落点判定，非法单列。 */
sealed interface ZonePlan {

    /**
     * 合法规格。
     *
     * @param width 画布宽
     * @param height 画布高
     * @param sideWidth 左右侧栏宽度
     * @param topHeight 上栏高度
     * @param bottomHeight 下栏高度
     */
    data class Defined(
        val width: Double,
        val height: Double,
        val sideWidth: Double,
        val topHeight: Double,
        val bottomHeight: Double,
    ) : ZonePlan

    /** 画布或栏位尺寸非法。 */
    object Invalid : ZonePlan
}

/**
 * 区域划分：校验画布与各栏尺寸，合法后由 Hit 做落点判定。
 *
 * 为什么尺寸校验独立成步：落点判定会反复用同一份规格，先一次性判 invalid，
 * 避免每次命中都重复验参；栏宽为负直接判非法，零宽退化为纯中央不算非法。
 */
object Zone {

    /**
     * 组装一份分区规格。
     *
     * @param width 画布宽；<=0 判 invalid
     * @param height 画布高；<=0 判 invalid
     * @param sideWidth 左右侧栏宽；<0 判 invalid
     * @param topHeight 上栏高；<0 判 invalid
     * @param bottomHeight 下栏高；<0 判 invalid
     */
    fun define(
        width: Double,
        height: Double,
        sideWidth: Double,
        topHeight: Double,
        bottomHeight: Double,
    ): ZonePlan {
        if (width <= 0.0 || height <= 0.0) return ZonePlan.Invalid
        if (sideWidth < 0.0 || topHeight < 0.0 || bottomHeight < 0.0) return ZonePlan.Invalid
        // 上下栏高合计超过画布高时两路争抢，归属口径不可定，判非法而不是互相覆盖。
        if (topHeight + bottomHeight > height) return ZonePlan.Invalid
        return ZonePlan.Defined(width, height, sideWidth, topHeight, bottomHeight)
    }
}
