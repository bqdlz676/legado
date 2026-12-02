package io.legado.app.core.layers

/**
 * 星球引擎 · 图层栈叠放与 draw call 预算裁决（纯 JVM 内核，只算层序与预算，不渲染）。
 *
 * 为什么存在：切片-20 规定地球仪与沙盘是同一颗球，十二类内容叠在同一球面上；既有件只管
 * 单层几何、开关或标签避让，缺一处「所有层叠放次序、透明度合成、遮挡与 draw call 预算」
 * 的总裁决。本件把一次帧请求裁决成自下而上有序层表、标签密度档、渐变存在性、draw call
 * 合计与预算结论、预定义降级阶梯与 sealed 结论；着色器 / 画布接线归渲染层，本件不持有
 * 任何平台或图形类型。
 *
 * 规格锚点：势力三档不透明度 0.12/0.10/0.08（切片-20:64）；交界渐变贴面流动（:65）；
 * 光柱三级 / 光针 4 单位+圆点 / 标签合一张 atlas（:67–69）；标签 Billboard 与密度分级
 * （:71–73）；河流液态金线（:75–76）；行军路线锋芒与粒子（:78–81）；LOD0≤10 /
 * LOD3≤18 draw call（:110–111）；暗半球单次合成（:43）；覆盖七类与雪线 >3500m
 * （切片-17:7,15,30；切片-20:34,36）。
 *
 * 〔冻结口径〕层序是唯一事实源：十二层 zOrder 在 [PlanetLayerId] 内固定，与入参 Map
 * 遍历次序无关；势力面与渐变相邻、渐变在面上；标签 atlas 在全部世界几何之上，UI 选中环
 * 在本栈之外恒居最顶。透明度闭区间 [0,1]，越界走 [StackVerdict.Unacceptable]，不静默
 * 夹取。超预算走固定阶梯：远距标签淡出 → 粒子收束 → 河流关闭，不随机砍层，选中层不被
 * 剔除。边界全部 sealed，禁 null 兜底、禁裸抛、禁空白态。
 */

/** 十二层固定角色；[zOrder] 自下而上即叠放次序，是层序唯一事实源。 */
enum class PlanetLayerId(
    val zOrder: Int,
    val title: String,
    val blend: BlendMode,
    val occluded: Boolean,
) {
    BASE_MAP(0, "地表底图", BlendMode.NORMAL, false), // 卫星纹理基底，切片-20:38,12
    OCEAN(1, "海洋", BlendMode.NORMAL, false), // 海拔≤0 自动填充，切片-20:41,60–61
    COVER(2, "地表覆盖", BlendMode.MULTIPLY, false), // 七类覆盖顶点色，切片-17:7,26；切片-20:34
    SNOWLINE(3, "雪线", BlendMode.NORMAL, false), // >3500m 白色半透明，切片-20:36；切片-17:15,30
    RIVER(4, "河流", BlendMode.NORMAL, true), // 液态金线，可被遮挡，切片-20:75–76
    TERRITORY(5, "势力面", BlendMode.NORMAL, false), // 贴球面阵营半透明，切片-20:63–64
    TERRITORY_GRADIENT(6, "势力交界渐变", BlendMode.OVERLAY, false), // 面上流动渐变，切片-20:65
    CITY_PILLAR(7, "城池光柱", BlendMode.SCREEN, true), // 三级光柱，切片-20:67
    PLACE_NEEDLE(8, "地名光针", BlendMode.SCREEN, true), // 法线穿出 4 单位+圆点，切片-20:68
    LABEL_ATLAS(9, "标签 atlas", BlendMode.NORMAL, true), // 单纹理 Billboard，切片-20:69,71
    MARCH_ROUTE(10, "行军路线", BlendMode.NORMAL, false), // 锋芒/大圆弧+粒子，切片-20:78–81
    SKY_ATMOSPHERE(11, "星空与大气", BlendMode.SCREEN, false); // 最顶壳层，切片-20:45–47
}

/** 合成方式封闭集合；只标混合口径，不绑定平台画笔类型。 */
enum class BlendMode {
    /** src-over：按不透明度直接覆盖下层，用于基底与填充层。 */
    NORMAL,

    /** 正片叠底：底色相乘变暗，用于覆盖顶点色这类压暗层。 */
    MULTIPLY,

    /** 滤色：提亮发光，用于光柱 / 光针 / 大气壳层。 */
    SCREEN,

    /** 叠加：低反差抬对比，用于势力交界流动渐变。 */
    OVERLAY,
}

/** 势力阵营；不透明度取切片-20:64 三档。 */
enum class TerritoryFaction { OWN, ENEMY, ALLY }

/** LOD 档；切片-20:26–28 三档几何细分，本裁决按派单口径补齐 LOD0–LOD3。 */
enum class ArbiterLod { LOD0, LOD1, LOD2, LOD3 }

/** 标签密度档：都城恒显 / 一般地名浮出 / 近距全量。切片-20:72–73 */
enum class LabelDensity {
    /** 远距淡出：仅都城恒显，一般地名不浮出。 */
    CAPITAL_CONSTANT,

    /** 中距：一般地名放大后浮出，都城恒显。 */
    ORDINARY_FLOAT,

    /** 近距全量：都城 / 州府 / 县 / 山川注记全量落位。 */
    FULL_DENSE,
}

/** 预定义降级阶梯次序；顺序冻结，超预算不得随机砍层。 */
enum class DegradationStep {
    /** 第一步：远距标签淡出，一般地名收回，仅保都城。 */
    FAR_LABEL_FADE,

    /** 第二步：行军路线粒子份额收束，保路线主线锋芒。 */
    PARTICLE_TRIM,

    /** 第三步：关闭河流层，让出其全部 draw call。 */
    RIVER_DROP,
}

/** 选中态类别；选中层受阶梯保护，不被降级剔除。 */
enum class SelectionKind { CITY_PILLAR, PLACE_NEEDLE, TERRITORY }

/** 单层开关请求；[targetOpacity] 为 null 时取该层默认口径。 */
data class LayerToggle(val enabled: Boolean, val targetOpacity: Double? = null)

/** 选中态快照；[id] 为被选城池 / 光针 / 势力面标识，由上层给定。 */
data class Selection(val kind: SelectionKind, val id: String)

/**
 * 裁决输入（不可变快照）。
 *
 * @param toggles 各层开关与目标不透明度；缺项的层按关闭处理。
 * @param faction 势力面阵营；势力面开启时必给，用于取切片三档不透明度。
 * @param borderSegments 势力交界边段数；≤0 时交界渐变不叠加。
 * @param lod 当前 LOD 档；缺失走数据不足分支。
 * @param cameraDistance 相机到球心距离（以球半径为 1 的归一比值）；非正走数据不足。
 * @param backlit 是否背向太阳；true 时暗半球走单一夜间合成分支，不重复叠加。
 * @param selection 当前选中态；null 表示无选中。
 * @param occlusion 层间遮挡布尔；标签是否被地形遮挡由上层给，本件只消费。
 * @param unitCost 各层单帧 draw call 单价；开启层缺单价走数据不足。
 * @param budget draw call 预算；null 时按 LOD 默认上限取值。
 */
data class ArbiterInput(
    val toggles: Map<PlanetLayerId, LayerToggle>,
    val faction: TerritoryFaction?,
    val borderSegments: Int,
    val lod: ArbiterLod?,
    val cameraDistance: Double,
    val backlit: Boolean,
    val selection: Selection?,
    val occlusion: Map<PlanetLayerId, Boolean>,
    val unitCost: Map<PlanetLayerId, Int>,
    val budget: Int?,
)

/** 裁决后的单层快照（自下而上层表的一行）。 */
data class StackLayer(
    val id: PlanetLayerId,
    val zOrder: Int,
    /** 生效不透明度；剔除层恒为 0.0，取值闭区间 [0,1]。 */
    val opacity: Double,
    val blend: BlendMode,
    val occluded: Boolean,
    val dropped: Boolean,
    /** 剔除原因；保留层为 null。 */
    val dropReason: String?,
    val drawCallCost: Int,
)

/** 裁决结论封闭族：正常 / 已降级 / 超预算不可解 / 数据不足 / 不可受理。 */
sealed interface StackVerdict {

    /** 基线达标：未触发降级阶梯，合计在预算内。 */
    data object Normal : StackVerdict

    /** 已降级：按预定义阶梯退过级，当前合计已回到预算内。 */
    data class Degraded(val reason: String, val steps: List<DegradationStep>) : StackVerdict

    /** 超预算不可解：阶梯用尽仍超出预算，需上层降 LOD 或减数据量。 */
    data class Infeasible(val reason: String) : StackVerdict

    /** 数据不足：档位 / 距离 / 单价 / 阵营等必需输入缺失或非法。 */
    data class InsufficientData(val reason: String) : StackVerdict

    /** 不可受理：输入违反硬口径（如透明度越界、预算为负），不做静默夹取。 */
    data class Unacceptable(val reason: String) : StackVerdict
}

/** 一次裁决的完整结论（不可变）。 */
data class StackDecision(
    val layers: List<StackLayer>,
    val labelDensity: LabelDensity,
    val gradientPresent: Boolean,
    val totalDrawCalls: Int,
    val budget: Int,
    val overBudget: Boolean,
    val appliedSteps: List<DegradationStep>,
    val remainingSteps: List<DegradationStep>,
    /** 背向太阳时暗半球只走一遍夜间合成；false 表示未启用夜间分支。 */
    val nightCompositeOnce: Boolean,
    val verdict: StackVerdict,
)

/**
 * 图层栈叠放与预算裁决器（纯函数：同输入两次求值结果全等，不读时钟 / 网络 / 文件）。
 */
object PlanetLayerStackArbiter {

    /** 己方势力面不透明度：切片-20:64。 */
    const val OPACITY_OWN: Double = 0.12

    /** 敌方势力面不透明度：切片-20:64。 */
    const val OPACITY_ENEMY: Double = 0.10

    /** 盟友势力面不透明度：切片-20:64。 */
    const val OPACITY_ALLY: Double = 0.08

    /** 交界渐变默认不透明度；兜底取值：切片未给渐变透明度，取低反差叠加档，交视觉侧复核。 */
    const val GRADIENT_OPACITY_FALLBACK: Double = 0.30

    /** LOD0 默认预算上限：切片-20:110 ≤10 draw call。 */
    const val BUDGET_LOD0: Int = 10

    /** LOD3 默认预算上限：切片-20:111 ≤18 draw call。 */
    const val BUDGET_LOD3: Int = 18

    /** LOD1 默认预算上限（兜底）：切片仅给 LOD0/LOD3，按 10→18 线性内插取 12。 */
    const val BUDGET_LOD1_FALLBACK: Int = 12

    /** LOD2 默认预算上限（兜底）：线性内插取 15。 */
    const val BUDGET_LOD2_FALLBACK: Int = 15

    /** 路线粒子份额折减（兜底）：粒子收束时让出的单帧 draw call；未接真实渲染前为估值。 */
    const val PARTICLE_COST_RELIEF: Int = 1

    /** 远距判定比值：距离 > 3R 归入远距，对齐切片-20:26 LOD0 区间。 */
    const val FAR_DISTANCE_RATIO: Double = 3.0

    /** 近距判定比值：距离 ≤ 1R 归入近距，对齐切片-20:28 局部高精度区间。 */
    const val NEAR_DISTANCE_RATIO: Double = 1.0

    /** 主裁决入口；任何边界都返回 [StackDecision]，恒非 null、不抛异常穿透。 */
    fun adjudicate(input: ArbiterInput): StackDecision {
        val invalid = validate(input)
        if (invalid != null) {
            return StackDecision(
                layers = emptyList(),
                labelDensity = LabelDensity.CAPITAL_CONSTANT,
                gradientPresent = false,
                totalDrawCalls = 0,
                budget = input.budget ?: defaultBudget(input.lod),
                overBudget = false,
                appliedSteps = emptyList(),
                remainingSteps = DegradationStep.entries.toList(),
                nightCompositeOnce = input.backlit,
                verdict = invalid,
            )
        }

        val lod = input.lod!!
        val budget = input.budget ?: defaultBudget(lod)
        val toggles = input.toggles

        val enabledIds = PlanetLayerId.entries
            .filter { toggles[it]?.enabled == true }
            .toMutableSet()

        val territoryOn = enabledIds.contains(PlanetLayerId.TERRITORY)
        val gradientToggleOn = toggles[PlanetLayerId.TERRITORY_GRADIENT]?.enabled != false
        val gradientOn = territoryOn && input.borderSegments > 0 && gradientToggleOn
        if (gradientOn) {
            enabledIds.add(PlanetLayerId.TERRITORY_GRADIENT)
        } else {
            enabledIds.remove(PlanetLayerId.TERRITORY_GRADIENT)
        }

        val selectedLayer = input.selection?.let { selectionLayerId(it.kind) }
        var kept = enabledIds.toMutableSet()
        var density = densityFor(input.cameraDistance)
        var routeParticleTrimmed = false
        val applied = mutableListOf<DegradationStep>()
        val remaining = DegradationStep.entries.toMutableList()

        var total = sumCost(input, kept, routeParticleTrimmed)
        while (total > budget && remaining.isNotEmpty()) {
            val step = remaining.removeAt(0)
            when (step) {
                DegradationStep.FAR_LABEL_FADE -> {
                    density = LabelDensity.CAPITAL_CONSTANT
                    applied.add(step)
                }
                DegradationStep.PARTICLE_TRIM -> {
                    if (kept.contains(PlanetLayerId.MARCH_ROUTE)) routeParticleTrimmed = true
                    applied.add(step)
                }
                DegradationStep.RIVER_DROP -> {
                    if (selectedLayer != PlanetLayerId.RIVER) {
                        kept.remove(PlanetLayerId.RIVER)
                        applied.add(step)
                    }
                }
            }
            total = sumCost(input, kept, routeParticleTrimmed)
        }

        val overBudget = total > budget
        val verdict = when {
            overBudget -> StackVerdict.Infeasible(
                "降级阶梯用尽仍超预算：合计 $total / 预算 $budget",
            )
            applied.isNotEmpty() -> StackVerdict.Degraded("按预定义阶梯降级", applied.toList())
            else -> StackVerdict.Normal
        }

        val layers = PlanetLayerId.entries.map { id ->
            val on = kept.contains(id)
            StackLayer(
                id = id,
                zOrder = id.zOrder,
                opacity = if (on) resolveOpacity(input, id) else 0.0,
                blend = id.blend,
                occluded = resolveOcclusion(input, id),
                dropped = !on,
                dropReason = dropReason(toggles, id, on, territoryOn, input.borderSegments, applied),
                drawCallCost = if (on) (input.unitCost[id] ?: 0) else 0,
            )
        }

        return StackDecision(
            layers = layers,
            labelDensity = density,
            gradientPresent = gradientOn,
            totalDrawCalls = total,
            budget = budget,
            overBudget = overBudget,
            appliedSteps = applied.toList(),
            remainingSteps = remaining.toList(),
            nightCompositeOnce = input.backlit,
            verdict = verdict,
        )
    }

    /** 入口闸门；返回 null 表示输入通过硬口径，否则给出对应 sealed 结论。 */
    private fun validate(input: ArbiterInput): StackVerdict? {
        for ((id, toggle) in input.toggles) {
            val op = toggle.targetOpacity
            if (op != null && (!op.isFinite() || op < 0.0 || op > 1.0)) {
                return StackVerdict.Unacceptable(
                    "层 ${id.title} 目标不透明度 $op 越界：须 ∈ [0,1]，不静默夹取",
                )
            }
        }
        if (input.lod == null) {
            return StackVerdict.InsufficientData("LOD 档缺失：须显式给定 LOD0–LOD3")
        }
        if (!input.cameraDistance.isFinite() || input.cameraDistance <= 0.0) {
            return StackVerdict.InsufficientData(
                "相机距离非法：须为有限正值，实得 ${input.cameraDistance}",
            )
        }
        if (input.borderSegments < 0) {
            return StackVerdict.InsufficientData("交界边段数为负：${input.borderSegments}")
        }
        val budget = input.budget
        if (budget != null && budget < 0) {
            return StackVerdict.Unacceptable("draw call 预算为负：$budget")
        }
        for ((id, toggle) in input.toggles) {
            if (!toggle.enabled || id == PlanetLayerId.TERRITORY_GRADIENT) continue
            if (!input.unitCost.containsKey(id)) {
                return StackVerdict.InsufficientData("单价表缺层：${id.title} 开启但无 draw call 单价")
            }
            val cost = input.unitCost[id]!!
            if (cost < 0) {
                return StackVerdict.InsufficientData("${id.title} 单价为负：$cost")
            }
        }
        val territoryOn = input.toggles[PlanetLayerId.TERRITORY]?.enabled == true
        if (territoryOn && input.faction == null) {
            return StackVerdict.InsufficientData("势力面开启但阵营缺失：无法取切片 0.12/0.10/0.08 口径")
        }
        val gradientToggleOn = input.toggles[PlanetLayerId.TERRITORY_GRADIENT]?.enabled != false
        val gradientOn = territoryOn && input.borderSegments > 0 && gradientToggleOn
        if (gradientOn && !input.unitCost.containsKey(PlanetLayerId.TERRITORY_GRADIENT)) {
            return StackVerdict.InsufficientData("单价表缺层：势力交界渐变开启但无 draw call 单价")
        }
        return null
    }

    private fun defaultBudget(lod: ArbiterLod?): Int = when (lod) {
        ArbiterLod.LOD0 -> BUDGET_LOD0
        ArbiterLod.LOD1 -> BUDGET_LOD1_FALLBACK
        ArbiterLod.LOD2 -> BUDGET_LOD2_FALLBACK
        ArbiterLod.LOD3 -> BUDGET_LOD3
        null -> 0
    }

    private fun sumCost(
        input: ArbiterInput,
        kept: Set<PlanetLayerId>,
        routeParticleTrimmed: Boolean,
    ): Int {
        var total = kept.sumOf { input.unitCost[it] ?: 0 }
        if (routeParticleTrimmed && kept.contains(PlanetLayerId.MARCH_ROUTE)) {
            total -= PARTICLE_COST_RELIEF
        }
        return total.coerceAtLeast(0)
    }

    private fun resolveOpacity(input: ArbiterInput, id: PlanetLayerId): Double = when (id) {
        PlanetLayerId.TERRITORY -> {
            val faction = input.faction ?: TerritoryFaction.OWN
            input.toggles[id]?.targetOpacity ?: factionOpacity(faction)
        }
        PlanetLayerId.TERRITORY_GRADIENT -> GRADIENT_OPACITY_FALLBACK
        else -> input.toggles[id]?.targetOpacity ?: 1.0
    }

    private fun factionOpacity(faction: TerritoryFaction): Double = when (faction) {
        TerritoryFaction.OWN -> OPACITY_OWN
        TerritoryFaction.ENEMY -> OPACITY_ENEMY
        TerritoryFaction.ALLY -> OPACITY_ALLY
    }

    private fun resolveOcclusion(input: ArbiterInput, id: PlanetLayerId): Boolean {
        val raw = input.occlusion[id] ?: id.occluded
        if (id == PlanetLayerId.LABEL_ATLAS && input.selection?.kind == SelectionKind.PLACE_NEEDLE) {
            return false
        }
        return raw
    }

    private fun densityFor(distance: Double): LabelDensity = when {
        distance > FAR_DISTANCE_RATIO -> LabelDensity.CAPITAL_CONSTANT
        distance > NEAR_DISTANCE_RATIO -> LabelDensity.ORDINARY_FLOAT
        else -> LabelDensity.FULL_DENSE
    }

    private fun selectionLayerId(kind: SelectionKind): PlanetLayerId = when (kind) {
        SelectionKind.CITY_PILLAR -> PlanetLayerId.CITY_PILLAR
        SelectionKind.PLACE_NEEDLE -> PlanetLayerId.PLACE_NEEDLE
        SelectionKind.TERRITORY -> PlanetLayerId.TERRITORY
    }

    private fun dropReason(
        toggles: Map<PlanetLayerId, LayerToggle>,
        id: PlanetLayerId,
        on: Boolean,
        territoryOn: Boolean,
        borderSegments: Int,
        applied: List<DegradationStep>,
    ): String? {
        if (on) return null
        val toggle = toggles[id]
        if (toggle == null || !toggle.enabled) return "层关闭"
        if (id == PlanetLayerId.TERRITORY_GRADIENT) {
            return when {
                !territoryOn -> "势力面关闭，交界渐变不叠加"
                borderSegments <= 0 -> "无交界边段，交界渐变不叠加"
                else -> "渐变未叠加"
            }
        }
        if (id == PlanetLayerId.RIVER && DegradationStep.RIVER_DROP in applied) {
            return "超预算降级：河流层关闭"
        }
        return "层关闭"
    }
}
