package io.legado.app.core.text.layout.hitarea

import kotlin.math.sqrt

/**
 * 可点目标种类：重叠仲裁同分兜底的固定优先级序。
 *
 * 〔为什么写死顺序〕链接最常被主动点按，排在最前；注音 / 批注上标次之；
 * 页码与图标最弱。同距同面积时按本序决胜，保证仲裁是全序、可复现。
 */
enum class HitKind {
    /** 行内链接。 */
    LINK,

    /** 脚注 / 引文上标。 */
    NOTEREF,

    /** 注音小字。 */
    RUBY,

    /** 页码 / 目录点。 */
    PAGE,

    /** 行内批注图标。 */
    ICON,
}

/**
 * 热区矩形：左上原点 + 宽高，单位像素。
 *
 * 〔为什么本包自带一份〕core 纯净口径不引用兄弟包几何类型；本矩形只服务热区扩张、
 * 收束与仲裁，不承担版面排版职责。
 */
data class HitRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {

    /** 水平中心；扩张以此为锚，保证扩张前后中心点不变。 */
    val centerX: Float get() = x + width / 2f

    /** 垂直中心；扩张以此为锚。 */
    val centerY: Float get() = y + height / 2f

    /** 矩形面积；宽高非正时面积记 0，不拿负值参与平均。 */
    val area: Float get() = if (width <= 0f || height <= 0f) 0f else width * height

    /** 点是否落在闭区间内；非有限坐标返回 false，由上层坐标闸另行拒绝。 */
    fun contains(px: Float, py: Float): Boolean =
        px.isFinite() && py.isFinite() &&
            px >= x && px <= x + width && py >= y && py <= y + height

    /**
     * 落点到矩形的距离：在矩形内取到最近一条边的内边距；在外部取到最近边 / 角的
     * 欧氏距离。仲裁先按此距离升序：点离谁的边更近，谁更可能是被想点中的目标。
     */
    fun edgeDistance(px: Float, py: Float): Float {
        val dx = when {
            px < x -> x - px
            px > x + width -> px - (x + width)
            else -> 0f
        }
        val dy = when {
            py < y -> y - py
            py > y + height -> py - (y + height)
            else -> 0f
        }
        if (dx == 0f && dy == 0f) {
            return minOf(px - x, x + width - px, py - y, y + height - py)
        }
        return sqrt(dx * dx + dy * dy)
    }

    /** 是否与另一矩形有正面积重叠；边界相切不算重叠。 */
    fun intersects(other: HitRect): Boolean {
        val overlapX = minOf(x + width, other.x + other.width) - maxOf(x, other.x)
        val overlapY = minOf(y + height, other.y + other.height) - maxOf(y, other.y)
        return overlapX > 0f && overlapY > 0f
    }
}

/**
 * 热区全流程状态：覆盖目标初判、扩张、收束、仲裁四段。
 *
 * 〔为什么单枚举收全段〕统计件按状态名计数，分散枚举会让回放对账时漏口径。
 */
enum class HitStatus {

    /** 扩张 / 收束后原样保留，未触发任何特殊分支。 */
    VALID,

    /** 宽或高 ≤0：几何上不可点，跳过，不进扩张与仲裁。 */
    INVALID,

    /** enabled=false：业务上不可点，不参与仲裁。 */
    DISABLED,

    /** 扩张触及最大扩张比上限，被钳回，不再继续外扩。 */
    CAPPED,

    /** 原本边长已达最小可点尺寸，无需扩张。 */
    ALREADY,

    /** 扩张后越过可注入边界，被收束回边界内。 */
    CLIPPED,

    /** 收束后宽或高 ≤0：宁可不点也不给 0 面积热区，丢弃并记录原 id。 */
    VANISHED,

    /** 落点只命中一个热区，直接胜出。 */
    SINGLE,

    /** 落点命中多个热区，经距离 / 面积 / kind / id 全序仲裁胜出。 */
    SMALLER,

    /** 落点未命中任何热区。 */
    MISS,
}

/**
 * 可点目标：id、视觉矩形、种类、是否启用。
 *
 * @param id 稳定标识；全序兜底的最后一级按字典序决胜，仲裁回放可回源。
 * @param rect 字形边界矩形；扩张在其上进行，不改写本件原始几何。
 * @param kind 种类，用于同分兜底排序。
 * @param enabled false 时标 [HitStatus.DISABLED]，不参与仲裁。
 */
data class Target(
    val id: String,
    val rect: HitRect,
    val kind: HitKind,
    val enabled: Boolean = true,
) {

    /** 宽或高 ≤0 判无效：0 面积矩形点不中，扩张也救不回来，直接跳过。 */
    val isInvalid: Boolean get() = rect.width <= 0f || rect.height <= 0f
}
