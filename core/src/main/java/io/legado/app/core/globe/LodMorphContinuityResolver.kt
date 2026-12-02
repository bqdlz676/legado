package io.legado.app.core.globe

import io.legado.app.core.layers.PlanetLayerId
import kotlin.math.abs

/**
 * 地球引擎 · LOD morph 连续性与跨档不中断裁决内核（纯 JVM 纯函数，零平台依赖）。
 *
 * 归属理由：切片-20 要求「不再是方形平面，换成球面，无边界，从长平滑到北极不中断」
 * （切片-20:119）。缩放跨档时不得出现跳变、缝隙、极区断裂；既有件各管一段——
 *  - [GlobeLodPolicy]：距离比 → LOD 档位与迟滞，morph 剩余帧数推进；不管过渡帧上
 *    两套网格是否连续、缺瓦怎么退、极区缝怎么补；
 *  - [GlobeSandboxScaleBridge]：zoom ↔ 距离比档位映射、交接带空间半宽与连续权重；
 *    本件不重算档位映射，只消费上一档 / 下一档两个档位快照；
 *  - [TileLodContract]：视口瓦片编号集合与缺瓦父级顶替；本件只裁决「过渡期瓦片缺失
 *    时走父级顶替还是保持上一档」，不产瓦片编号；
 *  - [PlanetLayerStackArbiter]：十二层叠放次序与整帧 draw call 预算阶梯；本件只核对
 *    morph 双套网格自身的 call 合计不翻倍，层序 / 叠层预算归它；
 *  - 本件只管：过渡是否可安全开始（前置不满足延后一帧并给原因）、混合权重曲线
 *    （单调、首尾精确 0 / 1）、极区与日界线补位策略、缺瓦降级路径、双套网格预算是否
 *    仍在当前档上限内、中途取消能否落回稳定态。不画像素、不建网格、不持画布、
 *    不读时钟 / 网络 / 文件 / 随机；帧推进由上层喂入快照。
 *
 * 规格锚点（逐字回源 [docs/落文-规格切片/切片-20-3D沙盘与地球仪合并.md]）：
 *  - :29「LOD 切换时在 GPU 上做 morph（顶点从低精位置平滑过渡到高精），2-3 帧内完成，
 *    不掉帧」；:117「LOD 切换 | GPU morph，2-3 帧完成」→ [MORPH_FRAMES_MIN] /
 *    [MORPH_FRAMES_MAX]；
 *  - :110「球面 LOD 0（全球）128×128 段，2K 纹理，≤ 10 draw call」→ [BUDGET_LOD0]；
 *  - :111「球面 LOD 3（战场）512×512 段，8K 纹理，≤ 18 draw call」→
 *    [BUDGET_LOD2_BATTLE]；
 *  - :119「无边界。从长平滑到北极不中断」→ 极区 / 跨日界线补位策略族。
 *
 * 不变量（结论内可判定，不靠注释约定）：
 *  - 任一时刻可见承载档唯一：结论 [MorphVerdict.TransitionSafe.stableLevel] 单点，
 *    过渡中未收敛记上一档，收敛后记目标档；
 *  - 过渡中途取消必落回稳定态：[MorphVerdict.CancelledFallback] 给出落稳档与回退量；
 *  - 相邻档之间不得两套完整网格同时绘制导致预算翻倍：双套同绘时合计 call 必须 ≤ 当前
 *    档上限，超了走延后一帧保持上一档，不在本帧硬画双套。
 *
 * 边界口径（对齐写码期必读 §1.3：边界进类型，禁 `null` 兜底、禁静默降级、禁空白态）：
 *  - 进度越界、距离比非正、纬度越界、帧序非法、call 单价为负、预算为负 → 显式 sealed
 *    分支并带非空原因；全程不抛异常穿透、sealed 结论恒非 null。
 */
object LodMorphContinuityResolver {

    // ─────────────────────────── 规格常量（锚点回源） ───────────────────────────

    /** morph 过渡最短帧数：切片-20:29 / :117「2-3 帧完成」下界。 */
    const val MORPH_FRAMES_MIN: Int = 2

    /** morph 过渡最长帧数：切片-20:29 / :117「2-3 帧完成」上界。 */
    const val MORPH_FRAMES_MAX: Int = 3

    /** LOD0（全球）单帧 draw call 上限：切片-20:110「≤ 10 draw call」。 */
    const val BUDGET_LOD0: Int = 10

    /** 战场近距档单帧 draw call 上限：切片-20:111「≤ 18 draw call」。 */
    const val BUDGET_LOD2_BATTLE: Int = 18

    /**
     * LOD1（大洲）单帧 draw call 上限（兜底）：切片只给 LOD0≤10 与 LOD3≤18（:110–111），
     * 中间档未给；按 10 → 18 线性内插取 12，口径与 [PlanetLayerStackArbiter] 的
     * LOD1 兜底一致。兜底取值，交视觉侧复核。
     */
    const val BUDGET_LOD1_FALLBACK: Int = 12

    /**
     * 极区判定纬度（度）：|lat| 距赤道 ≥ 此值进入极区补位策略。
     * 依据：派单边界点名 |lat| ≥ 85° 极区；与 [TileLodContract] 极区退化带同口径。
     * 切片-20:42 的 66.5° 是极地冰盖渲染色带，不是几何退化带，二者不混用。
     */
    const val POLAR_LAT_DEG: Double = 85.0

    /**
     * 日界线邻近阈值（度）：|lng| 超过此值且参与跨档插值时，按短弧回绕处理，
     * 避免 179.9° → -179.9° 在两档网格之间拉出一条经线跳变缝。兜底取值：切片未给
     * 跨日界线容差，取 179.0 留 1° 缓冲，避免常规高经度点误判。
     */
    const val DATELINE_NEAR_DEG: Double = 179.0

    /**
     * 取消直接落稳阈值（进度）：过渡进度低于此值时收到取消信号，直接落回上一档稳定态，
     * 不生成反向 morph；高于此值先把当前过渡走完再回退，避免来回抖帧。兜底取值：
     * 切片未给取消回退口径，取 0.35——前三分之一内掉头代价最小，超过后反向抖动可见。
     */
    const val CANCEL_DIRECT_THRESHOLD: Double = 0.35

    /**
     * 极区补位经度容差（度）：极区内粗 / 精两套网格极点锚点的经度差超过此值判为未对齐，
     * 须走极点锁锚策略而不是普通经纬插值。兜底取值：极点附近经度圈收敛，0.05° 在赤道
     * 约合 5.5 km，投影到高纬屏上已在不可见量级；再宽会把两套极点错位混进合法态。
     */
    const val POLAR_SEAM_TOL_DEG: Double = 0.05

    // ─────────────────────────── 主入口 ───────────────────────────

    /**
     * 连续性裁决入口：过渡快照 → 密封结论之一。同输入两次求值逐位相同（纯函数）。
     *
     * @param request 上一档 / 下一档档位、过渡进度或帧序号、相机距离比、视线经纬、
     *   目标档与父级网格就绪标记、两套网格本帧 call、可选预算上限、可见层集留痕、
     *   取消信号；任一非法维度走显式 sealed 分支
     */
    fun resolve(request: MorphRequest): MorphVerdict {
        // ① 输入硬口径闸：先于一切可用性 / 预算判定，非法值不进后续比较。
        val invalid = validate(request)
        if (invalid != null) {
            return MorphVerdict.InsufficientData(invalid)
        }
        if (request.coarseGridDrawCalls < 0 || request.fineGridDrawCalls < 0) {
            return MorphVerdict.Unacceptable(
                "网格 draw call 为负：粗 ${request.coarseGridDrawCalls} / 精 ${request.fineGridDrawCalls}",
            )
        }
        if (request.budget != null && request.budget < 0) {
            return MorphVerdict.Unacceptable("draw call 预算为负：${request.budget}")
        }

        // ② 同档稳态：上一档即下一档，无过渡可裁，直接落稳定态结论。
        if (request.from == request.to) {
            return MorphVerdict.Stable(level = request.from)
        }

        // ③ 取消回落：中途取消一律落回上一档；低进度直接落稳，高进度带反向过渡落稳。
        if (request.cancelling) {
            return resolveCancellation(request)
        }

        // ④ 瓦片 / 网格可用性闸：目标档未就绪时分两路——父级可顶替走降级顶替，
        //    父级也不可用走延后一帧保持上一档，不在本帧画空网格。
        if (!request.targetGridReady) {
            return if (request.parentGridReady) {
                MorphVerdict.DegradedParent(
                    holdLevel = request.from,
                    fallback = TileFallbackPath.PARENT_STANDIN,
                    polar = polarStrategy(request.sightLat, request.sightLng),
                    budget = budgetVerdict(request, countFine = false),
                )
            } else {
                MorphVerdict.Deferred(
                    reason = DeferReason.TARGET_AND_PARENT_UNREADY,
                    holdLevel = request.from,
                    fallback = TileFallbackPath.HOLD_PREVIOUS_TIER,
                    message = "目标档与父级网格均未就绪，延后一帧保持 ${request.from}",
                )
            }
        }

        // ⑤ 预算闸：双套网格同绘合计超当前档上限 → 延后一帧，保持上一档单套。
        val budget = budgetVerdict(request, countFine = true)
        if (!budget.withinBudget) {
            return MorphVerdict.Deferred(
                reason = DeferReason.BUDGET_DOUBLE_OVERFLOW,
                holdLevel = request.from,
                fallback = TileFallbackPath.HOLD_PREVIOUS_TIER,
                message = "双套网格合计 ${budget.totalCalls} 超预算 ${budget.budget}，延后一帧保持上一档",
            )
        }

        // ⑥ 正常过渡：权重曲线、极区策略、档位唯一性一并给出。
        val fineWeight = blendWeight(request.progress)
        val coarseWeight = 1.0 - fineWeight
        val settled = fineWeight >= 1.0 - TileLodContract.WEIGHT_EPS
        return MorphVerdict.TransitionSafe(
            stableLevel = if (settled) request.to else request.from,
            morphing = !settled,
            fineWeight = fineWeight,
            coarseWeight = coarseWeight,
            curveStage = curveStage(fineWeight),
            polar = polarStrategy(request.sightLat, request.sightLng),
            fallback = TileFallbackPath.TARGET_SERVED,
            budget = budget,
            visibleLayers = request.visibleLayers,
        )
    }

    // ─────────────────────────── 公开纯函数 ───────────────────────────

    /**
     * 混合权重曲线（精档权重）∈ [0,1]：0 = 纯上一档，1 = 纯目标档。
     * 曲线取 smoothstep `3t²−2t³`：首尾导数为 0，衔接处一阶导连续；关于进度单调不减。
     * 端点代数精确：t=0 → 0.0，t=1 → 1.0，不靠浮点巧合。
     * 兜底依据：切片-20:29 / :117 只规定 2–3 帧内平滑过渡，未给曲线形状；取 C1 连续的
     * smoothstep 与 [GlobeSandboxScaleBridge.morphWeight] 同口径，避免首尾权重跳变。
     */
    fun blendWeight(progress: Double): Double {
        val t = progress.coerceIn(0.0, 1.0)
        return t * t * (3.0 - 2.0 * t)
    }

    /** 档位默认 draw call 上限：LOD0 ≤10（:110）、战场近距 ≤18（:111）、LOD1 内插兜底。 */
    fun defaultBudget(level: GlobeLodLevel): Int = when (level) {
        GlobeLodLevel.LOD0 -> BUDGET_LOD0
        GlobeLodLevel.LOD1 -> BUDGET_LOD1_FALLBACK
        GlobeLodLevel.LOD2 -> BUDGET_LOD2_BATTLE
    }

    /**
     * 极区 / 日界线补位策略裁决：|lat| ≥ [POLAR_LAT_DEG] 走极点锁锚；
     * 否则 |lng| > [DATELINE_NEAR_DEG] 走跨日界线短弧；其余常规纬向带。
     */
    fun polarStrategy(lat: Double, lng: Double): PolarSeamStrategy = when {
        abs(lat) >= POLAR_LAT_DEG -> PolarSeamStrategy.POLAR_FAN_LOCKED
        abs(lng) > DATELINE_NEAR_DEG -> PolarSeamStrategy.CROSS_DATELINE
        else -> PolarSeamStrategy.EQUATORIAL_BELT
    }

    /**
     * 帧序号 → 过渡进度：frameIndex 从 0 起，totalFrames 取 [2,3]；越界进度由入口闸拒绝，
     * 本函数只做线性换算，不读时钟。供上层按帧喂入时换算，与进度直喂入口二选一。
     */
    fun progressOfFrame(frameIndex: Int, totalFrames: Int): Double {
        if (totalFrames <= 0) return 0.0
        val t = frameIndex.toDouble() / totalFrames.toDouble()
        return t.coerceIn(0.0, 1.0)
    }

    // ─────────────────────────── 内部裁决 ───────────────────────────

    /** 入口硬口径校验；返回 null 表示通过，否则给对应拒入原因。 */
    private fun validate(request: MorphRequest): MorphInsufficientReason? {
        if (!request.progress.isFinite() || request.progress < 0.0 || request.progress > 1.0) {
            return MorphInsufficientReason.PROGRESS_OUT_OF_RANGE
        }
        if (!request.cameraDistanceRatio.isFinite() || request.cameraDistanceRatio <= 0.0) {
            return MorphInsufficientReason.RATIO_INVALID
        }
        if (!request.sightLat.isFinite() || request.sightLat < -90.0 || request.sightLat > 90.0) {
            return MorphInsufficientReason.LAT_OUT_OF_RANGE
        }
        if (!request.sightLng.isFinite()) {
            return MorphInsufficientReason.LNG_NON_FINITE
        }
        if (request.totalFrames !in MORPH_FRAMES_MIN..MORPH_FRAMES_MAX) {
            return MorphInsufficientReason.FRAME_COUNT_INVALID
        }
        if (request.frameIndex != FRAME_INDEX_UNUSED &&
            (request.frameIndex < 0 || request.frameIndex >= request.totalFrames)
        ) {
            return MorphInsufficientReason.FRAME_INDEX_INVALID
        }
        return null
    }

    /** 取消回落裁决：低进度直接落稳上一档；高进度按反向过渡落稳，回退量 = 1 − 进度。 */
    private fun resolveCancellation(request: MorphRequest): MorphVerdict.CancelledFallback {
        val directSettle = request.progress < CANCEL_DIRECT_THRESHOLD
        return MorphVerdict.CancelledFallback(
            settleLevel = request.from,
            revertProgress = (1.0 - request.progress).coerceIn(0.0, 1.0),
            directSettle = directSettle,
            reason = if (directSettle) CancelReason.LOW_PROGRESS_DIRECT_SETTLE
            else CancelReason.HIGH_PROGRESS_REVERT_AFTER_SETTLE,
        )
    }

    /**
     * 预算裁决快照：上限取请求预算或缺省档位上限。
     * @param countFine 精套是否计入本帧合计；父级顶替时精套不入场，只计粗套
     */
    private fun budgetVerdict(request: MorphRequest, countFine: Boolean): BudgetVerdict {
        val cap = request.budget ?: defaultBudget(request.to)
        val total = request.coarseGridDrawCalls +
            (if (countFine) request.fineGridDrawCalls else 0)
        return BudgetVerdict(
            totalCalls = total,
            budget = cap,
            withinBudget = total <= cap,
            fullDuplicate = countFine && request.fineGridDrawCalls > 0,
        )
    }

    /** 曲线阶段：纯粗档 / 前段 / 后段 / 收敛落稳；供上层决定双套绘制份额节奏。 */
    private fun curveStage(fineWeight: Double): BlendCurveStage = when {
        fineWeight <= TileLodContract.WEIGHT_EPS -> BlendCurveStage.SOLID_COARSE
        fineWeight >= 1.0 - TileLodContract.WEIGHT_EPS -> BlendCurveStage.SETTLED
        fineWeight < 0.5 -> BlendCurveStage.EARLY
        else -> BlendCurveStage.LATE
    }

    /** 帧序未走帧序号口径的占位值：-1 表示本帧只喂进度，不参与帧序校验。 */
    const val FRAME_INDEX_UNUSED: Int = -1
}

/**
 * 过渡请求快照（不可变；本内核不持有状态、不就地修改输入）。
 *
 * @param from 上一档（当前稳定档）；morph 起点
 * @param to 下一档（目标档）；morph 终点
 * @param progress 过渡进度 ∈ [0,1]：0 = 纯上一档，1 = 纯目标档
 * @param frameIndex 当前 morph 帧序号（0 起）；[FRAME_INDEX_UNUSED] 表示未走帧序口径
 * @param totalFrames morph 总帧数；合法 [2,3]，对齐切片-20:29 / :117
 * @param cameraDistanceRatio 相机到球心距离 / 球半径；须为有限正值
 * @param sightLat 视线中心纬度（度）；合法 [-90,90]，越界走 LAT_OUT_OF_RANGE
 * @param sightLng 视线中心经度（度）；非有限走 LNG_NON_FINITE，越界由投影层回绕
 * @param targetGridReady 目标档网格 / 可见瓦片集是否就绪
 * @param parentGridReady 父级（上一档）网格是否可顶替
 * @param coarseGridDrawCalls 粗套网格本帧 draw call；不得为负
 * @param fineGridDrawCalls 精套网格本帧 draw call；不得为负
 * @param budget draw call 上限；null 按 [defaultBudget] 取档位默认
 * @param visibleLayers 当前可见层集；留痕用，层序与叠层预算归 [PlanetLayerStackArbiter]
 * @param cancelling 本帧是否收到过渡取消信号
 */
data class MorphRequest(
    val from: GlobeLodLevel,
    val to: GlobeLodLevel,
    val progress: Double,
    val frameIndex: Int = LodMorphContinuityResolver.FRAME_INDEX_UNUSED,
    val totalFrames: Int = LodMorphContinuityResolver.MORPH_FRAMES_MAX,
    val cameraDistanceRatio: Double,
    val sightLat: Double,
    val sightLng: Double,
    val targetGridReady: Boolean,
    val parentGridReady: Boolean,
    val coarseGridDrawCalls: Int,
    val fineGridDrawCalls: Int,
    val budget: Int? = null,
    val visibleLayers: Set<PlanetLayerId> = emptySet(),
    val cancelling: Boolean = false,
)

/** 混合曲线阶段：按精档权重落点分四段，节奏供上层绘制份额取用。 */
enum class BlendCurveStage {
    /** 权重 ≈ 0：纯粗档，未起过渡。 */
    SOLID_COARSE,

    /** 精档权重 (0, 0.5)：前段，粗套仍为主。 */
    EARLY,

    /** 精档权重 [0.5, 1)：后段，精档渐为主。 */
    LATE,

    /** 权重 ≈ 1：收敛落稳，粗套退场。 */
    SETTLED,
}

/** 极区 / 跨日界线补位策略族；决定两套网格在奇异线附近怎么对齐才不出缝。 */
enum class PolarSeamStrategy {
    /** 常规纬向带：经纬双向线性插值，无奇异点。 */
    EQUATORIAL_BELT,

    /**
     * 极点锁锚：|lat| ≥ 85°，经度在极点退化为无切线意义；粗 / 精两套网格极点统一锚到
     * 极轴方向，经度方向不参与 morph 插值，经线扇面汇聚到同一点，避免极点错位裂缝。
     */
    POLAR_FAN_LOCKED,

    /**
     * 跨日界线短弧：视线邻近 ±180°，两档网格按跨日界线最短弧对齐，
     * 经度差回绕到 [-180,180)，不在 179.9° 与 -179.9° 之间硬拉一条缝。
     */
    CROSS_DATELINE,
}

/** 缺瓦 / 缺网格降级路径族。 */
enum class TileFallbackPath {
    /** 目标档就绪：双套网格按权重 morph，无降级。 */
    TARGET_SERVED,

    /** 父级瓦片 / 粗网格顶替：目标档未就绪但父级可服务，保持粗套不画空精套。 */
    PARENT_STANDIN,

    /** 保持上一档：父级也不可用或预算翻倍，本帧不推进过渡，延后一帧再裁。 */
    HOLD_PREVIOUS_TIER,
}

/** 延后一帧原因枚举；reason 说明前置条件缺哪一条，holdLevel 为保持档。 */
enum class DeferReason {
    /** 目标档与父级网格均未就绪：无可服务网格，延后一帧。 */
    TARGET_AND_PARENT_UNREADY,

    /** 双套网格合计 draw call 超当前档上限：延后一帧避免预算翻倍。 */
    BUDGET_DOUBLE_OVERFLOW,
}

/** 取消回落原因枚举。 */
enum class CancelReason {
    /** 低进度取消：直接落回上一档稳定态，不生成反向 morph。 */
    LOW_PROGRESS_DIRECT_SETTLE,

    /** 高进度取消：先把当前过渡收敛，再反向落回上一档，避免来回抖帧。 */
    HIGH_PROGRESS_REVERT_AFTER_SETTLE,
}

/** 拒入原因枚举；输入 / 配置不足，未产出有效过渡裁决。 */
enum class MorphInsufficientReason {
    /** 进度非有限或越出 [0,1]。 */
    PROGRESS_OUT_OF_RANGE,

    /** 相机距离比非有限或 ≤ 0。 */
    RATIO_INVALID,

    /** 视线纬度非有限或越出 [-90,90]。 */
    LAT_OUT_OF_RANGE,

    /** 视线经度非有限（NaN / 无穷）。 */
    LNG_NON_FINITE,

    /** morph 总帧数不在 [2,3]：帧口径非法。 */
    FRAME_COUNT_INVALID,

    /** 帧序号越出 [0, totalFrames)：帧序跳变兜底。 */
    FRAME_INDEX_INVALID,
}

/**
 * 双套网格预算快照（不可变）。
 *
 * @param totalCalls 本帧粗套 + 精套 draw call 合计
 * @param budget 当前档上限（请求值或缺省档位上限）
 * @param withinBudget 合计是否在预算内
 * @param fullDuplicate 是否双套完整网格同绘；true 时合计风险按翻倍口径核对
 */
data class BudgetVerdict(
    val totalCalls: Int,
    val budget: Int,
    val withinBudget: Boolean,
    val fullDuplicate: Boolean,
)

/**
 * 连续性裁决密封结论族（恒非 null，五态之外不抛异常、不返 `null`）。
 */
sealed interface MorphVerdict {

    /** 同档稳态：无过渡，唯一承载档即当前档。 */
    data class Stable(val level: GlobeLodLevel) : MorphVerdict

    /**
     * 正常可推进：权重曲线、补位策略、降级路径、预算结论齐备。
     * @param stableLevel 本帧唯一可见承载档；未收敛记上一档，收敛记目标档
     * @param morphing 是否仍在过渡中；false 表示已落稳
     * @param fineWeight 精档权重 ∈ [0,1]；coarseWeight = 1 − fineWeight
     * @param coarseWeight 粗档权重 ∈ [0,1]；与精档和为一（[TileLodContract.WEIGHT_EPS] 内）
     * @param curveStage 曲线阶段落点
     * @param polar 极区 / 日界线补位策略
     * @param fallback 瓦片缺失降级路径；正常过渡恒 [TileFallbackPath.TARGET_SERVED]
     * @param budget 双套网格预算快照
     * @param visibleLayers 可见层集留痕；叠层预算归 [PlanetLayerStackArbiter]
     */
    data class TransitionSafe(
        val stableLevel: GlobeLodLevel,
        val morphing: Boolean,
        val fineWeight: Double,
        val coarseWeight: Double,
        val curveStage: BlendCurveStage,
        val polar: PolarSeamStrategy,
        val fallback: TileFallbackPath,
        val budget: BudgetVerdict,
        val visibleLayers: Set<PlanetLayerId>,
    ) : MorphVerdict

    /**
     * 降级顶替：目标档未就绪，父级网格顶替；粗套保持，精套不入场。
     * @param holdLevel 保持档（上一档）
     * @param fallback 降级路径，恒 [TileFallbackPath.PARENT_STANDIN]
     * @param polar 补位策略
     * @param budget 单套预算快照（精套不计入）
     */
    data class DegradedParent(
        val holdLevel: GlobeLodLevel,
        val fallback: TileFallbackPath,
        val polar: PolarSeamStrategy,
        val budget: BudgetVerdict,
    ) : MorphVerdict

    /**
     * 延后一帧：前置条件不满足，本帧不推进过渡。
     * @param reason 延后原因
     * @param holdLevel 保持档
     * @param fallback 降级路径，恒 [TileFallbackPath.HOLD_PREVIOUS_TIER]
     * @param message 可读原因留痕，供上层 / 测试回源
     */
    data class Deferred(
        val reason: DeferReason,
        val holdLevel: GlobeLodLevel,
        val fallback: TileFallbackPath,
        val message: String,
    ) : MorphVerdict

    /**
     * 取消回落：过渡中途取消，落回稳定态。
     * @param settleLevel 落稳档（上一档）
     * @param revertProgress 回退量 ∈ [0,1]；直接落稳时仍记进度供上层留痕
     * @param directSettle true = 低进度直接落稳；false = 先收敛再反向落稳
     * @param reason 回落类别
     */
    data class CancelledFallback(
        val settleLevel: GlobeLodLevel,
        val revertProgress: Double,
        val directSettle: Boolean,
        val reason: CancelReason,
    ) : MorphVerdict

    /** 输入 / 配置不足：未产出有效裁决。 */
    data class InsufficientData(val reason: MorphInsufficientReason) : MorphVerdict

    /** 不可受理：违反硬口径（call 单价 / 预算为负等），不做静默夹取。 */
    data class Unacceptable(val reason: String) : MorphVerdict
}
