package io.legado.app.core.globe

/**
 * 地球仪点选拾取契约（纯 JVM 纯函数，零平台依赖）。
 *
 * 只收命中判定与重叠 / 同名实体消歧降级，不读屏幕管线、不持有渲染器引用：
 * 调用方把本帧可见实体的屏幕坐标 / 层级序装进候选列表，拾取结果以不可变快照返回。
 *
 * 旧件锚点（冻结留作对照）：
 *  - 屏幕半径内取最近 / 最亮、并列取先扫到者：`app/src/main/java/io/legado/app/ui/map/globe/astro/pick/StarPicker.kt:73-94`
 *  - 球面夹角最近邻、并列取表内先出现者：`app/src/main/java/io/legado/app/ui/map/globe/astro/data/RegionHitResolver.kt:38-58`
 *  - 势力重叠区后列为准：`app/src/main/java/io/legado/app/ui/map/globe/replay/power/PowerPolygon.kt:85-95`
 *
 * 〔不许返回 null 了事〕无命中时仍返回结果快照：`degraded=true` 并带上半径外最近候选作降级兜底；
 * 候选列表为空才返回 [GlobePickResult.EMPTY] 空快照，由上层决定是否保持原仪态，core 不抛、不吞。
 */
enum class GlobePickMode {
    /** 半径内取屏幕距离最近者；并列取列表靠前（对齐 StarPicker / RegionHitResolver 并列口径）。 */
    NEAREST,

    /** 半径内取层级序最靠上者（rank 大者胜；并列取列表靠后，对齐 PowerLayer 重叠后列为准）。 */
    TOPMOST,
}

/**
 * 拾取候选实体。
 * @param id 稳定主键；无主键时由调用方填列表下标对应的非负占位
 * @param label 显示名；同名消歧按 label 分组
 * @param x 屏幕 x px
 * @param y 屏幕 y px
 * @param rank 层级序：TOPMOST 模式下越大越在上层；NEAREST 模式下不参与比较
 */
data class GlobePickCandidate(
    val id: Long,
    val label: String,
    val x: Float,
    val y: Float,
    val rank: Int,
)

/**
 * 拾取结果快照（恒非 null）。
 * @property hit 是否有半径内命中
 * @property chosen 命中实体；未命中为 null
 * @property alternatives 半径内其余候选（按所选模式排序，供上层展开同名 / 重叠清单）
 * @property fallback 降级兜底：半径外最近实体；候选为空时为 null
 * @property degraded true = 命中落在半径外、靠最近邻兜底；false = 正常半径内命中或无候选
 */
data class GlobePickResult(
    val hit: Boolean,
    val chosen: GlobePickCandidate?,
    val alternatives: List<GlobePickCandidate>,
    val fallback: GlobePickCandidate?,
    val degraded: Boolean,
) {
    companion object {
        /** 无候选空快照；上层保持原仪态，不凭空选中任何实体。 */
        val EMPTY: GlobePickResult = GlobePickResult(
            hit = false,
            chosen = null,
            alternatives = emptyList(),
            fallback = null,
            degraded = false,
        )
    }
}

object GlobePickContract {

    /** 默认拾取半径 px（对齐 StarPicker.PICK_RADIUS_DP=20dp 的屏幕侧口径；dp→px 换算归视觉侧）。 */
    const val DEFAULT_RADIUS_PX: Float = 20f

    /**
     * 拾取主入口。
     * @param touchX 触点屏幕 x px
     * @param touchY 触点屏幕 y px
     * @param candidates 本帧可见候选；顺序即列表优先级序
     * @param radiusPx 命中半径 px；非正按 [DEFAULT_RADIUS_PX] 兜底
     * @param mode 消歧模式：最近邻 / 取上层
     */
    fun pick(
        touchX: Float,
        touchY: Float,
        candidates: List<GlobePickCandidate>,
        radiusPx: Float = DEFAULT_RADIUS_PX,
        mode: GlobePickMode = GlobePickMode.NEAREST,
    ): GlobePickResult {
        if (!touchX.isFinite() || !touchY.isFinite()) return GlobePickResult.EMPTY
        if (candidates.isEmpty()) return GlobePickResult.EMPTY

        val radius = if (radiusPx.isFinite() && radiusPx > 0f) radiusPx else DEFAULT_RADIUS_PX
        val radiusSq = radius * radius

        val scored = candidates.mapIndexed { index, c -> index to c }
        val within = scored.filter { (_, c) -> distSq(touchX, touchY, c) <= radiusSq }

        if (within.isNotEmpty()) {
            val chosen = choose(within, mode, touchX, touchY)
            val alternatives = within
                .filter { (index, _) -> index != chosen.first }
                .map { it.second }
            return GlobePickResult(
                hit = true,
                chosen = chosen.second,
                alternatives = alternatives,
                fallback = chosen.second,
                degraded = false,
            )
        }

        // 半径外：取整体最近邻作降级兜底，不返回 null；上层据此决定是否放宽半径或保持仪态。
        val nearest = scored.minByOrNull { (_, c) -> distSq(touchX, touchY, c) }!!
        return GlobePickResult(
            hit = false,
            chosen = null,
            alternatives = emptyList(),
            fallback = nearest.second,
            degraded = true,
        )
    }

    /** 同名消歧：在同名候选里再取模式最优者；供上层按 label 二次落选用。 */
    fun pickByName(
        touchX: Float,
        touchY: Float,
        candidates: List<GlobePickCandidate>,
        label: String,
        radiusPx: Float = DEFAULT_RADIUS_PX,
        mode: GlobePickMode = GlobePickMode.NEAREST,
    ): GlobePickResult = pick(
        touchX, touchY,
        candidates.filter { it.label == label },
        radiusPx, mode,
    )

    /**
     * NEAREST 比较器（internal 可测）：主键距离平方升序，并列取索引靠前（索引升序）。
     * 提为独立函数：测试直接对比较器断言双向符号，与列表遍历序解耦；第二键被删即红。
     */
    internal fun nearestComparator(
        touchX: Float,
        touchY: Float,
    ): Comparator<Pair<Int, GlobePickCandidate>> =
        compareBy({ distSq(touchX, touchY, it.second) }, { it.first })

    /**
     * TOPMOST 比较器（internal 可测）：主键 rank 升序（由 maxWith 取大者），并列取索引升序；
     * 提为独立函数供比较器级用例直接断言，与遍历序解耦。
     */
    internal fun topmostComparator(): Comparator<Pair<Int, GlobePickCandidate>> =
        compareBy({ it.second.rank }, { it.first })

    private fun choose(
        within: List<Pair<Int, GlobePickCandidate>>,
        mode: GlobePickMode,
        touchX: Float,
        touchY: Float,
    ): Pair<Int, GlobePickCandidate> = when (mode) {
        // NEAREST：距离平方最小；并列取索引靠前（严格小于才替换，结果确定可复测）。
        GlobePickMode.NEAREST -> within.minWith(nearestComparator(touchX, touchY))

        // TOPMOST：rank 最大；并列取索引靠后（后列为准）。
        GlobePickMode.TOPMOST -> within.maxWith(topmostComparator())
    }

    private fun distSq(touchX: Float, touchY: Float, c: GlobePickCandidate): Float {
        val dx = c.x - touchX
        val dy = c.y - touchY
        return dx * dx + dy * dy
    }
}
