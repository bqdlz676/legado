package io.legado.app.core.host.netmeshstep

import kotlin.math.isFinite

/**
 * 分阶宿主：目径先过有限性、正负、上下限三道校验，再按左闭右开区间落阶。
 * 边界归属写死：恰等于边界值的目径归入高阶（区间下界所属档）。
 * 理由：边界目径与该档纲目同粗，结节与纲装按同档配套；左闭右开可避免
 * 同一目径在相邻两档间来回抖动，落阶结果稳定可复算。
 */
class NetmeshStepHost(
    private val minMeshMm: Double = StepLimits.MIN_MESH_MM,
    private val maxMeshMm: Double = StepLimits.MAX_MESH_MM
) {

    /** 落阶入口：校验全过后才做区间判定，失败一律返回错误码状态。 */
    fun assign(spec: StepSpec): StepState {
        val finiteCode = checkFinite(spec.meshMm)
        if (finiteCode != null) return StepState.Failed(finiteCode, reasonOf(finiteCode))
        val signCode = checkPositive(spec.meshMm)
        if (signCode != null) return StepState.Failed(signCode, reasonOf(signCode))
        val boundCode = checkBounds(spec.meshMm)
        if (boundCode != null) return StepState.Failed(boundCode, reasonOf(boundCode))
        return StepState.Assigned(buildProfile(spec.meshMm))
    }

    /** 有限性检查：NaN 与无穷大都不能进入区间比较。 */
    private fun checkFinite(meshMm: Double): StepErrorCode? {
        if (!meshMm.isFinite()) return StepErrorCode.MeshNotFinite
        return null
    }

    /** 正负检查：目径必须大于零，零与负不构成网目。 */
    private fun checkPositive(meshMm: Double): StepErrorCode? {
        if (meshMm <= 0.0) return StepErrorCode.MeshNonPositive
        return null
    }

    /** 上下限检查：细目下限与粗目上限之外的目径不在本模块口径内。 */
    private fun checkBounds(meshMm: Double): StepErrorCode? {
        if (meshMm > maxMeshMm) return StepErrorCode.MeshOverLimit
        if (meshMm < minMeshMm) return StepErrorCode.MeshBelowLimit
        return null
    }

    /**
     * 区间落阶：依次用四道边界切档，先命中先返回。
     * 每档判断只写上限比较，下界由前一档自然排除，等价于左闭右开 [lower, upper)。
     */
    private fun stageOf(meshMm: Double): StepStage = when {
        meshMm < StepLimits.BOUNDARY_1 -> StepStage.SPOOL
        meshMm < StepLimits.BOUNDARY_2 -> StepStage.START
        meshMm < StepLimits.BOUNDARY_3 -> StepStage.KNOT
        meshMm < StepLimits.BOUNDARY_4 -> StepStage.HEADROPE
        else -> StepStage.SINKER
    }

    /** 组装画像：标注是否正压边界，供验收核对边界归属。 */
    private fun buildProfile(meshMm: Double): StageProfile {
        val stage = stageOf(meshMm)
        val onBoundary = meshMm == StepLimits.BOUNDARY_1 ||
            meshMm == StepLimits.BOUNDARY_2 ||
            meshMm == StepLimits.BOUNDARY_3 ||
            meshMm == StepLimits.BOUNDARY_4
        return StageProfile(
            stage = stage,
            meshMm = meshMm,
            lowerBoundMm = stage.lowerMm,
            upperBoundMm = stage.upperMm,
            onLowerBoundary = onBoundary
        )
    }

    /** 错误码到中文注记映射：码值稳定，文字仅作展示。 */
    private fun reasonOf(code: StepErrorCode): String = when (code) {
        StepErrorCode.MeshNotFinite -> "网目尺寸不是有限数值"
        StepErrorCode.MeshNonPositive -> "网目尺寸必须为正"
        StepErrorCode.MeshOverLimit -> "网目尺寸超出粗目上限"
        StepErrorCode.MeshBelowLimit -> "网目尺寸低于细目下限"
    }

    /** 便捷取阶：供上层预筛；非法目径返回 null 由调用方兜底，宿主状态机不抛异常。 */
    fun stageOrNull(spec: StepSpec): StepStage? = when (val state = assign(spec)) {
        is StepState.Assigned -> state.profile.stage
        else -> null
    }

    /** 四道边界值一览：顺序由细到粗，与区间切分口径一一对应。 */
    fun boundaries(): List<Double> = listOf(
        StepLimits.BOUNDARY_1,
        StepLimits.BOUNDARY_2,
        StepLimits.BOUNDARY_3,
        StepLimits.BOUNDARY_4
    )

    /**
     * 离目径最近的边界值：供工艺注记判断目径贴近哪一档分界。
     * 适用条件：目径已通过合法性校验；非法目径不调用本方法。
     */
    fun nearestBoundary(meshMm: Double): Double? {
        val nearest = boundaries().minByOrNull { boundary -> kotlin.math.abs(boundary - meshMm) }
        return nearest
    }

    /** 上一阶：阶 0 无前阶，返回 null；工序顺序的逆向邻接。 */
    fun previousStage(stage: StepStage): StepStage? {
        val index = stage.index - 1
        return StepStage.values().firstOrNull { it.index == index }
    }

    /** 下一阶：末阶无后继，返回 null；工序顺序的正向邻接。 */
    fun nextStage(stage: StepStage): StepStage? {
        val index = stage.index + 1
        return StepStage.values().firstOrNull { it.index == index }
    }

    /** 粗细比较：阶号越大目径越粗，返回先后手比较结果。 */
    fun compareCoarseness(left: StepStage, right: StepStage): Int =
        left.index.compareTo(right.index)

    /** 区间文字注记：把左闭右开区间写成可读串，供工艺卡片展示。 */
    fun rangeText(stage: StepStage): String =
        "[${stage.lowerMm}, ${stage.upperMm})"

    /** 工序建议：按阶号给出下一步工艺提示，末阶提示完工。 */
    fun advice(stage: StepStage): String = when (stage) {
        StepStage.SPOOL -> "先理线备料，待起头排目"
        StepStage.START -> "网头排定，转入逐目打结"
        StepStage.KNOT -> "目片成型，准备上纲穿绳"
        StepStage.HEADROPE -> "纲绳穿妥，待装坠子"
        StepStage.SINKER -> "坠子装毕，网具完工"
    }

    /** 边界容差判定：目径与最近边界的距离在容差内记为贴界，供质检预警。 */
    fun nearBoundary(meshMm: Double, tolerance: Double): Boolean {
        val nearest = nearestBoundary(meshMm) ?: return false
        return kotlin.math.abs(nearest - meshMm) <= tolerance
    }

    /** 全部阶号一览：按工序先后排列，供工序卡片逐项展开。 */
    fun stageOrder(): List<StepStage> = StepStage.values().toList()

    /** 粗细档标签：前两阶为细作，中间阶为中作，末两阶为粗作。 */
    fun coarsenessLabel(stage: StepStage): String = when (stage.index) {
        0, 1 -> "细作"
        2 -> "中作"
        else -> "粗作"
    }

    /** 相邻阶跨度：后一阶目径下界减当前阶下界，衡量档位粗细落差。 */
    fun adjacentGap(stage: StepStage): Double? {
        val next = nextStage(stage) ?: return null
        return next.lowerMm - stage.lowerMm
    }

    /** 阶号合法性：越界阶号返回 false，防止外部枚举被篡改后误判。 */
    fun isValidStage(index: Int): Boolean =
        StepStage.values().any { it.index == index }

    /** 阶号取标签：越界阶号返回“未定阶”，供表头兜底展示。 */
    fun labelOf(index: Int): String =
        StepStage.values().firstOrNull { it.index == index }?.label ?: "未定阶"

    /** 边界条数：固定四道，供验收核对分阶口径。 */
    fun boundaryCount(): Int = boundaries().size

    /** 是否细作阶：络线、起头归细作。 */
    fun isFineStage(stage: StepStage): Boolean = stage.index <= 1

    /** 是否粗作阶：上纲、装坠归粗作。 */
    fun isCoarseStage(stage: StepStage): Boolean = stage.index >= 3

    /** 短建议：一阶一词的工序提要，供列表行内展示。 */
    fun shortAdvice(stage: StepStage): String = when (stage) {
        StepStage.SPOOL -> "备线"
        StepStage.START -> "起头"
        StepStage.KNOT -> "结目"
        StepStage.HEADROPE -> "上纲"
        StepStage.SINKER -> "装坠"
    }

    /** 目径档位名：直接给档位中文标签，避免上层再判区间。 */
    fun tierName(meshMm: Double): String = stageOrNull(StepSpec(meshMm))?.label ?: "未定档"

    /** 工序序号：与枚举 index 一致，供排序与落库使用。 */
    fun stageOrdinal(stage: StepStage): Int = stage.index

    /** 首尾阶：末阶之后无后继，供工序链条两端判定。 */
    fun isFirstStage(stage: StepStage): Boolean = stage.index == StepStage.SPOOL.index

    /** 是否末阶：装坠为完工阶，供完工判定。 */
    fun isLastStage(stage: StepStage): Boolean = stage.index == StepStage.SINKER.index

    /** 相邻边界中点：用于档位中部取样，校验区间宽度是否均衡。 */
    fun boundaryMidpoint(lower: Double, upper: Double): Double = (lower + upper) / 2.0

    /** 阶名直取：与枚举 label 对齐，避免上层再做映射。 */
    fun stageLabel(stage: StepStage): String = stage.label

    /** 落阶画像摘要：阶号加区间文字，单行可读。 */
    fun profileText(profile: StageProfile): String =
        "${profile.stage.label} ${rangeText(profile.stage)}"

    /** 阶序是否靠后：后两阶为收口工序，供完工优先级排序。 */
    fun isLateStage(stage: StepStage): Boolean = stage.index >= StepStage.HEADROPE.index
}
