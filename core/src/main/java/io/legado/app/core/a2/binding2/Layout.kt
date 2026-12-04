package io.legado.app.core.a2.binding2

/** 鱼尾位置：上 / 中 / 下。 */
enum class FishTail {
    /** 上鱼尾。 */
    TOP,

    /** 中鱼尾。 */
    MIDDLE,

    /** 下鱼尾。 */
    BOTTOM,
}

/** 版心口型：黑口 / 白口。 */
enum class MouthType {
    /** 黑口：版心上下刻黑线。 */
    BLACK,

    /** 白口：版心留白不刻线。 */
    WHITE,
}

/**
 * 版心版式快照。
 *
 * @param coreWidth 版心宽（mm）；超页宽 1/2 已按 1/2 截断
 * @param coreRatio 版心宽占页宽比例；页宽为 0 记 0 不除零
 * @param tail 鱼尾位置；无法识别回中
 * @param mouth 口型
 * @param tooWide 版心宽超页宽 1/2，已截断
 * @param invalid 鱼尾位置非三值之一，回退中鱼尾
 */
data class LayoutResult(
    val coreWidth: Double,
    val coreRatio: Double,
    val tail: FishTail,
    val mouth: MouthType,
    val tooWide: Boolean,
    val invalid: Boolean,
)

/** 版心与鱼尾排版器：版心宽度受页宽半幅约束，鱼尾位置归一到三值。 */
object Layout {

    /**
     * 折算一页版式。
     *
     * 鱼尾位置非上/中/下三值之一标 invalid 回中；版心宽超页宽 1/2 标 tooWide
     * 按 1/2 截断，避免版心撑破边栏。
     */
    fun layout(pageWidth: Double, coreWidth: Double, tailText: String, mouth: MouthType): LayoutResult {
        val resolved = resolveTail(tailText)
        val invalid = resolved == null
        val tail = resolved ?: FishTail.MIDDLE
        val safePage = pageWidth.coerceAtLeast(0.0)
        val half = safePage / 2.0
        val tooWide = safePage > 0.0 && coreWidth > half
        val safeCore = when {
            safePage == 0.0 -> 0.0
            tooWide -> half
            else -> coreWidth.coerceIn(0.0, safePage)
        }
        val ratio = if (safePage == 0.0) 0.0 else safeCore / safePage
        return LayoutResult(
            coreWidth = safeCore,
            coreRatio = ratio,
            tail = tail,
            mouth = mouth,
            tooWide = tooWide,
            invalid = invalid,
        )
    }

    /** 归一鱼尾方向词；识别不出返回 null，由调用方回中并留 invalid 痕。 */
    private fun resolveTail(text: String): FishTail? = when (text.trim().lowercase()) {
        "top", "upper", "上" -> FishTail.TOP
        "middle", "center", "中" -> FishTail.MIDDLE
        "bottom", "lower", "下" -> FishTail.BOTTOM
        else -> null
    }
}
