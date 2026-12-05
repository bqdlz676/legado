package io.legado.app.core.globe

import kotlin.math.abs
import kotlin.math.hypot

/**
 * 地球引擎 · 星球拾取与选中态统一裁决（纯 JVM 纯函数，零平台依赖）。
 *
 * 归属理由：切片-20《3D沙盘与地球仪合并》规定地球仪与沙盘是同一颗球（:3），国家面、
 * 城池光柱、地名光针、人物锚点、星点、行军路线段叠在同一球面；既有拾取件
 * [GlobePickContract] 只管屏幕半径内最近 / 最亮的单层近邻消歧，缺一处「点击 → 命中
 * （含深度、遮挡、层隐藏、重叠优先规则）→ 统一选中态（一主选 + 从属高亮、切换口径、
 * 视觉载荷）」的总裁决。本件补这一层：只判命中与选中，不画像素、不做动画曲线、不重算
 * 投影与层序。
 *
 * 规格锚点（切片-20，逐字回源）：
 *  - 城池光柱三级：都城 12 单位金柱 / 郡邑 6 单位铜柱 / 关隘脉冲金点（:67）；
 *  - 世界地名光针沿法线穿出 4 单位 + 顶圆点（:68）；标签合并一张 atlas（:69）；
 *  - 点光针 / 标签 → 悬浮竹简信息卡（:96）；点城池光柱 → 金色虚线旋转圆环 + 半屏
 *    Sheet 详情（:97）；
 *  - 势力面三档不透明度 0.12 / 0.10 / 0.08（:64，不透明度合成归图层栈裁决件，本件
 *    只消费层角色，不复算）；LOD0 ≤10 / LOD3 ≤18 draw call（:110–111，预算归图层栈
 *    裁决件，本件不预算）。
 *
 * 边界口径（对齐写码期必读：边界进类型，禁 `null` 兜底、禁静默降级、禁空白态）：
 *  - 触点 / 相机方向非有限值、方向零向量 → [PickVerdict.Unacceptable]；距离比非正 →
 *    [PickVerdict.InsufficientData]；全程不抛异常穿透、sealed 结论恒非 null；
 *  - 极区（|lat| ≥ [POLAR_LAT_DEG]）、背面（方向点积相机方向 ≤ -eps）、贴边（触点落
 *    球缘带）三种退化各有 sealed 兜底分支，仍回带最近候选留痕，不返回空；
 *  - 选中层受保护：本件只做断言留痕（[PickDecision.selectionLayerProtected]），选中层
 *    不被任何降级阶梯剔除的硬约束由 `PlanetLayerStackArbiter` 执行，本件不替它砍层。
 *
 * 依赖边界：投影 / 经纬 ↔ 单位向量复用 [GlobeProjection]；平面 ↔ 球面双向往返复用
 * [GlobeSandboxScaleBridge]；寻路与结算模式归 `CampaignModeArbiter`；层序与 draw call
 * 预算归 `PlanetLayerStackArbiter`。本件不引入 Android / Compose / 网络 / 时钟 / 随机源。
 */

/** 候选要素五类（派单口径：国家面 / 城市点 / 人物锚点 / 星点 / 路线段）。 */
enum class PickFeatureKind {
    /** 国家 / 势力面（贴球面半透明多边形，切片-20:63–64）。 */
    COUNTRY_FACE,

    /** 城池点（三级光柱挂点，切片-20:67）。 */
    CITY_POINT,

    /** 人物锚点（推演人物在球面上的挂靠点，复用光针 / 标签承载）。 */
    PERSON_ANCHOR,

    /** 星点（星空层天体挂点，切片-20:16、切片-26 口径）。 */
    STAR_POINT,

    /** 行军路线段（大圆弧 / 沙盘锋芒段，切片-20:78–81）。 */
    ROUTE_SEGMENT,
}

/** 光柱 / 光针档位；高度单位对齐切片-20:67–68。 */
enum class PillarTier {
    /** 都城金柱 12 单位（:67）。 */
    CAPITAL,

    /** 郡邑铜柱 6 单位（:67）。 */
    COMMANDERY,

    /** 关隘脉冲金点（:67）：无柱高，仅脉冲点标记。 */
    PASS,

    /** 世界地名光针 4 单位 + 顶圆点（:68）。 */
    NEEDLE,

    /** 面 / 路线 / 星点等无光柱光针要素。 */
    NONE,
}

/**
 * 选中层角色。层序唯一事实源在 `PlanetLayerStackArbiter.PlanetLayerId.zOrder`；本件按
 * 消费到的角色镜像 zOrder，禁止在本件另立叠放次序。两侧条目须保持一一对应，改层序先
 * 改图层栈裁决件。
 */
enum class PickLayerRole(val zOrder: Int) {
    /** 地表底图（层序 0）。 */
    BASE_MAP(0),

    /** 河流（层序 4，可被遮挡）。 */
    RIVER(4),

    /** 势力面（层序 5）。 */
    TERRITORY(5),

    /** 城池光柱（层序 7，SCREEN 发光）。 */
    CITY_PILLAR(7),

    /** 地名光针（层序 8，SCREEN 发光）。 */
    PLACE_NEEDLE(8),

    /** 标签 atlas（层序 9，单纹理 Billboard）。 */
    LABEL_ATLAS(9),

    /** 行军路线（层序 10）。 */
    MARCH_ROUTE(10),

    /** 星空与大气壳层（层序 11）。 */
    SKY_ATMOSPHERE(11),
}

/** LOD 档镜像 `ArbiterLod`（LOD0–LOD3）；档位几何细分与 morph 归 `GlobeLodPolicy` / 图层栈裁决件。 */
enum class PickLod { LOD0, LOD1, LOD2, LOD3 }

/** 选中切换口径：同要素保持 / 旧选中降级对比态 / 新选顶旧 / 命中空白清空。 */
enum class SelectionTransition {
    /** 同一要素再次命中：选中态保持，从属高亮并入。 */
    RETAIN_SAME,

    /** 同层要素替换：旧选中降级为新旧对比态，列入从属高亮。 */
    COMPARE_DEMOTE,

    /** 跨层要素替换：旧选中直接清空，新要素升主选中。 */
    PROMOTE_NEW,

    /** 命中空白面：旧选中直接清空，不保留对比态。 */
    CLEAR_TO_BLANK,
}

/** 重叠决胜键：并列时按「屏幕距离 → 深度 → 层序 → 要素类优先级 → 输入序」逐键比较，记录首键。 */
enum class OverlapRule {
    /** 屏幕归一化距离最近者胜。 */
    NEAREST_SCREEN,

    /** 距离并列：深度更靠前（depth 更小）者胜。 */
    FRONT_DEPTH,

    /** 前两键并列：层序更靠上（zOrder 更大）者胜。 */
    TOPMOST_LAYER,

    /** 层序并列：要素类优先级（点 > 路线 > 面）者胜。 */
    KIND_PRECEDENCE,

    /** 前四键全并列：输入列表先出现者胜。 */
    INPUT_ORDER,

    /** 半径内仅此一个候选，未发生并列决胜。 */
    NONE_SINGLE,
}

/** 裁决结论封闭族：正常 / 极区兜底 / 背面兜底 / 贴边兜底 / 空白面 / 数据不足 / 不可受理。 */
sealed interface PickVerdict {

    /** 基线命中：半径内命中，非退化分支。 */
    data object Resolved : PickVerdict

    /** 极区兜底：命中或兜底要素落在 |lat| ≥ 85°，按极区近邻口径落选。 */
    data object DegradedPolar : PickVerdict

    /** 背面兜底：候选全在背对相机半球，只留背面留痕，不凭空选中。 */
    data object DegradedBackside : PickVerdict

    /** 贴边兜底：触点落在球缘带，按放宽后的缘带近邻口径落选。 */
    data object DegradedRim : PickVerdict

    /** 空白面：半径内无命中，放宽半径后仍无邻近候选。 */
    data object BlankFace : PickVerdict

    /** 数据不足：距离比等必需输入非法或缺口径。 */
    data class InsufficientData(val reason: String) : PickVerdict

    /** 不可受理：触点 / 相机方向非有限值或零向量，不静默夹取。 */
    data class Unacceptable(val reason: String) : PickVerdict
}

/** 相机状态（单位方向即可；弹簧积分、惯性衰减、帧时钟归输入层 / 场景层，本件不持有）。 */
data class PickCamera(
    /** 从球心指向相机的单位方向；点在正面半球要求 direction · viewDir > -eps。 */
    val viewDir: GlobeVec3,
    /** 相机到球心距离 / 球半径；必须为有限正值。 */
    val distanceRatio: Double,
)

/**
 * 拾取候选要素（不可变纯数据）。
 *
 * @param id 稳定主键；局内不得重复
 * @param kind 要素五类
 * @param layer 归属层角色；层隐藏判定以此与可见层集合比对
 * @param label 显示名
 * @param nx 归一化屏幕 x ∈ [0,1]，屏幕 y 向下
 * @param ny 归一化屏幕 y ∈ [0,1]
 * @param direction 球面单位方向（背面 / 极区判定用）
 * @param depth 深度：越小越靠前；由上层投影链给定，本件不复算
 * @param atlasIndex 标签在单张 atlas 纹理上的索引（切片-20:69）
 * @param pillarTier 光柱 / 光针档位
 * @param hiddenBy 非 null 表示被该层挡住；层整体关闭时由裁决件回填 [layer]
 * @param hintWhenHidden 被层挡住时是否向用户提示（派单：要给「是否提示」）
 */
data class PickCandidate(
    val id: String,
    val kind: PickFeatureKind,
    val layer: PickLayerRole,
    val label: String,
    val nx: Double,
    val ny: Double,
    val direction: GlobeVec3,
    val depth: Double,
    val atlasIndex: Int,
    val pillarTier: PillarTier,
    val hiddenBy: PickLayerRole? = null,
    val hintWhenHidden: Boolean = true,
)

/** 命中条目（排序后的一行；距离 / 深度 / 遮挡判定随条目回带）。 */
data class HitEntry(
    val candidate: PickCandidate,
    val screenDistance: Double,
    val depth: Double,
    /** 是否被遮挡（背面半球 / 层隐藏）；半径内命中条目恒为 false。 */
    val occluded: Boolean,
    /** 遮挡说明；无遮挡为 null。 */
    val occlusionNote: String?,
    /** 重叠排序名次，0 起。 */
    val rank: Int,
)

/** 被层隐藏的要素留痕：被哪一层挡住、是否提示。 */
data class HiddenEntry(
    val candidate: PickCandidate,
    val blockingLayer: PickLayerRole,
    val hint: Boolean,
)

/** 选中态快照（不可变）：同一时刻一个主选中 + 若干从属高亮。 */
data class SelectionSnapshot(
    val primaryId: String,
    val primaryKind: PickFeatureKind,
    val primaryLayer: PickLayerRole,
    val subordinates: List<String>,
)

/**
 * 选中态视觉载荷（只回档位 / 长度 / 索引 / 卡片口径，不产颜色、材质、动画曲线）。
 *
 * @param pillarTier 光柱档位
 * @param pillarHeightUnits 柱高单位；关隘脉冲点为 0.0，光针档取 [PickAndSelectionArbiter.NEEDLE_LENGTH_UNITS]
 * @param needleLengthUnits 光针沿法线穿出长度；非光针档为 0.0
 * @param atlasIndex 标签 atlas 索引
 * @param ringDashed 城池光柱选中：金色虚线旋转圆环（切片-20:97）
 * @param sheetDetail 城池光柱选中：半屏 Sheet 详情（:97）
 * @param bambooCard 光针 / 标签选中：悬浮竹简信息卡（:96）
 */
data class SelectionVisualPayload(
    val pillarTier: PillarTier,
    val pillarHeightUnits: Double,
    val needleLengthUnits: Double,
    val atlasIndex: Int,
    val ringDashed: Boolean,
    val sheetDetail: Boolean,
    val bambooCard: Boolean,
)

/** 一次裁决的完整结论（不可变；恒非 null）。 */
data class PickDecision(
    val verdict: PickVerdict,
    val hits: List<HitEntry>,
    /** 命中空白面：半径内无命中且放宽半径后仍无邻近候选。 */
    val blankFace: Boolean,
    val hiddenEntries: List<HiddenEntry>,
    /** 背面半球要素留痕：不参与命中排序，仅供上层判断是否要绕到正面。 */
    val backsideEntries: List<HitEntry>,
    val overlapRule: OverlapRule,
    val transition: SelectionTransition,
    val selection: SelectionSnapshot?,
    val payload: SelectionVisualPayload?,
    /** 断言：主选中所属层在当前可见层集合内；false = 选中层有被降级剔除风险，留痕交图层栈裁决件复核。 */
    val selectionLayerProtected: Boolean,
    /** true = 本帧候选重建（如 LOD 切换）后旧选中不在清单内，按跨档保留未丢。 */
    val persistedAcrossLod: Boolean,
    /** 半径外最近兜底候选 id；无兜底为 null。 */
    val fallbackId: String?,
)

/** 裁决输入（不可变快照）。 */
data class PickInput(
    /** 归一化触点 x ∈ [0,1]；越界内部夹取并记贴边兜底。 */
    val nx: Double,
    /** 归一化触点 y ∈ [0,1]，屏幕向下。 */
    val ny: Double,
    val camera: PickCamera,
    val lod: PickLod,
    /** 当前可见层集合；归属层不在集合内的候选记为被层隐藏。 */
    val visibleLayers: Set<PickLayerRole>,
    /** 候选要素清单（五类由上层注入）。 */
    val candidates: List<PickCandidate>,
    /** 当前选中态；null 表示无选中。 */
    val currentSelection: SelectionSnapshot?,
)

/**
 * 拾取与选中态统一裁决器（纯函数：同输入两次求值结果全等；不读时钟 / 网络 / 文件 / 随机）。
 */
object PickAndSelectionArbiter {

    /** 默认拾取半径（归一化边长）。兜底取值：切片未给归一化半径，按 20px / 约 400px 视口折算；dp→px 归视觉侧。 */
    const val PICK_RADIUS_NORM: Double = 0.05

    /** 空白判定放宽半径（归一化边长）；兜底取拾取半径两倍，超出即判空白面。 */
    const val BLANK_RADIUS_NORM: Double = 0.10

    /** 极区纬度阈（度）：|lat| ≥ 85° 走极区兜底口径（派单边界点名）。 */
    const val POLAR_LAT_DEG: Double = 85.0

    /** 贴边缘带宽度（归一化边长）：触点距视口边缘小于此值记贴边。兜底取值，规格未给缘带宽度。 */
    const val RIM_BAND_NORM: Double = 0.08

    /** 世界地名光针穿出长度单位（切片-20:68，逐字口径）。 */
    const val NEEDLE_LENGTH_UNITS: Double = 4.0

    /** 都城金柱高度单位（切片-20:67）。 */
    const val PILLAR_CAPITAL_UNITS: Double = 12.0

    /** 郡邑铜柱高度单位（切片-20:67）。 */
    const val PILLAR_COMMANDERY_UNITS: Double = 6.0

    /** 背面深度容差；复用投影件口径，不另立 eps。 */
    private const val BACK_EPS: Double = GlobeProjection.DEPTH_EPS

    /** 要素类优先级序：点先于路线，路线先于面；数值小者胜。 */
    private fun kindRank(kind: PickFeatureKind): Int = when (kind) {
        PickFeatureKind.CITY_POINT -> 0
        PickFeatureKind.PERSON_ANCHOR -> 1
        PickFeatureKind.STAR_POINT -> 2
        PickFeatureKind.ROUTE_SEGMENT -> 3
        PickFeatureKind.COUNTRY_FACE -> 4
    }

    /** 档位 → 柱高单位；关隘脉冲点无柱高（0.0），光针档取光针长度。 */
    fun pillarHeightFor(tier: PillarTier): Double = when (tier) {
        PillarTier.CAPITAL -> PILLAR_CAPITAL_UNITS
        PillarTier.COMMANDERY -> PILLAR_COMMANDERY_UNITS
        PillarTier.NEEDLE -> NEEDLE_LENGTH_UNITS
        PillarTier.PASS -> 0.0
        PillarTier.NONE -> 0.0
    }

    /**
     * 主裁决入口；任何边界都返回 [PickDecision]，恒非 null、不抛异常穿透。
     */
    fun adjudicate(input: PickInput): PickDecision {
        val invalid = validate(input)
        if (invalid != null) {
            return PickDecision(
                verdict = invalid,
                hits = emptyList(),
                blankFace = false,
                hiddenEntries = emptyList(),
                backsideEntries = emptyList(),
                overlapRule = OverlapRule.NONE_SINGLE,
                transition = SelectionTransition.CLEAR_TO_BLANK,
                selection = null,
                payload = null,
                selectionLayerProtected = true,
                persistedAcrossLod = false,
                fallbackId = null,
            )
        }

        val touchX = input.nx.coerceIn(0.0, 1.0)
        val touchY = input.ny.coerceIn(0.0, 1.0)
        val inRim = isRim(touchX, touchY)
        val viewDir = input.camera.viewDir.normalize()

        val eligible = mutableListOf<Pair<PickCandidate, Double>>()
        val hidden = mutableListOf<HiddenEntry>()
        val backside = mutableListOf<HitEntry>()

        for (c in input.candidates) {
            val dir = c.direction
            val malformed = !c.nx.isFinite() || !c.ny.isFinite() || !c.depth.isFinite() ||
                !dir.x.isFinite() || !dir.y.isFinite() || !dir.z.isFinite()
            if (malformed) {
                backside.add(
                    HitEntry(
                        candidate = c,
                        screenDistance = Double.POSITIVE_INFINITY,
                        depth = Double.POSITIVE_INFINITY,
                        occluded = true,
                        occlusionNote = "要素坐标 / 深度非有限值，不参与命中",
                        rank = -1,
                    ),
                )
                continue
            }
            val blockedLayer = when {
                c.layer !in input.visibleLayers -> c.layer
                c.hiddenBy != null -> c.hiddenBy
                else -> null
            }
            if (blockedLayer != null) {
                hidden.add(HiddenEntry(candidate = c, blockingLayer = blockedLayer, hint = c.hintWhenHidden))
                continue
            }
            val facing = c.direction.dot(viewDir)
            if (facing <= -BACK_EPS) {
                backside.add(
                    HitEntry(
                        candidate = c,
                        screenDistance = hypot(c.nx - touchX, c.ny - touchY),
                        depth = c.depth,
                        occluded = true,
                        occlusionNote = "背面半球：方向 · 相机方向 = $facing ≤ -$BACK_EPS",
                        rank = -1,
                    ),
                )
                continue
            }
            eligible.add(c to hypot(c.nx - touchX, c.ny - touchY))
        }

        val sorted = eligible
            .withIndex()
            .sortedWith(
                compareBy(
                    { it.value.second },
                    { it.value.first.depth },
                    { -it.value.first.layer.zOrder },
                    { kindRank(it.value.first.kind) },
                    { it.index },
                ),
            )
            .map { it.value }

        val within = sorted.filter { it.second <= PICK_RADIUS_NORM }
        val hits = within.mapIndexed { rank, (cand, dist) ->
            HitEntry(
                candidate = cand,
                screenDistance = dist,
                depth = cand.depth,
                occluded = false,
                occlusionNote = null,
                rank = rank,
            )
        }

        val fallback = eligible.minByOrNull { it.second }
        val overlapRule = resolveOverlapRule(within)

        val chosen = hits.firstOrNull()?.candidate
        val verdict = resolveVerdict(hits, eligible, backside, fallback, inRim, chosen)
        val blankFace = verdict is PickVerdict.BlankFace

        val selection = resolveSelection(input, chosen, hits)
        val payload = chosen?.let { buildPayload(it) }
        val persisted = selection != null && input.currentSelection != null &&
            input.currentSelection!!.primaryId == selection.primaryId &&
            input.candidates.none { it.id == selection.primaryId }
        val protected = selection == null || selection.primaryLayer in input.visibleLayers

        return PickDecision(
            verdict = verdict,
            hits = hits,
            blankFace = blankFace,
            hiddenEntries = hidden.toList(),
            backsideEntries = backside.toList(),
            overlapRule = overlapRule,
            transition = resolveTransition(input.currentSelection, chosen, selection),
            selection = selection,
            payload = payload,
            selectionLayerProtected = protected,
            persistedAcrossLod = persisted,
            fallbackId = fallback?.first?.id,
        )
    }

    /** 入口闸门；返回 null 表示通过硬口径，否则给出对应 sealed 结论。 */
    private fun validate(input: PickInput): PickVerdict? {
        if (!input.nx.isFinite() || !input.ny.isFinite()) {
            return PickVerdict.Unacceptable("触点坐标非有限值：nx=${input.nx}, ny=${input.ny}")
        }
        val v = input.camera.viewDir
        if (!v.x.isFinite() || !v.y.isFinite() || !v.z.isFinite()) {
            return PickVerdict.Unacceptable("相机方向分量非有限值")
        }
        if (v.lengthSquared() < 1e-12) {
            return PickVerdict.Unacceptable("相机方向为零向量：须给单位方向")
        }
        if (!input.camera.distanceRatio.isFinite() || input.camera.distanceRatio <= 0.0) {
            return PickVerdict.InsufficientData(
                "相机距离比非法：须为有限正值，实得 ${input.camera.distanceRatio}",
            )
        }
        return null
    }

    private fun isRim(nx: Double, ny: Double): Boolean =
        minOf(nx, 1.0 - nx, ny, 1.0 - ny) < RIM_BAND_NORM

    private fun resolveVerdict(
        hits: List<HitEntry>,
        eligible: List<Pair<PickCandidate, Double>>,
        backside: List<HitEntry>,
        fallback: Pair<PickCandidate, Double>?,
        inRim: Boolean,
        chosen: PickCandidate?,
    ): PickVerdict = when {
        hits.isNotEmpty() -> when {
            chosen != null && isPolar(chosen.direction) -> PickVerdict.DegradedPolar
            inRim -> PickVerdict.DegradedRim
            else -> PickVerdict.Resolved
        }
        eligible.isEmpty() -> when {
            backside.isNotEmpty() -> PickVerdict.DegradedBackside
            else -> PickVerdict.BlankFace
        }
        fallback != null && fallback.second > BLANK_RADIUS_NORM -> PickVerdict.BlankFace
        fallback != null && isPolar(fallback.first.direction) -> PickVerdict.DegradedPolar
        inRim -> PickVerdict.DegradedRim
        else -> PickVerdict.BlankFace
    }

    private fun isPolar(direction: GlobeVec3): Boolean {
        val lat = GlobeProjection.latLng(direction).first
        return lat >= POLAR_LAT_DEG || lat <= -POLAR_LAT_DEG
    }

    /** 并列决胜键：取胜者与次者首个不同的比较键；仅一个候选记 NONE_SINGLE。 */
    private fun resolveOverlapRule(within: List<Pair<PickCandidate, Double>>): OverlapRule {
        if (within.size <= 1) return OverlapRule.NONE_SINGLE
        val (a, da) = within[0]
        val (b, db) = within[1]
        if (differs(da, db)) return OverlapRule.NEAREST_SCREEN
        if (differs(a.depth, b.depth)) return OverlapRule.FRONT_DEPTH
        if (a.layer.zOrder != b.layer.zOrder) return OverlapRule.TOPMOST_LAYER
        if (kindRank(a.kind) != kindRank(b.kind)) return OverlapRule.KIND_PRECEDENCE
        return OverlapRule.INPUT_ORDER
    }

    private fun differs(a: Double, b: Double): Boolean = abs(a - b) > 1e-9

    private fun resolveSelection(
        input: PickInput,
        chosen: PickCandidate?,
        hits: List<HitEntry>,
    ): SelectionSnapshot? {
        val others = hits.drop(1).map { it.candidate.id }
        if (chosen != null) {
            val old = input.currentSelection
            val subordinates = when {
                old != null && old.primaryId == chosen.id -> (old.subordinates + others).distinct()
                old != null && old.primaryLayer == chosen.layer -> listOf(old.primaryId) + others
                else -> others
            }
            return SelectionSnapshot(
                primaryId = chosen.id,
                primaryKind = chosen.kind,
                primaryLayer = chosen.layer,
                subordinates = subordinates,
            )
        }
        // 无命中：旧选中不在本帧候选清单内；本帧仍有同层候选时同层槽位在场，空白面清空旧选中；
        // 本帧候选都不在旧选中层（跨层重建 / 旧层被剔出）→ 跨档保留。
        val old = input.currentSelection ?: return null
        val stillListed = input.candidates.any { it.id == old.primaryId }
        if (stillListed) return null
        val sameLayerPresent = input.candidates.any { it.layer == old.primaryLayer }
        return if (sameLayerPresent) null else old
    }

    private fun resolveTransition(
        old: SelectionSnapshot?,
        chosen: PickCandidate?,
        selection: SelectionSnapshot?,
    ): SelectionTransition = when {
        chosen == null && selection == null -> SelectionTransition.CLEAR_TO_BLANK
        chosen == null && selection != null -> SelectionTransition.RETAIN_SAME
        old == null -> SelectionTransition.PROMOTE_NEW
        old.primaryId == chosen!!.id -> SelectionTransition.RETAIN_SAME
        old.primaryLayer == chosen!!.layer -> SelectionTransition.COMPARE_DEMOTE
        else -> SelectionTransition.PROMOTE_NEW
    }

    private fun buildPayload(c: PickCandidate): SelectionVisualPayload {
        val needle = c.pillarTier == PillarTier.NEEDLE
        return SelectionVisualPayload(
            pillarTier = c.pillarTier,
            pillarHeightUnits = pillarHeightFor(c.pillarTier),
            needleLengthUnits = if (needle) NEEDLE_LENGTH_UNITS else 0.0,
            atlasIndex = c.atlasIndex,
            ringDashed = c.kind == PickFeatureKind.CITY_POINT,
            sheetDetail = c.kind == PickFeatureKind.CITY_POINT,
            bambooCard = c.kind != PickFeatureKind.CITY_POINT,
        )
    }
}

