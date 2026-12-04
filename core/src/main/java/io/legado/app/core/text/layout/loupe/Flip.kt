package io.legado.app.core.text.layout.loupe

/**
 * 边缘翻转裁决痕。
 *
 * 〔为什么四值〕镜框在页面内无需动作；触到左 / 右沿要换到对侧，触到上 / 下沿也要换到
 * 对侧；换完仍放不下（镜框比页面大，或角落双向溢出压不回）才贴边钳制。四态互斥留痕，
 * 统计层按主态记账，翻转轴向另出布尔旗。
 */
enum class EdgeStatus {

    /** 镜框四边都在页面内，未翻未钳。 */
    INSIDE,

    /** 横向越界，已换到对侧贴边。 */
    FLIP_X,

    /** 纵向越界，已换到对侧贴边。 */
    FLIP_Y,

    /** 翻转后仍越界，已贴边钳制；镜框尺寸不收窄。 */
    CLAMPED_EDGE,
}

/**
 * 翻转结果：最终矩形 + 主态痕 + 两向翻转旗 + 贴边钳制旗。
 */
data class FlippedLens(
    val rect: LensRect,
    val status: EdgeStatus,
    val flippedX: Boolean,
    val flippedY: Boolean,
    val clampedEdge: Boolean,
)

/**
 * 边缘翻转器：先左右、再上下，纯几何换边，不改镜框宽高。
 *
 * 〔翻转口径〕
 *  - 超右沿 → 左沿贴齐；超左沿 → 右沿贴齐；超下沿 → 上沿贴齐；超上沿 → 下沿贴齐。
 *  - 换边是把镜框挪到手指所在页的另一侧可见区，而不是把镜框镜像拉伸；宽高逐字节保留。
 *  - 换完仍越界（镜框单边尺寸大于页面，或角落双溢出压不回）→ 贴边钳制标 [EdgeStatus.CLAMPED_EDGE]，
 *    此时超出的部分仍留在页外，由上层决定缩倍率，本件不收窄镜框。
 */
object Flip {

    /**
     * 对镜框做边缘翻转与贴边钳制。
     *
     * @param lens 镜片规格（取页面尺寸）。
     * @param rect 定位后的镜框矩形。
     */
    fun flip(lens: Lens, rect: LensRect): FlippedLens {
        val pw = if (lens.pageW.isFinite()) lens.pageW else 0f
        val ph = if (lens.pageH.isFinite()) lens.pageH else 0f

        var x = rect.x
        var y = rect.y
        var flippedX = false
        var flippedY = false

        // 先左右：超右挪左、超左挪右。
        if (rect.right > pw) {
            x = 0f
            flippedX = true
        } else if (rect.x < 0f) {
            x = pw - rect.w
            flippedX = true
        }

        // 再上下：超下挪上、超上挪下。
        if (rect.bottom > ph) {
            y = 0f
            flippedY = true
        } else if (rect.y < 0f) {
            y = ph - rect.h
            flippedY = true
        }

        // 翻后仍超：贴边钳制；max 为负说明镜框比页面大，钳到 0 沿，尺寸不动。
        var clampedEdge = false
        val maxX = (pw - rect.w).coerceAtLeast(0f)
        if (x < 0f || x > maxX) {
            x = x.coerceIn(0f, maxX)
            clampedEdge = true
        }
        val maxY = (ph - rect.h).coerceAtLeast(0f)
        if (y < 0f || y > maxY) {
            y = y.coerceIn(0f, maxY)
            clampedEdge = true
        }
        // 镜框单边尺寸大于页面：贴边后仍有一边留在页外，同样记贴边钳制。
        if (x + rect.w > pw || y + rect.h > ph) {
            clampedEdge = true
        }

        val status = when {
            clampedEdge -> EdgeStatus.CLAMPED_EDGE
            flippedX -> EdgeStatus.FLIP_X
            flippedY -> EdgeStatus.FLIP_Y
            else -> EdgeStatus.INSIDE
        }
        return FlippedLens(
            rect = LensRect(x = x, y = y, w = rect.w, h = rect.h),
            status = status,
            flippedX = flippedX,
            flippedY = flippedY,
            clampedEdge = clampedEdge,
        )
    }
}
