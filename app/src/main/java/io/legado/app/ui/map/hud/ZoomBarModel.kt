package io.legado.app.ui.map.hud

/**
 * 缩放条纯 JVM 模型（MAP-HUD-01 / MAP-LOD-01）：档位夹取、步进、LOD 标签显隐、滑杆比例。
 *
 * 〔为什么独立成核〕缩放档位与 LOD 标签规则必须在单测里逐档断言；Compose 层只把夹取后的档位
 * 交给回调，不在手势处理器里现算边界，避免各壳层各写一套夹取口径。
 *
 * 〔适用条件〕默认档位域 [0, 20]；边界非法（min > max）时回落默认全域，不抛异常。
 */
object ZoomBarModel {

    const val MIN_ZOOM = 0
    const val MAX_ZOOM = 20

    /** 档位夹取：越界回落到最近边界；边界非法时先修正为默认全域再夹取，不抛异常。 */
    fun clampZoom(zoom: Int, minZoom: Int = MIN_ZOOM, maxZoom: Int = MAX_ZOOM): Int {
        val lo = if (minZoom <= maxZoom) minZoom else MIN_ZOOM
        val hi = if (minZoom <= maxZoom) maxZoom else MAX_ZOOM
        return zoom.coerceIn(lo, hi)
    }

    /**
     * 步进一档：[direction] 正为放大、负为缩小；边界处停住不越界。
     * 方向值只取 -1 / 0 / 1，其余按 0 处理（不允许一次跳多档）。
     */
    fun step(zoom: Int, direction: Int, minZoom: Int = MIN_ZOOM, maxZoom: Int = MAX_ZOOM): Int {
        val delta = direction.coerceIn(-1, 1)
        val next = clampZoom(zoom, minZoom, maxZoom) + delta
        return clampZoom(next, minZoom, maxZoom)
    }

    /**
     * 滑杆比例 0..1；边界非法回落 0，不抛除零。返回值供轨道 / 拇指位置渲染，不反写档位。
     */
    fun fraction(zoom: Int, minZoom: Int = MIN_ZOOM, maxZoom: Int = MAX_ZOOM): Float {
        if (minZoom >= maxZoom) return 0f
        val z = clampZoom(zoom, minZoom, maxZoom)
        return (z - minZoom).toFloat() / (maxZoom - minZoom).toFloat()
    }

    /**
     * LOD 标签：按缩放档显隐（MAP-LOD-01 四档层级：星空 / 地球 / 中国 / 长安）。
     * 档位越界返回 null，壳层隐藏标签节点；档带边界与四视图层级一一对应。
     */
    fun lodLabel(zoom: Int): String? = when {
        zoom in 0..3 -> LOD_STARFIELD
        zoom in 4..9 -> LOD_GLOBE
        zoom in 10..14 -> LOD_COUNTRY
        zoom in 15..20 -> LOD_CITY
        else -> null
    }

    /** 星野档：最远缩放层，对应星空天球视图。 */
    const val LOD_STARFIELD = "星空"

    /** 寰宇档：地球视图。 */
    const val LOD_GLOBE = "地球"

    /** 山河档：中国 / 地域视图。 */
    const val LOD_COUNTRY = "中国"

    /** 城邑档：最近缩放层，对应长安 / 城池视图。 */
    const val LOD_CITY = "长安"
}
