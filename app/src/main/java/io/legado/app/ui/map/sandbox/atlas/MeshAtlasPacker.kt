package io.legado.app.ui.map.sandbox.atlas

/**
 * 图集内矩形（像素坐标，左上角原点）。半开区间：x 在 [x, x+width)，y 在 [y, y+height)。
 * 半开区间让相邻条目共享边界时不算重叠，边界归属无歧义。
 */
data class AtlasRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    val right: Int get() = x + width
    val bottom: Int get() = y + height

    /** 与另一矩形是否相交；共享边不相交（半开区间口径）。 */
    fun intersects(other: AtlasRect): Boolean =
        x < other.right && other.x < right && y < other.bottom && other.y < bottom
}

/** 装箱输入条目：id 唯一标识，widthPx 与 heightPx 为纹理像素尺寸。 */
data class AtlasEntry(val id: String, val widthPx: Int, val heightPx: Int)

/** 装箱失败原因。枚举而非字符串：分支与文案可逐字核对，避免散落文案漂移。 */
enum class AtlasPackFailure {
    /** 单条目某一边长超过图集边长，图集物理上装不下。 */
    ENTRY_TOO_LARGE,

    /** 图集剩余空间排不下该条目，调用方走单张纹理回落。 */
    OVERFLOW,

    /** 输入条目列表为空，无物可装。 */
    EMPTY_INPUT,
}

/** 已装入条目：id 对应图集内矩形坐标。 */
data class PlacedAtlasEntry(val id: String, val rect: AtlasRect)

/** 装箱成功结果：已装条目与图集占用率（装入面积除以图集总面积，0..1）。 */
data class AtlasPackSuccess(
    val placed: List<PlacedAtlasEntry>,
    val occupancyRatio: Double,
)

/** 装箱失败结果：保留已装入部分供诊断，culpritId 为排不下的那条。 */
data class AtlasPackFailure(
    val reason: AtlasPackFailure,
    val placed: List<PlacedAtlasEntry>,
    val culpritId: String?,
)

/** 装箱结果密封式：成功 / 失败两路，调用方按分支取数，不许把失败当成功读。 */
sealed class AtlasPackResult {
    data class Success(val success: AtlasPackSuccess) : AtlasPackResult()
    data class Failed(val failure: AtlasPackFailure) : AtlasPackResult()
}

/**
 * 地形网格图集装箱器（纯 JVM，无 Android 依赖）。
 *
 * 规格 MAP-ATLAS-01：地形网格图集化、合批保 55fps；图集失败回落单张纹理慢渲染。
 * 本件只做确定性二维装箱：输入一组矩形，输出图集内坐标；装不下返回失败结果，
 * 不抛异常，由调用方决定回落路径。
 *
 * 装箱算法：简洁 shelf 货架排布。先按高度降序、宽度降序、id 升序排序，
 * 保证同输入两次装箱结果一致（幂等）；每条目找第一条能放下的货架，
 * 放不下就新开一行；纵向超出图集边长即失败。
 */
object MeshAtlasPacker {

    /** 默认图集边长（像素）：2048，与主流 GPU 纹理上限留余量。 */
    const val DEFAULT_ATLAS_SIZE: Int = 2048

    /** 条目之间预留的像素间隔，避免采样越界蹭到相邻纹理。 */
    const val DEFAULT_GAP: Int = 1

    private data class Shelf(var x: Int, val y: Int, var height: Int)

    /**
     * 把 [entries] 装箱进边长 [atlasSize] 的方形图集。
     * @param gapPx 条目间预留间隔像素，计入横向 / 纵向占用
     * @return 成功带坐标与占用率；失败带原因与已装部分
     */
    fun pack(
        entries: List<AtlasEntry>,
        atlasSize: Int = DEFAULT_ATLAS_SIZE,
        gapPx: Int = DEFAULT_GAP,
    ): AtlasPackResult {
        if (atlasSize <= 0) {
            return AtlasPackResult.Failed(
                AtlasPackFailure(AtlasPackFailure.OVERFLOW, emptyList(), null)
            )
        }
        if (entries.isEmpty()) {
            return AtlasPackResult.Failed(
                AtlasPackFailure(AtlasPackFailure.EMPTY_INPUT, emptyList(), null)
            )
        }

        // 确定性排序：高度降序优先（高条目先占位），并列再比宽度，最后 id 升序兜底，
        // 保证同尺寸条目交换输入顺序不改变装箱结果。
        val ordered = entries.sortedWith(
            compareByDescending<AtlasEntry> { it.heightPx }
                .thenByDescending { it.widthPx }
                .thenBy { it.id }
        )

        val shelves = mutableListOf<Shelf>()
        val placed = mutableListOf<PlacedAtlasEntry>()

        for (entry in ordered) {
            val w = entry.widthPx
            val h = entry.heightPx
            if (w <= 0 || h <= 0) {
                return AtlasPackResult.Failed(
                    AtlasPackFailure(AtlasPackFailure.OVERFLOW, placed.toList(), entry.id)
                )
            }
            if (w > atlasSize || h > atlasSize) {
                return AtlasPackResult.Failed(
                    AtlasPackFailure(AtlasPackFailure.ENTRY_TOO_LARGE, placed.toList(), entry.id)
                )
            }

            val reservedW = w + gapPx
            val reservedH = h + gapPx
            var shelf = shelves.firstOrNull { it.height >= h && it.x + reservedW <= atlasSize }

            if (shelf == null) {
                val top = if (shelves.isEmpty()) {
                    0
                } else {
                    shelves.last().y + shelves.last().height + gapPx
                }
                if (top + reservedH > atlasSize) {
                    return AtlasPackResult.Failed(
                        AtlasPackFailure(AtlasPackFailure.OVERFLOW, placed.toList(), entry.id)
                    )
                }
                shelf = Shelf(x = 0, y = top, height = h)
                shelves.add(shelf)
            }

            val rect = AtlasRect(x = shelf.x, y = shelf.y, width = w, height = h)
            placed.add(PlacedAtlasEntry(entry.id, rect))
            shelf.x += reservedW
            shelf.height = maxOf(shelf.height, h)
        }

        val area = placed.sumOf { it.rect.width.toLong() * it.rect.height.toLong() }
        val occupancy = area.toDouble() / (atlasSize.toLong() * atlasSize)
        return AtlasPackResult.Success(AtlasPackSuccess(placed.toList(), occupancy))
    }
}
