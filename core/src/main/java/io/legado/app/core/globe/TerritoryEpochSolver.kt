package io.legado.app.core.globe

import io.legado.app.core.layers.ArbiterLod
import io.legado.app.core.layers.DegradationStep
import io.legado.app.core.layers.TerritoryFaction

// 三档不透明度字面量单一来源：主件常量与枚举档位同引此处分母，避免两处漂移。
private const val PRIMARY_OPACITY: Double = 0.12
private const val SECONDARY_OPACITY: Double = 0.10
private const val TERTIARY_OPACITY: Double = 0.08

/**
 * 地球引擎柱补强件 · 势力面与疆域更迭演算（纯 JVM 纯函数，零平台依赖，不联网、不读时钟、
 * 不取随机、不绑图形库）。
 *
 * 归属理由：沙盘上势力面按年代分层，用户拖时间轴时疆域要随年代变化，不是一张静态底图。
 * 本件只解算「某年代该显示哪些势力面、各落哪一档不透明度与描边层级、跨年怎么过渡」；
 * 不画面、不做纹理、不排标签、不裁决图层栈叠放与 draw call 预算。
 *
 * 规格锚点：
 *  - 势力三档不透明度 0.12 / 0.10 / 0.08：切片-20:64（己方暖金 0.12、敌方灰青 0.10、
 *    盟友铜色 0.08）；切片-06:10–12 同口径。
 *  - 按 year ∈ [from, to] 过滤势力面：切片-05:66「显示势力 = 按 year ∈ [from,to] 过滤后
 *    画半透明面和边线」；多边形补起 / 止年份：切片-06:109。
 *  - 势力多边形同时渲染上限 ≤12：切片-06:84。
 *  - 并立政权同年横向对照：切片-02:23、切片-06:112「同年多政权横向对照」。
 *
 * 〔切片未给项 · 兜底口径，理由集中此处〕
 *  - 端点归属：区间按闭区间 [startYear, endYear] 收首尾端点；切片未给端点口径，取历史地图
 *    通行含首尾口径，避免边界年份两块互相推让或同时消失。
 *  - 公元前混排：年份一律用原生 Int 数值比较，负数 = 公元前；不做字符串排序，杜绝
 *    「-722」排在「-453」之后之类的字典序错乱。
 *  - 缺起止年份：单侧缺失按开区间处理（缺始 = 自远古起，缺止 = 至当代止）；双侧缺失或
 *    区间倒置（始 > 止）判「年代未知」，不静默消失：保留进低档 0.08 显示并挂
 *    [ActiveFace.epochUnknown] 标记，交视觉侧挂「年代未知」注记。
 *  - 全区间外兜底：取距离最近的已知区间；距离并列取更早区间（对齐
 *    [io.legado.app.core.campaign.EraTimelineContract] 最近已知年「并列取更早」口径）；
 *    无任何已知区间时出空面，不崩屏、不留空白态之外的伪结论。
 *  - 并立层档分配：主视角势力保档；并立场景下非主视角块若基础档与主视角同桶，向下降一档
 *    （0.12 → 0.10 → 0.08），避免同年多块同档叠成一团。
 *  - LOD 可见上限：切片只给 ≤12 总口径（切片-06:84），LOD0/1/2 逐级收窄为兜底估值，
 *    交 B 段真机复核；超出上限的块不静默丢弃，留痕进 [EpochDecision.suppressed]。
 *
 * 〔纯度闸〕core 零 `android.*` / `io.legado.app.ui.*` import（check-core-purity.py）；
 * 纯函数 + 不可变数据，同输入两次求值逐位相同。
 */
object TerritoryEpochSolver {

    /** 主视角档不透明度：己方暖金，切片-20:64。 */
    const val OPACITY_PRIMARY: Double = PRIMARY_OPACITY

    /** 次档不透明度：敌方灰青，切片-20:64。 */
    const val OPACITY_SECONDARY: Double = SECONDARY_OPACITY

    /** 低档不透明度：盟友铜色 / 郡州 / 割据 / 年代未知，切片-20:64。 */
    const val OPACITY_TERTIARY: Double = TERTIARY_OPACITY

    /** 战场近距（LOD3）同时渲染势力面上限：切片-06:84 ≤12。 */
    const val MAX_FACES_LOD3: Int = 12

    /** 远距（LOD0）可见面上限（兜底）：切片未给分档上限，远距视野收窄到 6，交真机复核。 */
    const val MAX_FACES_LOD0_FALLBACK: Int = 6

    /** 中远距（LOD1）可见面上限（兜底）：线性内插取 8。 */
    const val MAX_FACES_LOD1_FALLBACK: Int = 8

    /** 近距（LOD2）可见面上限（兜底）：线性内插取 10。 */
    const val MAX_FACES_LOD2_FALLBACK: Int = 10

    /**
     * 主入口：势力区块清单 + 查询年代 + LOD / 降级档 / 可见层集 / 并立标志 + 上一代快照
     * → 密封结论。输入列表不就地修改；任何边界都返回 [EpochDecision]，恒非 null。
     */
    fun solve(query: EpochQuery, blocks: List<TerritoryBlock>): EpochDecision {
        val invalid = validate(blocks)
        if (invalid != null) {
            return EpochDecision(
                year = query.year,
                faces = emptyList(),
                suppressed = emptyList(),
                transition = resolveTransition(emptyList(), query.priorSnapshot),
                degraded = false,
                fallbackYear = null,
                verdict = EpochVerdict.InsufficientData(invalid),
            )
        }
        if (blocks.isEmpty()) {
            return EpochDecision(
                year = query.year,
                faces = emptyList(),
                suppressed = emptyList(),
                transition = resolveTransition(emptyList(), query.priorSnapshot),
                degraded = false,
                fallbackYear = null,
                verdict = EpochVerdict.EmptyFaces,
            )
        }

        val unknownBlocks = blocks.filter { isEpochUnknown(it) }
        val knownBlocks = blocks.filterNot { isEpochUnknown(it) }
        val direct = knownBlocks.filter { containsYear(it, query.year) }

        var degraded = false
        var fallbackYear: Int? = null
        var nearestId: String? = null
        val activeKnown: List<TerritoryBlock> = if (direct.isNotEmpty()) {
            direct
        } else if (knownBlocks.isNotEmpty()) {
            val nearest = nearestBlock(query.year, knownBlocks)
            degraded = true
            nearestId = nearest.id
            fallbackYear = nearestEndpointYear(query.year, nearest)
            listOf(nearest)
        } else {
            emptyList()
        }

        val candidates = activeKnown + unknownBlocks
        val visible = filterVisible(candidates, query.visibleTiers)
        val drafted = visible.kept.map { draftFace(it, query, epochUnknown = isEpochUnknown(it)) }

        val ordered = drafted.sortedWith(faceOrder)
        val cap = facesCap(query.lod, query.degradation)
        val kept = ordered.take(cap)
        val suppressedCap = ordered.drop(cap).map {
            SuppressedFace(it.id, it.name, "LOD 档位可见上限 $cap，按定序后置剔除")
        }
        val suppressed = visible.dropped + suppressedCap

        val faces = kept.map { it.toFace() }
        val transition = resolveTransition(faces, query.priorSnapshot)

        val verdict = when {
            activeKnown.isEmpty() && unknownBlocks.isEmpty() -> EpochVerdict.EmptyFaces
            degraded -> EpochVerdict.FallbackNearest(fallbackYear!!, nearestId!!)
            else -> EpochVerdict.Normal
        }

        return EpochDecision(
            year = query.year,
            faces = faces,
            suppressed = suppressed,
            transition = transition,
            degraded = degraded,
            fallbackYear = fallbackYear,
            verdict = verdict,
        )
    }

    // ─────────────────────────── 校验 ───────────────────────────

    /** 入口闸门：空 id / 重复 id 属数据硬伤，整体拒入，不跳过单条。返回 null 表示通过。 */
    private fun validate(blocks: List<TerritoryBlock>): String? {
        blocks.forEach { b ->
            if (b.id.isBlank()) return "势力块标识为空：须给非空 id"
        }
        val ids = blocks.map { it.id }
        if (ids.size != ids.distinct().size) return "势力块 id 重复：定序与过渡配对要求 id 唯一"
        return null
    }

    // ─────────────────────────── 区间归属 ───────────────────────────

    /**
     * 年代未知判定：缺起始 / 缺结束 / 区间倒置（始 > 止）。
     * 未知块不静默消失，进低档显示并挂标记；详见文件头兜底口径。
     */
    private fun isEpochUnknown(b: TerritoryBlock): Boolean {
        // 单侧缺失按开区间处理（自远古起 / 至当代止）；双侧缺失或区间倒置才判年代未知。
        val s = b.startYear
        val e = b.endYear
        if (s == null && e == null) return true
        if (s != null && e != null && s > e) return true
        return false
    }

    /** 闭区间归属：[startYear, endYear] 含首尾端点；开区间侧缺省视为不限。未知块不走本判定。 */
    private fun containsYear(b: TerritoryBlock, year: Int): Boolean {
        val s = b.startYear
        val e = b.endYear
        if (s != null && year < s) return false
        if (e != null && year > e) return false
        return true
    }

    /** 年份到区间的距离：区间内为 0；早于始点取始点差，晚于终点取终点差；开区间侧不计距离。 */
    private fun distanceToInterval(year: Int, start: Int?, end: Int?): Int = when {
        start != null && year < start -> start - year
        end != null && year > end -> year - end
        else -> 0
    }

    /** 最近区间：距离升序，并列取更早起始年，再平手取 id 字典序；定序唯一可判。 */
    private fun nearestBlock(year: Int, known: List<TerritoryBlock>): TerritoryBlock {
        return known.sortedWith(
            compareBy<TerritoryBlock> {
                distanceToInterval(year, it.startYear, it.endYear)
            }.thenBy { it.startYear ?: Int.MIN_VALUE }
                .thenBy { it.id },
        ).first()
    }

    /** 兜底落点年份：早于区间取起始年，晚于区间取结束年；区间内不取兜底。 */
    private fun nearestEndpointYear(year: Int, block: TerritoryBlock): Int {
        val s = block.startYear
        val e = block.endYear
        return when {
            s != null && year < s -> s
            e != null -> e
            else -> year
        }
    }

    // ─────────────────────────── 可见层集与档位 ───────────────────────────

    /** 可见层集过滤：null = 全可见；空集 = 全剔除。剔除块留痕，不静默丢弃。 */
    private fun filterVisible(
        blocks: List<TerritoryBlock>,
        visibleTiers: Set<RankTier>?,
    ): VisibleSplit {
        if (visibleTiers == null) return VisibleSplit(blocks, emptyList())
        val kept = blocks.filter { it.tier in visibleTiers }
        val dropped = blocks.filterNot { it.tier in visibleTiers }.map {
            SuppressedFace(it.id, it.name, "可见层集未开放 ${it.tier.title} 档")
        }
        return VisibleSplit(kept, dropped)
    }

    /** 基础不透明度档：阵营优先取切片三档；中立历史政权按层级兜底。 */
    private fun baseTier(b: TerritoryBlock): OpacityTier = when (b.faction) {
        TerritoryFaction.OWN -> OpacityTier.PRIMARY
        TerritoryFaction.ENEMY -> OpacityTier.SECONDARY
        TerritoryFaction.ALLY -> OpacityTier.TERTIARY
        null -> when (b.tier) {
            RankTier.EMPIRE -> OpacityTier.PRIMARY
            RankTier.KINGDOM -> OpacityTier.SECONDARY
            RankTier.COMMANDERY, RankTier.WARLORD -> OpacityTier.TERTIARY
        }
    }

    /** 并立降档：非主视角块基础档与主视角同桶时降一档，避免同年多块同档叠压。 */
    private fun notchDown(tier: OpacityTier): OpacityTier = when (tier) {
        OpacityTier.PRIMARY -> OpacityTier.SECONDARY
        OpacityTier.SECONDARY, OpacityTier.TERTIARY -> OpacityTier.TERTIARY
    }

    /** 主视角判定：显式主视角政权 id 优先；未给 id 时退到己方阵营。 */
    private fun isPrimary(b: TerritoryBlock, query: EpochQuery): Boolean = when {
        query.primaryRegimeId != null -> b.regimeId == query.primaryRegimeId
        else -> b.faction == TerritoryFaction.OWN
    }

    /** 单块草稿装配：年代未知强制低档；并立非主视角降档。 */
    private fun draftFace(b: TerritoryBlock, query: EpochQuery, epochUnknown: Boolean): FaceDraft {
        val primary = isPrimary(b, query)
        var tier = baseTier(b)
        if (epochUnknown) tier = OpacityTier.TERTIARY
        if (query.coeval && !primary && tier == OpacityTier.PRIMARY) tier = notchDown(tier)
        return FaceDraft(
            id = b.id,
            name = b.name,
            regimeId = b.regimeId,
            tier = b.tier,
            opacityTier = tier,
            faction = b.faction,
            isPrimary = primary,
            epochUnknown = epochUnknown,
            startYear = b.startYear,
        )
    }

    /** 定序：主视角优先 → 层级权重高者在前 → 起始年早者在前（缺始排最前）→ id 字典序。 */
    private val faceOrder: Comparator<FaceDraft> = compareByDescending<FaceDraft> { it.isPrimary }
        .thenByDescending { it.tier.weight }
        .thenBy { it.startYear ?: Int.MIN_VALUE }
        .thenBy { it.id }

    /**
     * LOD 可见面上限：LOD3 钉切片 ≤12；其余档兜底内插。
     * 降级步本件不据此砍势力面——砍层与 draw call 预算归 [PlanetLayerStackArbiter]，
     * [degradation] 仅随入参留痕，供 B 段接线核对当前阶梯位置。
     */
    private fun facesCap(lod: ArbiterLod, degradation: List<DegradationStep>): Int = when (lod) {
        ArbiterLod.LOD0 -> MAX_FACES_LOD0_FALLBACK
        ArbiterLod.LOD1 -> MAX_FACES_LOD1_FALLBACK
        ArbiterLod.LOD2 -> MAX_FACES_LOD2_FALLBACK
        ArbiterLod.LOD3 -> MAX_FACES_LOD3
    }

    // ─────────────────────────── 更迭过渡 ───────────────────────────

    /**
     * 跨年代过渡配对：同 id 同政权 = 同源延续不闪断；同 id 异政权 = 同块换色；
     * 上代有本代无 = 旧块淡出；本代新现 = 新块淡入。链接按 id 字典序定序，结论唯一。
     */
    private fun resolveTransition(
        current: List<ActiveFace>,
        prior: PriorEpochSnapshot?,
    ): EpochTransition {
        if (prior == null) return EpochTransition.NoPriorEpoch
        val priorById = prior.blocks.associateBy { it.id }
        val currentById = current.associateBy { it.id }

        val links = mutableListOf<TransitionLink>()
        var recolor = 0
        var fadedOut = 0
        var fadedIn = 0
        var continued = 0

        for ((id, cur) in currentById) {
            val old = priorById[id]
            if (old == null) {
                fadedIn += 1
                links += TransitionLink(
                    blockId = id,
                    kind = TransitionKind.FADE_IN,
                    priorRegimeId = null,
                    currentRegimeId = cur.regimeId,
                )
            } else if (old.regimeId == cur.regimeId) {
                continued += 1
                links += TransitionLink(
                    blockId = id,
                    kind = TransitionKind.CONTINUATION,
                    priorRegimeId = old.regimeId,
                    currentRegimeId = cur.regimeId,
                )
            } else {
                recolor += 1
                links += TransitionLink(
                    blockId = id,
                    kind = TransitionKind.RECOLOR,
                    priorRegimeId = old.regimeId,
                    currentRegimeId = cur.regimeId,
                )
            }
        }
        for ((id, old) in priorById) {
            if (id !in currentById) {
                fadedOut += 1
                links += TransitionLink(
                    blockId = id,
                    kind = TransitionKind.FADE_OUT,
                    priorRegimeId = old.regimeId,
                    currentRegimeId = null,
                )
            }
        }
        links.sortBy { it.blockId }

        val scheme = when {
            fadedOut > 0 || fadedIn > 0 -> TransitionScheme.FADE_CROSS
            recolor > 0 -> TransitionScheme.RECOLOR_IN_PLACE
            continued > 0 -> TransitionScheme.CONTINUOUS_SUCCESSION
            else -> TransitionScheme.UNCHANGED
        }
        return EpochTransition.Resolved(links = links, scheme = scheme)
    }
}

// ─────────────────────────── 输入数据 ───────────────────────────

/** 政权层级；[strokeLevel] 为描边层级，权重高者描边更重。 */
enum class RankTier(val weight: Int, val strokeLevel: Int, val title: String) {
    /** 帝国：最高层级，描边三级。 */
    EMPIRE(3, 3, "帝国"),

    /** 王国：描边二级。 */
    KINGDOM(2, 2, "王国"),

    /** 郡州：描边一级。 */
    COMMANDERY(1, 1, "郡州"),

    /** 割据：最低层级，描边零级。 */
    WARLORD(0, 0, "割据"),
}

/**
 * 势力区块输入（不可变快照）。
 *
 * @param id 块标识；局内唯一，定序与过渡配对按它对齐
 * @param name 注记文案，不参与比对
 * @param regimeId 政权 id；同源延续判定按它比对
 * @param tier 政权层级，决定描边层级与中立兜底档
 * @param startYear 起始年（含）；null = 缺起始按开区间自远古起；负数 = 公元前
 * @param endYear 结束年（含）；null = 缺结束按开区间至当代止；负数 = 公元前
 * @param faction 阵营；null = 中立历史政权，按层级兜底取档
 */
data class TerritoryBlock(
    val id: String,
    val name: String,
    val regimeId: String,
    val tier: RankTier,
    val startYear: Int?,
    val endYear: Int?,
    val faction: TerritoryFaction? = null,
)

/** 上一代快照里的块引用（不可变）；供更迭过渡配对，只带对齐所需字段。 */
data class PriorEpochRef(
    val id: String,
    val regimeId: String,
    val faction: TerritoryFaction?,
    val tier: RankTier,
)

/** 上一代年代结论快照；null = 首帧，无过渡可比。 */
data class PriorEpochSnapshot(val blocks: List<PriorEpochRef>)

/**
 * 年代查询输入（不可变快照）。
 *
 * @param year 查询年代；负数 = 公元前，原生 Int 数值比较
 * @param lod 当前 LOD 档；决定可见面上限兜底
 * @param degradation 已落降级步清单；本件只消费，砍层归层栈裁决
 * @param visibleTiers 开放可见的层级集；null = 全可见，空集 = 全剔除
 * @param coeval 是否并立政权场景；true 时非主视角同档块向下降一档
 * @param primaryRegimeId 主视角政权 id；null = 退到己方阵营判定主视角
 * @param priorSnapshot 上一代结论；null = 首帧
 */
data class EpochQuery(
    val year: Int,
    val lod: ArbiterLod,
    val degradation: List<DegradationStep>,
    val visibleTiers: Set<RankTier>?,
    val coeval: Boolean,
    val primaryRegimeId: String?,
    val priorSnapshot: PriorEpochSnapshot?,
)

// ─────────────────────────── 输出数据 ───────────────────────────

/** 不透明度档；[value] 取切片-20:64 三档常量。 */
enum class OpacityTier(val value: Double) {
    /** 主视角 / 帝国档：0.12。 */
    PRIMARY(PRIMARY_OPACITY),

    /** 次档 / 王国档：0.10。 */
    SECONDARY(SECONDARY_OPACITY),

    /** 低档 / 郡州割据 / 年代未知：0.08。 */
    TERTIARY(TERTIARY_OPACITY),
}

/** 单势力面结论（不可变）。 */
data class ActiveFace(
    val id: String,
    val name: String,
    val regimeId: String,
    val tier: RankTier,
    /** 描边层级：[RankTier.strokeLevel]。 */
    val strokeLevel: Int,
    val opacityTier: OpacityTier,
    /** 生效不透明度；闭区间 [0.08, 0.12]。 */
    val opacity: Double,
    val faction: TerritoryFaction?,
    /** 是否为主视角势力。 */
    val isPrimaryView: Boolean,
    /** 年代未知标记：缺起止 / 区间倒置，按低档显示并挂「年代未知」注记。 */
    val epochUnknown: Boolean,
)

/** 被剔除块留痕（不可变）；不静默丢弃，reason 说明剔除分支。 */
data class SuppressedFace(val id: String, val name: String, val reason: String)

/** 更迭链接类别：延续 / 换色 / 淡出 / 淡入。 */
enum class TransitionKind {
    /** 同源政权延续：同 id 同政权，不闪断。 */
    CONTINUATION,

    /** 同块换色：同 id 异政权，原地换色不淡入淡出。 */
    RECOLOR,

    /** 旧块淡出：上代有、本代无。 */
    FADE_OUT,

    /** 新块淡入：本代新现。 */
    FADE_IN,
}

/** 一次更迭的总体方案；与链接类别对应，互斥收口。首帧无上代快照走 [EpochTransition.NoPriorEpoch]，不进本枚举。 */
enum class TransitionScheme {
    /** 两代集合与政权完全一致，无可见变化。 */
    UNCHANGED,

    /** 同源政权延续，不闪断。 */
    CONTINUOUS_SUCCESSION,

    /** 同块原地换色，无淡出淡入。 */
    RECOLOR_IN_PLACE,

    /** 旧块淡出 + 新块淡入，跨政权更迭。 */
    FADE_CROSS,
}

/** 单条更迭配对（不可变）。 */
data class TransitionLink(
    val blockId: String,
    val kind: TransitionKind,
    val priorRegimeId: String?,
    val currentRegimeId: String?,
)

/** 更迭过渡结论（sealed 两态）。 */
sealed interface EpochTransition {

    /** 首帧无上代快照：不发过渡方案。 */
    data object NoPriorEpoch : EpochTransition

    /** 已配对：[links] 逐条记录出入与换色，[scheme] 为总体方案。 */
    data class Resolved(val links: List<TransitionLink>, val scheme: TransitionScheme) : EpochTransition
}

/** 裁决结论封闭族：正常 / 最近区间兜底 / 空面 / 数据不足。 */
sealed interface EpochVerdict {

    /** 当年直接命中已知区间，未走兜底。 */
    data object Normal : EpochVerdict

    /** 当年落在所有已知区间之外：取最近区间兜底，[fallbackYear] 为兜底落点年。 */
    data class FallbackNearest(val fallbackYear: Int, val nearestBlockId: String) : EpochVerdict

    /** 无任何可成面的块：出空面，视觉侧渲染基线地形层。 */
    data object EmptyFaces : EpochVerdict

    /** 数据硬伤：id 为空 / 重复等，未产出有效面。 */
    data class InsufficientData(val reason: String) : EpochVerdict
}

/** 一次年代演算的完整结论（不可变）。 */
data class EpochDecision(
    val year: Int,
    val faces: List<ActiveFace>,
    val suppressed: List<SuppressedFace>,
    val transition: EpochTransition,
    /** true = 当年无直接数据，命中 [fallbackYear] 最近区间兜底。 */
    val degraded: Boolean,
    val fallbackYear: Int?,
    val verdict: EpochVerdict,
)

// ─────────────────────────── 内部草稿 ───────────────────────────

/** 装配期草稿：定序与过滤用，不出内核；[toFace] 收口为不可变 [ActiveFace]。 */
private data class FaceDraft(
    val id: String,
    val name: String,
    val regimeId: String,
    val tier: RankTier,
    val opacityTier: OpacityTier,
    val faction: TerritoryFaction?,
    val isPrimary: Boolean,
    val epochUnknown: Boolean,
    val startYear: Int?,
) {
    fun toFace(): ActiveFace = ActiveFace(
        id = id,
        name = name,
        regimeId = regimeId,
        tier = tier,
        strokeLevel = tier.strokeLevel,
        opacityTier = opacityTier,
        opacity = opacityTier.value,
        faction = faction,
        isPrimaryView = isPrimary,
        epochUnknown = epochUnknown,
    )
}

/** 可见层集过滤的成对结果：保留块 + 剔除留痕。 */
private data class VisibleSplit(
    val kept: List<TerritoryBlock>,
    val dropped: List<SuppressedFace>,
)
