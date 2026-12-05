package io.legado.app.core.sky

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 星空天象层 · 星等分档与按层级抽稀内核（纯 JVM 纯函数，零平台依赖，不联网、不读时钟、不取随机）。
 * 归属：给定星点集合（赤经、赤纬、星等、可选色指数）、缩放标量、密度档与粒子预算，算出入选星点、
 * 档位、绘制尺寸 / 透明度 / 辉光、抽稀数、每档数量、预算是否超支。只出描述不出绘制。
 *
 * 规格回源（切片-26，`docs/落文-规格切片/切片-26-星空天象层.md`）：尺寸六档表（:54，规格:148）
 * ≤−1.5→9px；0→5px；2→3px；4.5→1.5px；6.5→1px；>6.5→0.8px；`MAG_DEPTH_LIMIT=11.5`（:65，规格:349）；
 * `MAG_BRIGHT_ENTITY=6.5`（:66，规格:350）；金字塔两级 9 / 11.5 等（:67，规格:351）；`STAR_SPIKE_MAG=0.5`
 * （:68，规格:352）；低端机粒子减半（切片-08:34）。兜底（规格未给逐档上限 / 逐档 alpha / 网格边长，
 * 理由见报告参数表）：亮星档 T1–T3 全保；暗档 T4–T7 受上限 × 密度 × 缩放约束，网格分桶轮取保证
 * 天区均匀；预算不足先砍最暗档，亮星保底留痕。
 *
 * 边界口径（写码期必读 §1.3：边界进类型，禁 `null` / 默认值兜底 / 静默降级）：缩放非有限 →
 * [StarFieldLodVerdict.InvalidZoom]；预算为负 → [StarFieldLodVerdict.InvalidBudget]；星表空 →
 * [StarFieldLodVerdict.EmptyCatalog]；星等 NaN / 赤纬越界 / 坐标非有限进 `invalidStars` 留痕剔除；
 * 赤经越界按 360° 取模折回；超深星单独记账。全程不抛异常穿透、不返 `null`。
 */
object StarFieldLodPlanner {

    /** 深度星等上限：深于此值的星不进本轮（切片-26:65，规格:349，写死不许改）。 */
    const val MAG_DEPTH_LIMIT: Double = 11.5

    /** 实体星与金字塔密度层分界（切片-26:66，规格:350）。 */
    const val MAG_BRIGHT_ENTITY: Double = 6.5

    /** 辉光 / 四芒星等门槛：只给亮于此值的星（切片-26:68，规格:352）。 */
    const val STAR_SPIKE_MAG: Double = 0.5

    /** 辉光颗数上限：规格:352「约 16 颗」；16 为兜底取整，超出即使星等达标也不加辉光。 */
    const val SPIKE_CAP: Int = 16

    /** 抽稀网格边长（度）；兜底取值，规格未给网格粒度。 */
    const val GRID_CELL_DEG: Double = 15.0

    /** 缩放系数下限：最远全景视角下暗档保留比例（兜底；切片-26:15 缩放线性连续不设档）。 */
    const val ZOOM_FAR_FACTOR: Double = 0.5

    /** 原因码：星等为 NaN / ±Infinity。 */
    const val REASON_MAG_NON_FINITE: String = "MAG_NON_FINITE"

    /** 原因码：赤纬不在 [-90, 90]。 */
    const val REASON_DEC_OUT_OF_RANGE: String = "DEC_OUT_OF_RANGE"

    /** 原因码：赤经 / 赤纬非有限值。 */
    const val REASON_COORD_NON_FINITE: String = "COORD_NON_FINITE"

    /** 原因码：星等深于 [MAG_DEPTH_LIMIT]。 */
    const val REASON_BEYOND_DEPTH: String = "BEYOND_DEPTH"

    /**
     * 星等档位：从最亮到最暗七档。`rank` 越小越亮，预算砍档从最大 `rank` 起。
     *
     * @param rank 亮度序：0 最亮，6 最暗
     * @param magCeiling 本档上界（含）；下界由上一档上界界定，T1 下界为 −∞
     * @param sizePx 规格:148 直径 px 表原样回传；规格口径为直径，绘制层按自身约定换算半径
     * @param baseAlpha 本档基准透明度；规格未给逐档星点 alpha，此为兜底值
     * @param capped true 暗档受上限与预算约束；false 亮星档保底不限量
     */
    enum class StarTier(
        val rank: Int,
        val magCeiling: Double,
        val sizePx: Double,
        val baseAlpha: Double,
        val capped: Boolean,
    ) {
        /** T1 超亮：mag ≤ −1.5，9px，辉光候选。 */
        SUPER_BRIGHT(0, -1.5, 9.0, 1.00, false),

        /** T2 亮：−1.5 < mag ≤ 0，5px。 */
        BRIGHT(1, 0.0, 5.0, 0.95, false),

        /** T3 中亮：0 < mag ≤ 2，3px。 */
        MID_BRIGHT(2, 2.0, 3.0, 0.88, false),

        /** T4 中暗：2 < mag ≤ 4.5，1.5px，暗档抽稀起点。 */
        MID_DIM(3, 4.5, 1.5, 0.78, true),

        /** T5 暗实体：4.5 < mag ≤ 6.5，1px，实体星层最暗档。 */
        DIM_ENTITY(4, 6.5, 1.0, 0.68, true),

        /** T6 金字塔 L9：6.5 < mag ≤ 9，0.8px，alpha 补偿。 */
        PYRAMID_L9(5, 9.0, 0.8, 0.52, true),

        /** T7 金字塔 L11.5：9 < mag ≤ 11.5，0.8px，alpha 补偿最暗档。 */
        PYRAMID_L11(6, 11.5, 0.8, 0.38, true),
        ;

        companion object {
            /** 按星等落档；深于 [MAG_DEPTH_LIMIT] 返回 null（超深剔除，不走非法分支）。 */
            fun ofMagnitude(mag: Double): StarTier? {
                if (mag > MAG_DEPTH_LIMIT) return null
                return values().firstOrNull { mag <= it.magCeiling }
            }
        }
    }

    /**
     * 屏幕像素密度档：决定暗档保留比例。
     *
     * @param densityFactor 暗档数量系数；亮星档不受此系数压缩
     */
    enum class DensityTier(val densityFactor: Double) {
        /** 低端机：粒子减半（切片-08:34「hardwareConcurrency < 4 → 粒子减半」）。 */
        LOW(0.5),

        /** 常规机：系数 1.0。 */
        MEDIUM(1.0),

        /** 高端机：系数 1.2（兜底；规格未给高端加成，留接线层按真机样本复核）。 */
        HIGH(1.2),
    }

    /**
     * 待规划星点快照；字段只读，本件绝不就地修改入参集合。
     *
     * @param id 稳定标识，同档破平按此升序兜底，保证同输入两次顺序一致
     * @param raDeg 赤经（度）；合法口径 [0,360)，越界按 360° 取模折回
     * @param decDeg 赤纬（度）；合法口径 [-90,90]，越界记非法剔除
     * @param magnitude 视星等（Vt）；越小越亮；NaN / ±Infinity 记非法剔除
     * @param colorBv 色指数 B−V，可空；空值不着色温（切片-26:96）
     */
    data class StarInput(
        val id: String,
        val raDeg: Double,
        val decDeg: Double,
        val magnitude: Double,
        val colorBv: Double? = null,
    )

    /**
     * 视口上下文快照；入参集合在件内复制后操作，调用方原集合不被改写。
     *
     * @param zoom01 缩放标量，0 = 最远全景，1 = 最近局部；非有限值落 [StarFieldLodVerdict.InvalidZoom]，
     *   越界有限值钳回 [0,1] 并在结果标 `zoomCoerced`
     * @param fovDeg 视场角（度），可选；本件只记录口径不参与分档，投影层另单使用
     * @param densityTier 屏幕像素密度档，决定暗档保留比例
     * @param particleBudget 本轮粒子预算（入选上限）；<0 落 [StarFieldLodVerdict.InvalidBudget]，=0 全砍留痕
     */
    data class SkyViewContext(
        val zoom01: Double,
        val fovDeg: Double? = null,
        val densityTier: DensityTier = DensityTier.MEDIUM,
        val particleBudget: Int,
    )

    /**
     * 入选星点描述：档位 + 尺寸 + 透明度 + 辉光标记；只出描述，不含绘制指令。
     *
     * @param sizePx 规格:148 直径 px 表值，原样回传
     * @param alpha 本档基准透明度，经密度 / 缩放系数后的最终值
     * @param glow 是否加辉光；仅最亮前 [SPIKE_CAP] 且 mag ≤ [STAR_SPIKE_MAG] 者为 true
     */
    data class SelectedStar(
        val id: String,
        val raDeg: Double,
        val decDeg: Double,
        val magnitude: Double,
        val colorBv: Double?,
        val tier: StarTier,
        val sizePx: Double,
        val alpha: Double,
        val glow: Boolean,
    )

    /** 被剔除的非法星点留痕：原因码 + 原值回显，供上层回显「示意星空」或重试提示。 */
    data class InvalidStar(
        val id: String,
        val raDeg: Double,
        val decDeg: Double,
        val magnitude: Double,
        val reasonCode: String,
        val reason: String,
    )

    /** 规划结论封闭状态：正常规划 / 星表为空 / 缩放非法 / 预算非法。四态互斥，禁 `null`、禁静默降级。 */
    sealed interface StarFieldLodVerdict {

        /**
         * 正常规划结论：入选清单 + 抽稀留痕 + 每档实际数量 + 预算超支标记。
         *
         * @param selected 入选星点，按档位（亮→暗）、档内星等升序、id 升序排列，确定性有序
         * @param droppedCount 未入选总数（非法 + 超深 + 抽稀 + 预算砍档之和）
         * @param droppedByTier 各档被抽稀 / 砍档数量（不含非法与超深）
         * @param droppedBeyondDepth 星等深于 [MAG_DEPTH_LIMIT] 的剔除数
         * @param perTierCounts 各档实际入选数量；未入选档不在表内
         * @param budgetExceeded true 各档按先暗后亮整档砍完后入选仍超预算，超支留痕交上层；
         *   网格抽稀阶段亮星档不压缩，预算砍档阶段末级才回砍亮星档
         * @param zoomCoerced true 输入缩放标量越界，已钳回 [0,1]
         */
        data class Planned(
            val selected: List<SelectedStar>,
            val droppedCount: Int,
            val droppedByTier: Map<StarTier, Int>,
            val droppedBeyondDepth: Int,
            val invalidStars: List<InvalidStar>,
            val perTierCounts: Map<StarTier, Int>,
            val budget: Int,
            val budgetExceeded: Boolean,
            val zoomCoerced: Boolean,
            val note: String,
        ) : StarFieldLodVerdict

        /** 星表为空：没有可规划对象，本态不产生入选清单。 */
        data class EmptyCatalog(val reason: String) : StarFieldLodVerdict

        /** 缩放非法：缩放标量非有限值；本态不做任何分档判断。 */
        data class InvalidZoom(val zoom01: Double, val reason: String) : StarFieldLodVerdict

        /** 预算非法：粒子预算为负；预算为 0 不属本态，走全砍留痕的 [Planned]。 */
        data class InvalidBudget(val budget: Int, val reason: String) : StarFieldLodVerdict
    }

    /**
     * 规划一次星空入选集合：纯函数、确定性；同输入两次返回逐序一致，不就地改入参。
     * 校验顺序：缩放 → 预算 → 星表空 → 非法 / 超深分流 → 分档 → 网格抽稀 → 预算砍档 → 辉光标记。
     */
    fun plan(stars: List<StarInput>, context: SkyViewContext): StarFieldLodVerdict {
        // 入参复制：清单另建容器，后续排序 / 筛选不碰调用方原集合。
        val catalog = stars.map { it.copy() }

        // ① 缩放非法：非有限值无法比较远近，钳位也无意义。
        val zoom = context.zoom01
        if (!zoom.isFinite()) {
            return StarFieldLodVerdict.InvalidZoom(
                zoom01 = zoom,
                reason = "缩放标量必须为有限值",
            )
        }
        val zoomCoerced = zoom !in 0.0..1.0
        val zoom01 = zoom.coerceIn(0.0, 1.0)

        // ② 预算非法：负预算没有语义；0 是合法边界（全砍留痕），不走本分支。
        val budget = context.particleBudget
        if (budget < 0) {
            return StarFieldLodVerdict.InvalidBudget(
                budget = budget,
                reason = "粒子预算不能为负",
            )
        }

        // ③ 星表为空：无可规划对象。
        if (catalog.isEmpty()) {
            return StarFieldLodVerdict.EmptyCatalog(
                reason = "星表为空，无可规划星点",
            )
        }

        // ④ 非法 / 超深分流：非法留痕剔除；超深单独记账；合法星折回赤经后入档。
        val invalid = mutableListOf<InvalidStar>()
        val valid = mutableListOf<StarInput>()
        var beyondDepth = 0

        for (star in catalog) {
            when {
                !star.magnitude.isFinite() -> invalid += invalidOf(
                    star, REASON_MAG_NON_FINITE, "星等为 NaN 或 ±Infinity，无法参与分档",
                )

                !star.raDeg.isFinite() || !star.decDeg.isFinite() -> invalid += invalidOf(
                    star, REASON_COORD_NON_FINITE, "赤经 / 赤纬为非有限值",
                )

                star.decDeg < -90.0 || star.decDeg > 90.0 -> invalid += invalidOf(
                    star, REASON_DEC_OUT_OF_RANGE, "赤纬 ${star.decDeg} 越界，合法区间 [-90, 90]",
                )

                else -> {
                    val tier = StarTier.ofMagnitude(star.magnitude)
                    if (tier == null) {
                        beyondDepth += 1
                    } else {
                        valid += star.copy(raDeg = wrapRa(star.raDeg))
                    }
                }
            }
        }

        // ⑤ 分档 + 确定性排序：档位亮→暗，档内星等升序（亮在前），同星等按 id 升序兜底。
        val tiered: List<Pair<StarInput, StarTier>> = valid.mapNotNull { star ->
            StarTier.ofMagnitude(star.magnitude)?.let { star to it }
        }.sortedWith(
            compareBy(
                { it.second.rank },
                { it.first.magnitude },
                { it.first.id },
            ),
        )

        // ⑥ 每档网格抽稀：亮星档全保；暗档按上限网格轮取，保证 occupied 天区不整片缺口。
        val densityFactor = context.densityTier.densityFactor
        val zoomFactor = ZOOM_FAR_FACTOR + (1.0 - ZOOM_FAR_FACTOR) * zoom01
        val droppedByTier = mutableMapOf<StarTier, Int>()
        val picked = mutableListOf<Pair<StarInput, StarTier>>()

        StarTier.values().forEach { tier ->
            val inTier = tiered.filter { it.second == tier }
            if (inTier.isEmpty()) return@forEach
            val cap = tierCap(tier, densityFactor, zoomFactor)
            val (kept, dropped) = thinByGrid(inTier.map { it.first }, cap)
            if (dropped > 0) droppedByTier[tier] = dropped
            picked += kept.map { it to tier }
        }

        // ⑦ 预算砍档：预算不足时从最暗档整档砍起；暗档砍净后末级才回砍亮星档；砍档记账并入 droppedByTier。
        val afterThinning = picked.toList()
        var remain = afterThinning.toMutableList()
        if (budget < remain.size) {
            // 砍档从最暗档起；暗档砍净后仍超预算，末级才回砍亮星档（先暗后亮），逐条记账守恒。
            for (tier in StarTier.values().sortedByDescending { it.rank }) {
                if (budget >= remain.size) break
                val cut = remain.filter { it.second == tier }
                if (cut.isNotEmpty()) {
                    droppedByTier[tier] = (droppedByTier[tier] ?: 0) + cut.size
                    remain.removeAll { it.second == tier }
                }
            }
        }
        val budgetExceeded = remain.size > budget

        // ⑧ 辉光标记：入选清单内最亮前 SPIKE_CAP 且 mag ≤ STAR_SPIKE_MAG 者加辉光。
        val glowIds = remain.asSequence()
            .filter { it.first.magnitude <= STAR_SPIKE_MAG }
            .sortedWith(compareBy({ it.first.magnitude }, { it.first.id }))
            .take(SPIKE_CAP)
            .map { it.first.id }
            .toSet()

        val selected = remain.map { (star, tier) ->
            SelectedStar(
                id = star.id,
                raDeg = star.raDeg,
                decDeg = star.decDeg,
                magnitude = star.magnitude,
                colorBv = star.colorBv,
                tier = tier,
                sizePx = tier.sizePx,
                alpha = tierAlpha(tier, densityFactor, zoomFactor),
                glow = star.id in glowIds,
            )
        }

        val perTierCounts = selected.groupingBy { it.tier }.eachCount()
        // droppedByTier 汇总抽稀剔除与预算砍档；非法与超深另计，三者之和即未入选总数。
        val droppedCount = invalid.size + beyondDepth + droppedByTier.values.sum()

        val note = when {
            selected.isEmpty() && budget == 0 -> "预算为 0，本轮全部星点留痕不入选"
            budgetExceeded -> "各档砍完后入选仍超预算，超支留痕交上层降级"
            droppedByTier.isEmpty() && invalid.isEmpty() && beyondDepth == 0 -> "预算充足，全部合法星点入选"
            else -> "暗档已按层级抽稀，砍档与非法星点见留痕清单"
        }

        return StarFieldLodVerdict.Planned(
            selected = selected,
            droppedCount = droppedCount,
            droppedByTier = droppedByTier.toMap(),
            droppedBeyondDepth = beyondDepth,
            invalidStars = invalid.toList(),
            perTierCounts = perTierCounts,
            budget = budget,
            budgetExceeded = budgetExceeded,
            zoomCoerced = zoomCoerced,
            note = note,
        )
    }

    /**
     * 暗档每档上限：基准上限 × 密度系数 × 缩放系数；亮星档不限量。基准上限为兜底值
     * （规格未给逐档数量），取值理由见报告参数表。
     */
    private fun tierCap(tier: StarTier, densityFactor: Double, zoomFactor: Double): Int {
        if (!tier.capped) return Int.MAX_VALUE
        val baseCap = when (tier) {
            StarTier.MID_DIM -> 400
            StarTier.DIM_ENTITY -> 500
            StarTier.PYRAMID_L9 -> 600
            StarTier.PYRAMID_L11 -> 800
            else -> 400
        }
        return (baseCap * densityFactor * zoomFactor).roundToInt().coerceAtLeast(1)
    }

    /** 档内透明度：基准 alpha 经密度 / 缩放系数轻压，压到底 ≥0.30；亮星档不压缩。兜底口径。 */
    private fun tierAlpha(tier: StarTier, densityFactor: Double, zoomFactor: Double): Double {
        if (!tier.capped) return tier.baseAlpha
        val compress = (densityFactor * zoomFactor).coerceIn(0.5, 1.0)
        return (tier.baseAlpha * compress).coerceIn(0.30, 1.0)
    }

    /** 网格分桶轮取抽稀：同格内按稳定散列序排列，格间轮换取头一颗，保证 occupied 格不留整片缺口；尾部记抽稀剔除。 */
    private fun thinByGrid(stars: List<StarInput>, cap: Int): Pair<List<StarInput>, Int> {
        if (stars.size <= cap) return stars to 0

        val cells = stars.groupBy { cellKey(it) }.toSortedMap(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
        val queues = cells.mapValues { (_, members) ->
            members.sortedWith(compareBy({ stableHash(it.id) }, { it.id })).toMutableList()
        }
        val picked = mutableListOf<StarInput>()
        while (picked.size < cap && queues.values.any { it.isNotEmpty() }) {
            for (key in queues.keys) {
                val queue = queues.getValue(key)
                if (queue.isNotEmpty() && picked.size < cap) {
                    picked += queue.removeFirst()
                }
            }
        }
        return picked.toList() to (stars.size - picked.size)
    }

    /** 非法星留痕构造助手：原值原样回显，原因码与可读原因由调用方给定。 */
    private fun invalidOf(star: StarInput, code: String, reason: String) = InvalidStar(
        id = star.id,
        raDeg = star.raDeg,
        decDeg = star.decDeg,
        magnitude = star.magnitude,
        reasonCode = code,
        reason = reason,
    )

    /** 网格键：赤经格、赤纬格各取整；同格空间相邻，轮取时天区分布均匀。 */
    private fun cellKey(star: StarInput): Pair<Int, Int> {
        val raCell = floor(star.raDeg / GRID_CELL_DEG).toInt()
        val decCell = floor((star.decDeg + 90.0) / GRID_CELL_DEG).toInt()
        return raCell to decCell
    }

    /** 赤经折回 [0,360)：取模为确定性运算，不读随机、不读时钟。 */
    private fun wrapRa(ra: Double): Double = ((ra % 360.0) + 360.0) % 360.0

    /**
     * 稳定散列键：FNV-1a 32 位，按 id 字符串确定性生成；替代随机抽取，保证同输入两次
     * 抽稀结果逐序一致。散列只用于档内破平排序，不参与星等 / 坐标比较。
     */
    private fun stableHash(id: String): Int {
        var hash = -0x7ee3623a // FNV offset basis 32 位
        for (ch in id) {
            hash = hash xor ch.code
            hash *= 0x01000193 // FNV prime 32 位
        }
        return hash
    }
}
