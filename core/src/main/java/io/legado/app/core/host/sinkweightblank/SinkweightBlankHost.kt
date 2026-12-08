package io.legado.app.core.host.sinkweightblank

import kotlin.math.max

/**
 * 兜底宿主：对六类异常输入逐条分类，并把非法值回填到安全区间。
 * 判定链顺序写死：全 NaN → 空网身 → 零网高 → 负网目 → 极巨 → 极微 → 正常。
 * 理由：NaN 最先排除以免后续比较失真；零值与负值先于量级判断，
 * 保证每一类输入只落到一个确定分支，结果可复算。
 */
class SinkweightBlankHost {

    /** 兜底入口：任何输入都返回 BlankResult，不返回 null、不抛异常。为什么：下游只做取值与展示，不再判空兜底，避免异常沿调用链上抛。 */
    fun resolve(spec: BlankSpec): BlankResult {
        val case = classify(spec)
        val recoveredLength = safeDimension(spec.lengthMm, BlankLimits.MAX_DIM_MM)
        val recoveredHeight = safeDimension(spec.heightMm, BlankLimits.MAX_DIM_MM)
        val recoveredMesh = safeMesh(spec.meshMm)
        return BlankResult(
            case = case,
            recoveredLengthMm = recoveredLength,
            recoveredHeightMm = recoveredHeight,
            recoveredMeshMm = recoveredMesh,
            note = noteOf(case)
        )
    }

    /** 分类判定：按判定链逐级命中，首个匹配即返回。为什么：判定链顺序写死，保证每类输入只落一个分支，结果可复算。 */
    fun classify(spec: BlankSpec): BlankCase {
        if (!spec.lengthMm.isFinite() && !spec.heightMm.isFinite() && !spec.meshMm.isFinite()) {
            return BlankCase.ALL_NAN
        }
        if (spec.lengthMm == 0.0 && spec.heightMm == 0.0 && spec.meshMm == 0.0) {
            return BlankCase.EMPTY_BODY
        }
        if (spec.heightMm == 0.0) {
            return BlankCase.ZERO_HEIGHT
        }
        if (spec.meshMm < 0.0) {
            return BlankCase.NEGATIVE_MESH
        }
        if (spec.lengthMm > BlankLimits.MAX_DIM_MM ||
            spec.heightMm > BlankLimits.MAX_DIM_MM ||
            spec.meshMm > BlankLimits.MAX_MESH_MM
        ) {
            return BlankCase.OVERSIZE
        }
        if (spec.lengthMm < BlankLimits.MIN_DIM_MM ||
            spec.heightMm < BlankLimits.MIN_DIM_MM ||
            spec.meshMm < BlankLimits.MIN_MESH_MM
        ) {
            return BlankCase.UNDERSIZE
        }
        return BlankCase.NORMAL
    }

    /**
     * 维度安全回填：非有限值补默认值；超上限压回上限；低于下限抬到下限；
     * 非正长高压默认值。理由：回填值必须落在可制区间，下游不再二次判空。
     */
    private fun safeDimension(value: Double, max: Double): Double {
        if (!value.isFinite()) return BlankLimits.DEFAULT_DIM_MM
        if (value <= 0.0) return BlankLimits.DEFAULT_DIM_MM
        if (value > max) return max
        if (value < BlankLimits.MIN_DIM_MM) return BlankLimits.MIN_DIM_MM
        return value
    }

    /** 目径安全回填：非有限、负值补默认；超粗压上限，过细抬下限。 */
    private fun safeMesh(value: Double): Double {
        if (!value.isFinite()) return BlankLimits.DEFAULT_MESH_MM
        if (value <= 0.0) return BlankLimits.DEFAULT_MESH_MM
        if (value > BlankLimits.MAX_MESH_MM) return BlankLimits.MAX_MESH_MM
        if (value < BlankLimits.MIN_MESH_MM) return BlankLimits.MIN_MESH_MM
        return value
    }

    /** 类别到中文注记映射：注记只作展示，不参与回填计算。 */
    private fun noteOf(case: BlankCase): String = when (case) {
        BlankCase.EMPTY_BODY -> "网身全空，已回填最小网身"
        BlankCase.ZERO_HEIGHT -> "网高为零，已补最小网高"
        BlankCase.NEGATIVE_MESH -> "网目为负，已补最小目径"
        BlankCase.ALL_NAN -> "参数全非数值，已整体回填安全值"
        BlankCase.OVERSIZE -> "尺寸超巨，已压回工艺上限"
        BlankCase.UNDERSIZE -> "尺寸极微，已抬到工艺下限"
        BlankCase.NORMAL -> "输入正常，原值通过"
    }

    /** 便捷判定：结果回填值是否全部落在安全区间，供上层兜底自检。 */
    fun recoveredIsSafe(result: BlankResult): Boolean = result.recoveredLengthMm > 0.0 &&
        result.recoveredHeightMm > 0.0 &&
        result.recoveredMeshMm > 0.0

    /** 是否触发兜底：非正常类即被兜底，供上层区分原样通过与回填修复。 */
    fun needsRecovery(result: BlankResult): Boolean = result.case != BlankCase.NORMAL

    /** 逐字段注记：分别说明长、高、目径回填后的取值，便于定位失真来源。 */
    fun fieldNotes(result: BlankResult): List<String> = listOf(
        "长=${result.recoveredLengthMm}",
        "高=${result.recoveredHeightMm}",
        "目=${result.recoveredMeshMm}"
    )

    /** 输入有限性预检：三维任一非有限即返回 false，供分类前快速分流。 */
    fun anyNotFinite(spec: BlankSpec): Boolean = !spec.lengthMm.isFinite() ||
        !spec.heightMm.isFinite() ||
        !spec.meshMm.isFinite()

    /** 极巨判定：任一维超上限即成立，独立成方法便于上层单独预检。 */
    fun isOversize(spec: BlankSpec): Boolean = spec.lengthMm > BlankLimits.MAX_DIM_MM ||
        spec.heightMm > BlankLimits.MAX_DIM_MM ||
        spec.meshMm > BlankLimits.MAX_MESH_MM

    /** 极微判定：任一维低于下限即成立，与极巨判定对称。 */
    fun isUndersize(spec: BlankSpec): Boolean = spec.lengthMm < BlankLimits.MIN_DIM_MM ||
        spec.heightMm < BlankLimits.MIN_DIM_MM ||
        spec.meshMm < BlankLimits.MIN_MESH_MM

    /** 风险档：正常为低风险，零高/负目为中风险，全 NaN 与极巨极微为高风险。为什么：按返修紧迫度分档，供质检卡片优先展示高风险条目。 */
    fun riskLevel(result: BlankResult): String = when (result.case) {
        BlankCase.NORMAL -> "低风险"
        BlankCase.ZERO_HEIGHT, BlankCase.NEGATIVE_MESH -> "中风险"
        else -> "高风险"
    }

    /** 修复确定性：除正常外各类回填值都有明确默认或边界，记为已确定。 */
    fun recoveryDetermined(result: BlankResult): Boolean =
        recoveredIsSafe(result) && result.note.isNotBlank()

    /** 失真来源定位：返回首个不合法字段名，供工艺日志追因。 */
    fun firstBadField(spec: BlankSpec): String = when {
        !spec.lengthMm.isFinite() -> "网长"
        !spec.heightMm.isFinite() -> "网高"
        !spec.meshMm.isFinite() -> "网目"
        spec.heightMm == 0.0 -> "网高"
        spec.meshMm < 0.0 -> "网目"
        isOversize(spec) -> "超上限"
        else -> "网身"
    }

    /** 回填前后落差：长、高、目径三者绝对差的最大值，落差越大修复越激进。 */
    fun recoveryGap(spec: BlankSpec, result: BlankResult): Double {
        val gapLength = kotlin.math.abs(spec.lengthMm - result.recoveredLengthMm)
        val gapHeight = kotlin.math.abs(spec.heightMm - result.recoveredHeightMm)
        val gapMesh = kotlin.math.abs(spec.meshMm - result.recoveredMeshMm)
        return max(gapLength, max(gapHeight, gapMesh))
    }

    /** 兜底结论摘要：类别加风险档，单行可读，供回执与日志留档。 */
    fun summary(result: BlankResult): String =
        "${result.case.label}｜${riskLevel(result)}"

    /** 回填值全正校验：三维回填值都必须大于零，与 recoveredIsSafe 同义入口。 */
    fun recoveredAllPositive(result: BlankResult): Boolean =
        result.recoveredLengthMm > 0.0 && result.recoveredHeightMm > 0.0 && result.recoveredMeshMm > 0.0

    /** 类别码值：返回枚举序号，供码值落库与对账。 */
    fun caseCode(result: BlankResult): Int = result.case.ordinal

    /** 修复备注：直接取结果注记，供日志逐条留档。 */
    fun recoveryNote(result: BlankResult): String = result.note

    /** 落差档位：落差小于一为轻修，小于十为中修，其余为重修。为什么：按修复强度分流返工，落差越大越需要人工复核。 */
    fun gapLevel(spec: BlankSpec, result: BlankResult): String {
        val gap = recoveryGap(spec, result)
        return when {
            gap < 1.0 -> "轻修"
            gap < 10.0 -> "中修"
            else -> "重修"
        }
    }

    /** 审计标签：类别、风险、落差档三段拼接，供流水线留痕。 */
    fun auditTag(spec: BlankSpec, result: BlankResult): String =
        "${result.case.label}/${riskLevel(result)}/${gapLevel(spec, result)}"

    /** 是否可原样放行：仅正常类放行，其余都需走兜底复检。 */
    fun passThrough(result: BlankResult): Boolean = result.case == BlankCase.NORMAL

    /** 是否空网身：与分类链首类对应，供空态卡片单独识别。 */
    fun isEmptyBody(result: BlankResult): Boolean = result.case == BlankCase.EMPTY_BODY

    /** 是否目径异常：负目与细目都属目径类问题，供工艺返工分组。 */
    fun meshIssue(result: BlankResult): Boolean =
        result.case == BlankCase.NEGATIVE_MESH || result.case == BlankCase.UNDERSIZE

    /** 维度异常判定：零高、超巨、极微都属网身尺寸问题。为什么：与目径类问题分开分组，供返工按网身/目径两条线派单。 */
    fun dimensionIssue(result: BlankResult): Boolean =
        result.case == BlankCase.ZERO_HEIGHT ||
            result.case == BlankCase.OVERSIZE ||
            result.case == BlankCase.UNDERSIZE

    /** 修复是否彻底：回填安全且落差档非重修，视为可交付兜底。 */
    fun recoveryAcceptable(result: BlankResult, spec: BlankSpec): Boolean =
        recoveredIsSafe(result) && gapLevel(spec, result) != "重修"

    /** 回填目径直取：供目径复检单独取值，避免穿透结果对象。 */
    fun recoveredMesh(result: BlankResult): Double = result.recoveredMeshMm

    /** 回填网长直取：供尺寸复检单独取值。 */
    fun recoveredLength(result: BlankResult): Double = result.recoveredLengthMm

    /** 回填网高直取：供尺寸复检单独取值。 */
    fun recoveredHeight(result: BlankResult): Double = result.recoveredHeightMm

    /** 输入外形文字：三维拼接成一行，留档原始入参。 */
    fun specText(spec: BlankSpec): String =
        "长=${spec.lengthMm} 高=${spec.heightMm} 目=${spec.meshMm}"
}
