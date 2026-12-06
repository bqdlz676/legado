package io.legado.app.core.chronicle

/**
 * 王朝盛衰强度曲线推演内核（纯 JVM；不联网、不读外部年表文件、不引插值库）。
 *
 * 分工：对 W75 年表（[ChronicleTableContract]），W75 管事件编排、干支换算、冲突并列，本层**只出
 * 强度序列**，不排行卷、不算干支；对 W105 政权纪年（[RegimeCalendarContract]），W105 管同年多政权
 * 年号 / 年次与换算对照，本层**不做纪年换算**——入参一律已是公元自然年，不接年号序年、不判正统。
 * 曲线绘制与时间轴联动属表现层另单；本内核只给不可变强度序列与纯函数结论。
 *
 * 口径：画像由调用方注入只读快照 [DynastyProfile]；起止倒置、锚点年越界、强度越界、同年重复、
 * 步长 ≤0、标识空白一律落 sealed 分支带回中文理由，禁 `null` 兜底、禁静默择一；强度严格落 0..1，
 * 在册区间外置强度为 0。
 */
interface DynasticVitalityContract {

    /** 里程碑性质（仅标注回源，不参与插值裁决）：开国 / 盛世 / 转折 / 衰乱 / 亡国。 */
    enum class MilestoneKind {
        FOUNDING, ZENITH, TURNING, DECLINE, FALL
    }

    /**
     * 单条盛衰锚点（不可变注入快照）。[year] 须落在所属王朝起止闭区间内；[strength] 为 [0,1]
     * 国势强度（0 倾覆，1 极盛）；[kind] 性质、[label] 可读短句，均仅标注回源。
     */
    data class Milestone(
        val year: Int,
        val strength: Double,
        val kind: MilestoneKind,
        val label: String,
    )

    /**
     * 王朝盛衰画像（不可变注入快照）。[regime] 为并立消歧键（大小写敏感）；[firstYear]/[lastYear]
     * 为开国 / 亡国公元年（含），区间外置强度 0；[milestones] 少于 2 时整条走默认弧线近似。
     */
    data class DynastyProfile(
        val regime: String,
        val label: String,
        val firstYear: Int,
        val lastYear: Int,
        val milestones: List<Milestone>,
    )

    /** 单年强度采样点（不可变）；[strength] 闭区间 [0,1]。 */
    data class VitalityPoint(
        val year: Int,
        val strength: Double,
    )

    /**
     * 两朝曲线交叉记录（不可变）；相邻采样年强度差变号即记一次，不按正统 / 强弱择优。
     * [year] 为变号前一采样年；[regimeA]/[regimeB] 为先后登记政权；[strengthA]/[strengthB] 为交叉年强度。
     */
    data class Crossing(
        val year: Int,
        val regimeA: String,
        val regimeB: String,
        val strengthA: Double,
        val strengthB: Double,
    )

    /** 单朝已推演曲线（不可变）；并立对照时逐条并列保留。 */
    data class RegimeCurve(
        val regime: String,
        val label: String,
        val firstYear: Int,
        val lastYear: Int,
        val points: List<VitalityPoint>,
        val crossings: List<Crossing>,
    )

    /**
     * 四态封闭结论：成曲线 / 近似 / 降级 / 数据不足，互斥，禁 null 兜底。
     * 优先级：硬伤先落 [InsufficientData]；锚点不足落 [Approximated]；端点未覆盖或插值被钳制落
     * [Degraded]；锚点齐备且全程无越界才落 [Curved]。
     */
    sealed interface VitalityResult {

        /** 成曲线：锚点 ≥2 且覆盖端点，分段单调三次插值全程无越界。[series] 为逐年序列，[regimes] 为各朝明细。 */
        data class Curved(
            val series: List<VitalityPoint>,
            val regimes: List<RegimeCurve>,
        ) : VitalityResult

        /** 近似：锚点少于 2，整条按默认弧线生成，不冒充锚定曲线；[reason] 留痕缺口与弧线口径。 */
        data class Approximated(
            val series: List<VitalityPoint>,
            val reason: String,
        ) : VitalityResult

        /** 降级：端点外侧由默认弧线补接，或插值个别点越界被钳制；[reason] 留痕降级区间。 */
        data class Degraded(
            val series: List<VitalityPoint>,
            val reason: String,
        ) : VitalityResult

        /** 数据不足 / 不可受理：步长 ≤0、起止倒置、标识空白、锚点越界 / 强度越界 / 同年重复、表空。 */
        data class InsufficientData(val reason: String) : VitalityResult
    }

    /** 判定规则与曲线口径集中处（纯函数，阈值 / 常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 默认采样步长（年）；1 = 逐年采样。步长 ≤0 由闸门拒绝，不在此兜底。 */
        const val DEFAULT_STEP: Int = 1

        /** 强度下界；任何采样点与锚点强度不得低于此值。 */
        const val STRENGTH_MIN: Double = 0.0

        /** 强度上界；任何采样点与锚点强度不得高于此值。 */
        const val STRENGTH_MAX: Double = 1.0

        /** 默认弧线起势强度：新朝初立根基未稳，自低位起势（沙盘推演档，回源复核只改此行）。 */
        const val DEFAULT_RISE_START: Double = 0.20

        /** 默认弧线高位（盛世平台上沿）。 */
        const val DEFAULT_PLATEAU_HIGH: Double = 0.65

        /** 默认弧线平台下沿（平缓段尾）。 */
        const val DEFAULT_PLATEAU_LOW: Double = 0.55

        /** 默认弧线末年强度（亡国段末位）。 */
        const val DEFAULT_FALL_END: Double = 0.15

        /** 默认弧线三段分界：[0,1/3) 渐起、[1/3,2/3) 平缓、[2/3,1] 跌落。 */
        private const val ARC_SPLIT: Double = 1.0 / 3.0

        /** 交叉年排序键：先年、再政权标识字典序，保证同输入两次求解次序一致。 */
        private val CROSSING_ORDER: Comparator<Crossing> =
            compareBy({ it.year }, { it.regimeA }, { it.regimeB })

        /** 单朝推演入口：画像 + 步长 → 四态结论；校验顺序见 [VitalityResult] KDoc。纯函数，不读时钟不抛异常。 */
        fun build(profile: DynastyProfile, step: Int = DEFAULT_STEP): VitalityResult {
            // 闸门①：步长 ≤0 采样无法确定性推进，显式拒绝。
            if (step <= 0) {
                return VitalityResult.InsufficientData("采样步长 $step ≤ 0，无法确定性推进逐年采样")
            }
            // 闸门②：标识空白不可回源；起止倒置时间区间不成形。
            if (profile.regime.isBlank()) {
                return VitalityResult.InsufficientData("政权标识空白，盛衰曲线无法回源定位")
            }
            if (profile.firstYear > profile.lastYear) {
                return VitalityResult.InsufficientData(
                    "政权「${profile.label}」起止年倒置：开国年 ${profile.firstYear} " +
                        "晚于亡国年 ${profile.lastYear}",
                )
            }
            // 闸门③：逐条锚点硬伤；命中即拒绝，理由原样带回。
            val anchorIssue = validateMilestones(profile)
            if (anchorIssue != null) return VitalityResult.InsufficientData(anchorIssue)

            // 分支①：锚点少于 2，无法夹出分段区间；整条走默认弧线近似。
            if (profile.milestones.size < 2) {
                val series = sampleDefaultArc(profile.firstYear, profile.lastYear, step)
                return VitalityResult.Approximated(
                    series = series,
                    reason = "里程碑 ${profile.milestones.size} 个（少于 2），不足以锚定分段曲线，" +
                        "按默认弧线「立国渐起—中段平缓—末年跌落」近似",
                )
            }

            val anchors = profile.milestones.sortedBy { it.year }
                .map { Anchor(it.year, it.strength) }
            val coversEnds = anchors.first().year == profile.firstYear &&
                anchors.last().year == profile.lastYear
            val (series, clampedCount) = sampleAnchored(profile, anchors, step)

            // 分支②：插值越界被钳制，或端点外侧靠默认弧线补接；序列完整但留降级痕。
            val reason = when {
                clampedCount > 0 ->
                    "插值在 $clampedCount 个采样点越出 0..1，已钳制回界内；曲线受切线约束仍单调可溯"
                !coversEnds ->
                    "里程碑未覆盖开国 / 亡国端点，端点外侧区间按默认弧线补接，锚定段与补接段在锚点处衔接"
                else -> null
            }
            if (reason != null) return VitalityResult.Degraded(series = series, reason = reason)
            return VitalityResult.Curved(
                series = series,
                regimes = listOf(
                    RegimeCurve(profile.regime, profile.label, profile.firstYear,
                        profile.lastYear, series, emptyList()),
                ),
            )
        }

        /** 并立对照入口：多朝画像 → 四态结论；各朝曲线并列，标出两两交叉年，不按正统择优。纯函数。 */
        fun compare(profiles: List<DynastyProfile>, step: Int = DEFAULT_STEP): VitalityResult {
            if (step <= 0) {
                return VitalityResult.InsufficientData("采样步长 $step ≤ 0，无法确定性推进逐年采样")
            }
            if (profiles.isEmpty()) {
                return VitalityResult.InsufficientData("王朝画像表为空，无盛衰曲线可对照")
            }
            // 逐朝推演；任一朝落数据不足即整体拒绝，不静默剔除该朝凑成并立清单。
            val curves = mutableListOf<RegimeCurve>()
            for (profile in profiles) {
                when (val one = build(profile, step)) {
                    is VitalityResult.InsufficientData -> return one
                    is VitalityResult.Curved -> curves += one.regimes.first()
                    is VitalityResult.Approximated -> curves += one.toRegimeCurve(profile)
                    is VitalityResult.Degraded -> curves += one.toRegimeCurve(profile)
                }
            }
            // 两两求交叉年；按确定性排序键归并到各朝曲线。
            val crossings = mutableListOf<Crossing>()
            for (i in curves.indices) {
                for (j in i + 1 until curves.size) {
                    crossings += crossingsBetween(curves[i], curves[j])
                }
            }
            val sortedCrossings = crossings.sortedWith(CROSSING_ORDER)
            val withCrossings = curves.map { curve ->
                val mine = sortedCrossings.filter {
                    it.regimeA == curve.regime || it.regimeB == curve.regime
                }
                curve.copy(crossings = mine)
            }
            return VitalityResult.Curved(series = withCrossings.first().points, regimes = withCrossings)
        }

        /** 区间外置 0 查询：区间外返回 [STRENGTH_MIN]；区间内按相邻采样点线性回插，不猜邻接王朝。 */
        fun strengthAt(
            points: List<VitalityPoint>,
            firstYear: Int,
            lastYear: Int,
            year: Int,
        ): Double {
            if (year < firstYear || year > lastYear) return STRENGTH_MIN
            return valueAt(points, year)
        }

        /** 逐条锚点闸门：返回中文理由即硬伤；null = 锚点齐备可推演。 */
        private fun validateMilestones(profile: DynastyProfile): String? {
            for (milestone in profile.milestones) {
                if (milestone.year < profile.firstYear || milestone.year > profile.lastYear) {
                    return "里程碑「${milestone.label}」年 ${milestone.year} 越出在册区间 " +
                        "${profile.firstYear}–${profile.lastYear}"
                }
                if (milestone.strength < STRENGTH_MIN || milestone.strength > STRENGTH_MAX) {
                    return "里程碑「${milestone.label}」强度 ${milestone.strength} 越出 0..1 界"
                }
            }
            // 同年两条锚点强度不一 = 同一时点两个国势，归属不可判，拒绝入表。
            val duplicate = profile.milestones.groupBy { it.year }
                .entries.firstOrNull { (_, list) -> list.size > 1 }
            if (duplicate != null) {
                return "公元 ${duplicate.key} 年登记 ${duplicate.value.size} 条里程碑，同年强度歧义"
            }
            return null
        }

        /** 采样年序列：开国年起按步长推进，亡国年强制收口（不被步长整除也落在端点）。 */
        private fun sampleYears(firstYear: Int, lastYear: Int, step: Int): List<Int> {
            val years = mutableListOf<Int>()
            var year = firstYear
            while (year < lastYear) {
                years += year
                year += step
            }
            years += lastYear
            return years
        }

        /**
         * 默认弧线：归一化 t ∈ [0,1] → 强度。渐起段升至 [DEFAULT_PLATEAU_HIGH]，平缓段缓落至
         * [DEFAULT_PLATEAU_LOW]，跌落段落至 [DEFAULT_FALL_END]；段内 smoothstep 缓入缓出。
         */
        private fun defaultArc(t: Double): Double {
            val clampedT = t.coerceIn(STRENGTH_MIN, STRENGTH_MAX)
            return when {
                clampedT < ARC_SPLIT ->
                    lerp(DEFAULT_RISE_START, DEFAULT_PLATEAU_HIGH, smoothstep(clampedT / ARC_SPLIT))
                clampedT < 2.0 * ARC_SPLIT ->
                    lerp(DEFAULT_PLATEAU_HIGH, DEFAULT_PLATEAU_LOW,
                        smoothstep((clampedT - ARC_SPLIT) / ARC_SPLIT))
                else ->
                    lerp(DEFAULT_PLATEAU_LOW, DEFAULT_FALL_END,
                        smoothstep((clampedT - 2.0 * ARC_SPLIT) / ARC_SPLIT))
            }
        }

        /** 默认弧线逐年采样；t 按在册跨度归一化，跨度为 0 时取中位强度口径。 */
        private fun sampleDefaultArc(firstYear: Int, lastYear: Int, step: Int): List<VitalityPoint> {
            val span = (lastYear - firstYear).coerceAtLeast(1)
            return sampleYears(firstYear, lastYear, step).map { year ->
                VitalityPoint(year, defaultArc((year - firstYear).toDouble() / span))
            }
        }

        /** 锚定段采样：锚点间单调三次 Hermite 插值；返回序列与越界钳制点数（>0 上层落降级态）。 */
        private fun sampleAnchored(
            profile: DynastyProfile,
            anchors: List<Anchor>,
            step: Int,
        ): Pair<List<VitalityPoint>, Int> {
            val slopes = monotonicSlopes(anchors)
            var clampedCount = 0
            val points = sampleYears(profile.firstYear, profile.lastYear, step).map { year ->
                val raw = evaluate(profile, anchors, slopes, year)
                val strength = raw.coerceIn(STRENGTH_MIN, STRENGTH_MAX)
                if (strength != raw) clampedCount += 1
                VitalityPoint(year, strength)
            }
            return points to clampedCount
        }

        /** 单点求值：锚点左 / 右侧补接默认弧线，锚点之间走 Hermite 三次段。 */
        private fun evaluate(
            profile: DynastyProfile,
            anchors: List<Anchor>,
            slopes: DoubleArray,
            year: Int,
        ): Double {
            val first = anchors.first()
            val last = anchors.last()
            if (year <= first.year) {
                val t = if (first.year == profile.firstYear) 1.0 else
                    (year - profile.firstYear).toDouble() / (first.year - profile.firstYear)
                return lerp(DEFAULT_RISE_START, first.strength, smoothstep(t.coerceIn(0.0, 1.0)))
            }
            if (year >= last.year) {
                // 锚点已覆盖亡国端点：端点本身直接回锚点强度，不走默认弧线补接。
                if (last.year == profile.lastYear && year == last.year) return last.strength
                val t = if (last.year == profile.lastYear) 1.0 else
                    (year - last.year).toDouble() / (profile.lastYear - last.year)
                return lerp(last.strength, DEFAULT_FALL_END, smoothstep(t.coerceIn(0.0, 1.0)))
            }
            val segment = anchors.indices.first { it < anchors.size - 1 && year <= anchors[it + 1].year }
            return hermite(anchors[segment], slopes[segment], anchors[segment + 1],
                slopes[segment + 1], year)
        }

        /**
         * Fritsch–Carlson 单调三次切线：割线斜率先行，再按单调锥约束收紧端点切线；割线为 0 的
         * 水平段两端切线一并压 0，避免锚点之间过冲越过锚点包络。
         */
        private fun monotonicSlopes(anchors: List<Anchor>): DoubleArray {
            val n = anchors.size
            val secants = DoubleArray(n - 1)
            for (i in 0 until n - 1) {
                secants[i] = (anchors[i + 1].strength - anchors[i].strength) /
                    (anchors[i + 1].year - anchors[i].year)
            }
            val slopes = DoubleArray(n)
            slopes[0] = secants[0]
            slopes[n - 1] = secants[n - 2]
            for (i in 1 until n - 1) {
                val left = secants[i - 1]
                val right = secants[i]
                // 调和平均：非均匀年份间距下比算术平均更贴近两侧割线方向。
                // 两侧割线异号（峰 / 谷）时分母趋近 0，按 Fritsch–Carlson 峰谷处理置切线 0，
                // 避免调和平均除出 NaN / 过冲越过锚点包络。
                slopes[i] = if (left == 0.0 || right == 0.0 || left * right < 0.0) 0.0 else
                    2.0 / (1.0 / left + 1.0 / right)
            }
            for (i in 0 until n - 1) {
                val secant = secants[i]
                if (secant == 0.0) {
                    slopes[i] = 0.0
                    slopes[i + 1] = 0.0
                    continue
                }
                val alpha = slopes[i] / secant
                val beta = slopes[i + 1] / secant
                val cone = alpha * alpha + beta * beta
                if (cone > 9.0 / 4.0) {
                    val tau = 3.0 / Math.sqrt(cone)
                    slopes[i] = tau * alpha * secant
                    slopes[i + 1] = tau * beta * secant
                }
            }
            return slopes
        }

        /** Hermite 三次基函数求值；h 为段长，切线已由 [monotonicSlopes] 约束。 */
        private fun hermite(a: Anchor, slopeA: Double, b: Anchor, slopeB: Double, year: Int): Double {
            val h = (b.year - a.year).toDouble()
            val t = (year - a.year) / h
            val t2 = t * t
            val t3 = t2 * t
            val h00 = 2.0 * t3 - 3.0 * t2 + 1.0
            val h10 = t3 - 2.0 * t2 + t
            val h01 = -2.0 * t3 + 3.0 * t2
            val h11 = t3 - t2
            return h00 * a.strength + h10 * h * slopeA + h01 * b.strength + h11 * h * slopeB
        }

        /** 两两求交叉年：遍历重叠年份，强度差严格变号即记交叉；等强年不重复计数。 */
        private fun crossingsBetween(a: RegimeCurve, b: RegimeCurve): List<Crossing> {
            val overlapLower = maxOf(a.firstYear, b.firstYear)
            val overlapUpper = minOf(a.lastYear, b.lastYear)
            if (overlapLower > overlapUpper) return emptyList()
            val out = mutableListOf<Crossing>()
            var prevYear: Int? = null
            var prevDiff: Double? = null
            var prevA: Double? = null
            var prevB: Double? = null
            var year = overlapLower
            while (year <= overlapUpper) {
                val va = valueAt(a.points, year)
                val vb = valueAt(b.points, year)
                val diff = va - vb
                if (prevYear != null && prevDiff != null && prevA != null && prevB != null &&
                    prevDiff!! * diff < 0.0
                ) {
                    out += Crossing(prevYear!!, a.regime, b.regime, prevA!!, prevB!!)
                }
                prevYear = year
                prevDiff = diff
                prevA = va
                prevB = vb
                year += 1
            }
            return out
        }

        /** 按年在采样点间线性回插；区间外由调用方外置 0，本函数不做平台依赖校验。 */
        private fun valueAt(points: List<VitalityPoint>, year: Int): Double {
            if (points.isEmpty()) return STRENGTH_MIN
            if (year <= points.first().year) return points.first().strength
            if (year >= points.last().year) return points.last().strength
            for (i in 0 until points.size - 1) {
                val left = points[i]
                val right = points[i + 1]
                if (year in left.year..right.year) {
                    if (right.year == left.year) return left.strength
                    val t = (year - left.year).toDouble() / (right.year - left.year)
                    return lerp(left.strength, right.strength, t)
                }
            }
            return points.last().strength
        }

        /** 线性插值；两端点强度已在界内，插值结果不越端点包络。 */
        private fun lerp(from: Double, to: Double, t: Double): Double = from + (to - from) * t

        /** smoothstep 缓动：3t² − 2t³，端点切线水平，衔接处无折角。 */
        private fun smoothstep(t: Double): Double = t * t * (3.0 - 2.0 * t)

        /** 单条锚点中间结构：年份 + 强度，排序与插值共用。 */
        private data class Anchor(val year: Int, val strength: Double)

        /** 近似结果补成单朝曲线，供并立对照并列保留，不丢弃其序列。 */
        private fun VitalityResult.Approximated.toRegimeCurve(profile: DynastyProfile) =
            RegimeCurve(profile.regime, profile.label, profile.firstYear,
                profile.lastYear, series, emptyList())

        /** 降级结果补成单朝曲线；理由留在结论分支内，曲线本身可入并立对照。 */
        private fun VitalityResult.Degraded.toRegimeCurve(profile: DynastyProfile) =
            RegimeCurve(profile.regime, profile.label, profile.firstYear,
                profile.lastYear, series, emptyList())
    }
}

/**
 * 盛衰曲线纯函数门面（归功能侧）：规则收口在 [DynasticVitalityContract.Contract]，
 * 本对象只做门面转发。写法口径同 W75 / W105 门面：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object DynasticVitalityAdvisor : DynasticVitalityContract {

    /** 单朝推演门面：委托 [DynasticVitalityContract.Contract.build]，纯函数无附加状态。 */
    fun build(
        profile: DynasticVitalityContract.DynastyProfile,
        step: Int = DynasticVitalityContract.Contract.DEFAULT_STEP,
    ): DynasticVitalityContract.VitalityResult =
        DynasticVitalityContract.Contract.build(profile, step)

    /** 并立对照门面：委托 [DynasticVitalityContract.Contract.compare]。 */
    fun compare(
        profiles: List<DynasticVitalityContract.DynastyProfile>,
        step: Int = DynasticVitalityContract.Contract.DEFAULT_STEP,
    ): DynasticVitalityContract.VitalityResult =
        DynasticVitalityContract.Contract.compare(profiles, step)

    /** 区间外置 0 查询门面：委托 [DynasticVitalityContract.Contract.strengthAt]。 */
    fun strengthAt(
        points: List<DynasticVitalityContract.VitalityPoint>,
        firstYear: Int,
        lastYear: Int,
        year: Int,
    ): Double =
        DynasticVitalityContract.Contract.strengthAt(points, firstYear, lastYear, year)
}
