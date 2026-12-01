package io.legado.app.help.artifact

/**
 * 名物在全书的时间分布与叙事线索（纯 JVM，A 段纯新增；只出叙事时序分布，不建索引、不算朝代曲线）。
 *
 * 职责边界：W139 [ArtifactBackRefIndex] 负责建「名物 ↔ 正文位置」双向引用表与章级反查；本层不建
 * 位置索引、不做最长优先重叠裁定、不保存段序 / 偏移，只消费上游已归一好的章级命中清单，把某名物的出现
 * 铺到全书进度轴（章序归一为 0..1）做时序分布。W123 [io.legado.app.core.chronicle.DynasticVitality]
 * 负责按公元年推演王朝盛衰强度序列与交叉年；本层不算干支纪年、不算国势强度、不排里程碑，入参一律已是
 * 章序，不接年号 / 公元年换算。时序图绘制（绢帛军图上色、墨爆粒子、暖金辉光、拖动定位联动）属表现层
 * 另单；本件只给不可变桶密度序列与纯函数结论。
 *
 * 口径：画像由调用方注入只读快照；名物为空、章数非正、桶数非正或超上限、共现上限越界、出现清单为空、
 * 章序越界、命中数为负一律落 sealed 分支带回中文理由，禁 `null` 兜底、禁静默降级、禁空白态。纯函数：
 * 不读时钟、不抛运行时异常、不就地改入参；同输入两次调用结果一致（确定性排序贯穿全部列表）。
 */
object ArtifactTimeline {

    /** 默认等宽桶数：全书进度轴 0..1 切多少段做密度聚合；桶数 ≤0 由闸门拒绝，不在此兜底。 */
    const val DEFAULT_BUCKET_COUNT: Int = 10

    /** 共现峰默认取前几名物：同一桶内与目标名物同现次数最高的若干邻居，超出上限由闸门拒绝。 */
    const val DEFAULT_TOP_PEERS: Int = 5

    /** 桶数下限：进度轴至少留 1 个桶，0 桶无聚合意义。 */
    const val MIN_BUCKETS: Int = 1

    /** 桶数上限：桶过细则每桶命中趋零、活跃区间与断裂段被噪声切碎；上限集中此处，分支内不散落魔法数。 */
    const val MAX_BUCKETS: Int = 64

    /** 共现峰下限：至少返回 1 名邻居，0 名无排序意义。 */
    const val MIN_TOP_PEERS: Int = 1

    /** 共现峰上限：邻居清单过长会压垮装配层卡片，与 W139 重叠上限同属「留痕不静默截断」口径。 */
    const val MAX_TOP_PEERS: Int = 16

    /** 稀疏判定阈值：总命中数少于此值（即仅单次出现）落 Sparse，不冒充成段的活跃曲线。 */
    const val SPARSE_HITS: Int = 2

    /**
     * 单章命中（不可变注入快照）。[chapterSeq] 为章序，0 起始且在全书内唯一；[count] 为该章出现次数，
     * 非负；同一章重复登记由装配路径先合并，本层不做去重外的文本扫描。
     */
    data class Occurrence(
        val chapterSeq: Int,
        val count: Int,
    )

    /**
     * 单个等宽桶的密度快照（不可变）。[index] 为桶序号 0..[bucketCount]-1；[startProgress]/[endProgress]
     * 为桶在全书进度轴上的半开区间 [start, end)，落 0..1；[hits] 为桶内命中总次数；[chapters] 为桶内
     * 出现过的章序，升序去重，供装配层回源定位。
     */
    data class Bucket(
        val index: Int,
        val startProgress: Double,
        val endProgress: Double,
        val hits: Int,
        val chapters: List<Int>,
    )

    /**
     * 活跃区间：密度超均值的连续桶段。[bucketRange] 为桶序号闭区间；[startProgress]/[endProgress] 为
     * 段在进度轴上的起止；[totalHits] 为段内命中合计。均值口径见 [Timeline.meanDensity]。
     */
    data class ActiveSpan(
        val bucketRange: IntRange,
        val startProgress: Double,
        val endProgress: Double,
        val totalHits: Int,
    )

    /**
     * 断裂段：首见桶与末见桶之间、连续无命中的空桶段。[bucketRange] 为空桶闭区间；[emptyBuckets] 为
     * 段内空桶数；[startProgress]/[endProgress] 为断落在进度轴上的位置，供装配层画沉寂带。
     */
    data class GapSegment(
        val bucketRange: IntRange,
        val startProgress: Double,
        val endProgress: Double,
        val emptyBuckets: Int,
    )

    /**
     * 回归点：叙事上「消失后回归」的单独标记。目标名物在一段空桶沉寂之后再次出现，[chapterSeq] 为回归
     * 章，[progress] 为其进度位置；[afterGapBuckets] 为回归前连续沉寂的空桶数（≥1，0 不记回归）。
     */
    data class RegressionPoint(
        val chapterSeq: Int,
        val progress: Double,
        val afterGapBuckets: Int,
    )

    /**
     * 共现峰：与目标名物在同一桶内同现最密切的邻居名物。[peer] 为邻居名物（trim 后逐字全等键）；
     * [sharedBuckets] 为双方同时有命中的桶数；[coOccurrenceHits] 为共享桶内逐桶取双方命中较小值后的
     * 合计（同桶两束命中不重复计）；[peakBucket] 为共现最密的桶序号（并列取序号靠前者）。
     */
    data class CoPeak(
        val peer: String,
        val sharedBuckets: Int,
        val coOccurrenceHits: Int,
        val peakBucket: Int,
    )

    /**
     * 名物时序快照（建成后不可变）。[name] 为 trim 后名物；[chapterCount] 为全书章数；[buckets] 按桶序
     * 升序；[firstSeenChapter]/[lastSeenChapter] 为首次 / 末次出现章序；[totalHits] 为命中合计；
     * [meanDensity] 为桶均命中（总命中 / 桶数），活跃区间以此为阈值；[activeSpans]/[gaps]/[regressions]
     * 为叙事线索三段；[coPeaks] 为共现峰排序后的邻居清单。
     */
    data class Timeline(
        val name: String,
        val chapterCount: Int,
        val bucketCount: Int,
        val buckets: List<Bucket>,
        val firstSeenChapter: Int,
        val lastSeenChapter: Int,
        val totalHits: Int,
        val meanDensity: Double,
        val activeSpans: List<ActiveSpan>,
        val gaps: List<GapSegment>,
        val regressions: List<RegressionPoint>,
        val coPeaks: List<CoPeak>,
    )

    /**
     * 四态封闭结论：成曲线 / 稀疏 / 全书未出现 / 数据不足，互斥，禁 null 兜底、禁裸抛、禁静默降级。
     * 优先级：硬伤先落 [InsufficientData]；零命中落 [Absent]；单次出现落 [Sparse]；其余成 [Traced]。
     */
    sealed interface TimelineResult {

        /** 成曲线：命中 ≥[SPARSE_HITS]，密度桶、活跃区间、断裂段、回归点、共现峰齐备。 */
        data class Traced(val timeline: Timeline) : TimelineResult

        /** 稀疏：命中不足 [SPARSE_HITS]（单次出现）；[timeline] 仍给桶分布与首末见章，[reason] 记稀疏口径。 */
        data class Sparse(val timeline: Timeline, val reason: String) : TimelineResult

        /** 全书未出现：出现清单在册但命中合计为 0；[name] 为查询名物，[reason] 记零命中口径。 */
        data class Absent(val name: String, val reason: String) : TimelineResult

        /** 数据 / 参数不足：名物空、章数非正、桶数 0 或超上限、共现上限越界、出现清单为空、章序越界、命中数为负等。 */
        data class InsufficientData(val reason: String) : TimelineResult
    }

    /**
     * 时序分布入口：校验 → 章序归并 → 等宽桶聚合 → 活跃 / 断裂 / 回归 / 共现峰 → 四态收口。
     * 纯函数：同输入两次调用结果一致；不修改入参列表。
     *
     * @param name 目标名物；trim 后为空整条拒绝
     * @param chapterCount 全书章数；须 >0，章序归一 0..1 以此为分母
     * @param occurrences 目标名物章级命中清单；空清单拒绝，章序须落 [0, chapterCount)
     * @param peers 邻居名物章级命中表，键为邻居名物；用于共现峰，可空表（无邻居时共现峰为空清单）
     * @param bucketCount 等宽桶数；须落 [MIN_BUCKETS, MAX_BUCKETS]
     * @param topPeers 共现峰返回上限；须落 [MIN_TOP_PEERS, MAX_TOP_PEERS]
     */
    fun analyze(
        name: String,
        chapterCount: Int,
        occurrences: List<Occurrence>,
        peers: Map<String, List<Occurrence>> = emptyMap(),
        bucketCount: Int = DEFAULT_BUCKET_COUNT,
        topPeers: Int = DEFAULT_TOP_PEERS,
    ): TimelineResult {
        val query = name.trim()
        if (query.isEmpty()) {
            return TimelineResult.InsufficientData("名物为空：trim 后无有效名物，无法铺时序分布")
        }
        if (chapterCount <= 0) {
            return TimelineResult.InsufficientData("章数非正：全书章数 $chapterCount，进度轴归一需要正章数")
        }
        if (bucketCount < MIN_BUCKETS || bucketCount > MAX_BUCKETS) {
            return TimelineResult.InsufficientData(
                "桶数越界：$bucketCount 不在 [$MIN_BUCKETS, $MAX_BUCKETS] 内（0 桶无聚合意义，过细则区间被噪声切碎）",
            )
        }
        if (topPeers < MIN_TOP_PEERS || topPeers > MAX_TOP_PEERS) {
            return TimelineResult.InsufficientData(
                "共现上限越界：$topPeers 不在 [$MIN_TOP_PEERS, $MAX_TOP_PEERS] 内",
            )
        }
        if (occurrences.isEmpty()) {
            return TimelineResult.InsufficientData("出现为空：目标名物无章级命中清单，无法铺时序分布")
        }

        val targetFatal = inspectOccurrences(occurrences, chapterCount, query)
        if (targetFatal != null) return targetFatal

        val merged = mergeByChapter(occurrences)
        val totalHits = merged.values.sum()
        if (totalHits <= 0) {
            return TimelineResult.Absent(query, "名物「$query」在册但各章命中合计为 0，全书未出现")
        }

        val peerFatal = inspectPeers(peers, chapterCount)
        if (peerFatal != null) return peerFatal

        val buckets = aggregateBuckets(merged, chapterCount, bucketCount)
        val firstChapter = merged.keys.minOrNull()!!
        val lastChapter = merged.keys.maxOrNull()!!
        val meanDensity = totalHits.toDouble() / bucketCount
        val activeSpans = extractActiveSpans(buckets, meanDensity)
        val gaps = extractGaps(buckets, firstChapter, lastChapter)
        val regressions = extractRegressions(merged, chapterCount, bucketCount)
        val coPeaks = rankCoPeaks(merged, peers, chapterCount, bucketCount, topPeers)

        val timeline = Timeline(
            name = query,
            chapterCount = chapterCount,
            bucketCount = bucketCount,
            buckets = buckets,
            firstSeenChapter = firstChapter,
            lastSeenChapter = lastChapter,
            totalHits = totalHits,
            meanDensity = meanDensity,
            activeSpans = activeSpans,
            gaps = gaps,
            regressions = regressions,
            coPeaks = coPeaks,
        )

        return if (totalHits < SPARSE_HITS) {
            TimelineResult.Sparse(
                timeline = timeline,
                reason = "总命中 $totalHits 少于稀疏阈值 $SPARSE_HITS（单次出现），仅给桶分布，不裁活跃曲线",
            )
        } else {
            TimelineResult.Traced(timeline)
        }
    }

    // ---- 内部实现 ----

    /** 章级命中闸：章序落 [0, chapterCount)，命中数非负；越界或负数带回中文理由，不静默裁掉。 */
    private fun inspectOccurrences(
        occurrences: List<Occurrence>,
        chapterCount: Int,
        owner: String,
    ): TimelineResult.InsufficientData? {
        occurrences.forEach { occ ->
            if (occ.chapterSeq < 0 || occ.chapterSeq >= chapterCount) {
                return TimelineResult.InsufficientData(
                    "章序越界：名物「$owner」章序 ${occ.chapterSeq} 不在 [0, $chapterCount) 内",
                )
            }
            if (occ.count < 0) {
                return TimelineResult.InsufficientData(
                    "命中数为负：名物「$owner」章 ${occ.chapterSeq} 命中 ${occ.count}，命中数不得为负",
                )
            }
        }
        return null
    }

    /** 邻居表闸：键 trim 后空名拒绝；逐邻居复用章序 / 命中数口径校验，任一越界整条拒绝。 */
    private fun inspectPeers(
        peers: Map<String, List<Occurrence>>,
        chapterCount: Int,
    ): TimelineResult.InsufficientData? {
        peers.forEach { (rawName, occs) ->
            val peer = rawName.trim()
            if (peer.isEmpty()) {
                return TimelineResult.InsufficientData("共现邻居名为空：trim 后无有效邻居名物")
            }
            val fatal = inspectOccurrences(occs, chapterCount, peer)
            if (fatal != null) return fatal
        }
        return null
    }

    /** 同章重复登记合并为章序 → 命中合计；返回有序映射（章序升序），确定性供后续聚合复用。 */
    private fun mergeByChapter(occurrences: List<Occurrence>): Map<Int, Int> {
        val merged = mutableMapOf<Int, Int>()
        occurrences.forEach { occ ->
            merged[occ.chapterSeq] = merged.getOrDefault(occ.chapterSeq, 0) + occ.count
        }
        return merged.toSortedMap()
    }

    /** 章序 → 全书进度 0..1：章序 i 落 i / chapterCount；末章进度仍小于 1，不越轴。 */
    private fun progressOf(chapterSeq: Int, chapterCount: Int): Double =
        chapterSeq.toDouble() / chapterCount

    /** 进度位置 → 桶序号；末章贴轴尾时钳到最后一桶，避免浮点把末章挤出桶集合。 */
    private fun bucketOf(progress: Double, bucketCount: Int): Int {
        val raw = (progress * bucketCount).toInt()
        return raw.coerceIn(0, bucketCount - 1)
    }

    /** 等宽桶聚合：按章序命中归入对应桶，桶内命中合计、出现章序升序去重；空桶保留（hits=0）以画沉寂带。 */
    private fun aggregateBuckets(
        merged: Map<Int, Int>,
        chapterCount: Int,
        bucketCount: Int,
    ): List<Bucket> {
        val bucketHits = IntArray(bucketCount)
        val bucketChapters = Array(bucketCount) { mutableListOf<Int>() }
        merged.forEach { (chapterSeq, count) ->
            val bucket = bucketOf(progressOf(chapterSeq, chapterCount), bucketCount)
            bucketHits[bucket] += count
            bucketChapters[bucket].add(chapterSeq)
        }
        return List(bucketCount) { index ->
            Bucket(
                index = index,
                startProgress = index.toDouble() / bucketCount,
                endProgress = (index + 1).toDouble() / bucketCount,
                hits = bucketHits[index],
                chapters = bucketChapters[index].distinct().sorted(),
            )
        }
    }

    /** 活跃区间：桶命中 > 桶均均值的连续桶段；均值为 0 时（理论上总命中 >0 不会触发）不记段，避免全段误判活跃。 */
    private fun extractActiveSpans(buckets: List<Bucket>, meanDensity: Double): List<ActiveSpan> {
        val spans = mutableListOf<ActiveSpan>()
        var start: Int? = null
        for (bucket in buckets) {
            val active = bucket.hits > meanDensity
            if (active && start == null) {
                start = bucket.index
            } else if (!active && start != null) {
                spans.add(buildSpan(buckets, start, bucket.index - 1))
                start = null
            }
        }
        if (start != null) spans.add(buildSpan(buckets, start, buckets.lastIndex))
        return spans
    }

    /** 由桶区间装配活跃段：起止进度取首末桶边界，命中合计逐桶累加。 */
    private fun buildSpan(buckets: List<Bucket>, first: Int, last: Int): ActiveSpan {
        val segment = buckets.subList(first, last + 1)
        return ActiveSpan(
            bucketRange = first..last,
            startProgress = segment.first().startProgress,
            endProgress = segment.last().endProgress,
            totalHits = segment.sumOf { it.hits },
        )
    }

    /** 断裂段：首见桶与末见桶之间连续空桶分组；轴首 / 轴尾的前置后置空桶不算叙事沉寂，不记段。 */
    private fun extractGaps(
        buckets: List<Bucket>,
        firstChapter: Int,
        lastChapter: Int,
    ): List<GapSegment> {
        val firstBucket = buckets.first { it.chapters.contains(firstChapter) }.index
        val lastBucket = buckets.first { it.chapters.contains(lastChapter) }.index
        val gaps = mutableListOf<GapSegment>()
        var start: Int? = null
        for (bucket in buckets.subList(firstBucket, lastBucket + 1)) {
            if (bucket.hits == 0) {
                if (start == null) start = bucket.index
            } else if (start != null) {
                gaps.add(buildGap(buckets, start, bucket.index - 1))
                start = null
            }
        }
        if (start != null) gaps.add(buildGap(buckets, start, lastBucket))
        return gaps
    }

    /** 由空桶区间装配断裂段：空桶数 = 末 - 首 + 1，进度取桶边界。 */
    private fun buildGap(buckets: List<Bucket>, first: Int, last: Int): GapSegment {
        val segment = buckets.subList(first, last + 1)
        return GapSegment(
            bucketRange = first..last,
            startProgress = segment.first().startProgress,
            endProgress = segment.last().endProgress,
            emptyBuckets = segment.size,
        )
    }

    /**
     * 回归点：按章序升序遍历，当前章与上一出现章之间桶序号差 ≥2（中间隔 ≥1 空桶）即记一次回归；
     * 沉寂空桶数 = 两桶序号差 - 1。首见无前章，不记回归。
     */
    private fun extractRegressions(
        merged: Map<Int, Int>,
        chapterCount: Int,
        bucketCount: Int,
    ): List<RegressionPoint> {
        val chapters = merged.keys.sorted()
        if (chapters.size < 2) return emptyList()
        val regressions = mutableListOf<RegressionPoint>()
        var prevBucket = bucketOf(progressOf(chapters.first(), chapterCount), bucketCount)
        chapters.drop(1).forEach { chapterSeq ->
            val currentBucket = bucketOf(progressOf(chapterSeq, chapterCount), bucketCount)
            val gapBuckets = currentBucket - prevBucket - 1
            if (gapBuckets >= 1) {
                regressions.add(
                    RegressionPoint(
                        chapterSeq = chapterSeq,
                        progress = progressOf(chapterSeq, chapterCount),
                        afterGapBuckets = gapBuckets,
                    ),
                )
            }
            prevBucket = currentBucket
        }
        return regressions
    }

    /**
     * 共现峰排序：逐邻居算共享桶数与逐桶 min 命中合计；排序键共享桶数降序 → 共现命中降序 → 邻居名升序，
     * 取前 [topPeers]；并列取确定性次序，不依赖哈希迭代序。
     */
    private fun rankCoPeaks(
        target: Map<Int, Int>,
        peers: Map<String, List<Occurrence>>,
        chapterCount: Int,
        bucketCount: Int,
        topPeers: Int,
    ): List<CoPeak> {
        val targetBucket = bucketHitsOf(target, chapterCount, bucketCount)
        val peaks = peers.map { (rawName, occs) ->
            val peer = rawName.trim()
            val peerBucket = bucketHitsOf(mergeByChapter(occs), chapterCount, bucketCount)
            var shared = 0
            var coHits = 0
            var peakBucket = -1
            var peakCo = -1
            for (b in 0 until bucketCount) {
                if (targetBucket[b] > 0 && peerBucket[b] > 0) {
                    shared += 1
                    val co = minOf(targetBucket[b], peerBucket[b])
                    coHits += co
                    if (co > peakCo) {
                        peakCo = co
                        peakBucket = b
                    }
                }
            }
            CoPeak(peer = peer, sharedBuckets = shared, coOccurrenceHits = coHits, peakBucket = peakBucket)
        }.filter { it.sharedBuckets > 0 }
            .sortedWith(
                compareByDescending<CoPeak> { it.sharedBuckets }
                    .thenByDescending { it.coOccurrenceHits }
                    .thenBy { it.peer },
            )
        return peaks.take(topPeers)
    }

    /** 章序命中表 → 桶命中数组；供目标与邻居两条路径复用，口径与 [aggregateBuckets] 一致。 */
    private fun bucketHitsOf(
        merged: Map<Int, Int>,
        chapterCount: Int,
        bucketCount: Int,
    ): IntArray {
        val array = IntArray(bucketCount)
        merged.forEach { (chapterSeq, count) ->
            val bucket = bucketOf(progressOf(chapterSeq, chapterCount), bucketCount)
            array[bucket] += count
        }
        return array
    }
}
