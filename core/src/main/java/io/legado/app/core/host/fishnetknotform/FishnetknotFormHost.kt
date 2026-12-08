package io.legado.app.core.host.fishnetknotform

import kotlin.math.floor

/**
 * 网身形制宿主：接收规格，先做有限性与边界校验，全部通过后再推算目数、耗线与面积。
 * 设计要点：任何非法入参都返回 FormState.Failed 错误码，绝不抛异常；
 * 除法前先确认目径为正，从根上杜绝除零；边界值与常量口径见 FormLimits。
 */
class FishnetknotFormHost(
    private val maxLengthMm: Double = FormLimits.MAX_DIM_MM,
    private val maxHeightMm: Double = FormLimits.MAX_DIM_MM,
    private val minMeshMm: Double = FormLimits.MIN_MESH_MM,
    private val maxMeshMm: Double = FormLimits.MAX_MESH_MM
) {

    /**
     * 形制推算入口。
     * 校验顺序：先有限性（NaN/无穷），再正负，再上下限；
     * 理由：NaN 参与比较会得到假结果，必须最先排除，否则后续正负判断会被绕过。
     */
    fun evaluate(spec: FormSpec): FormState {
        val finiteCode = checkFinite(spec)
        if (finiteCode != null) {
            return FormState.Failed(finiteCode, reasonOf(finiteCode))
        }
        val signCode = checkPositive(spec)
        if (signCode != null) {
            return FormState.Failed(signCode, reasonOf(signCode))
        }
        val boundCode = checkBounds(spec)
        if (boundCode != null) {
            return FormState.Failed(boundCode, reasonOf(boundCode))
        }
        return FormState.Ready(compute(spec))
    }

    /** 有限性检查：NaN 与无穷大都不能进入几何推算。 */
    private fun checkFinite(spec: FormSpec): FormErrorCode? {
        if (!spec.lengthMm.isFinite()) return FormErrorCode.LengthNotFinite
        if (!spec.heightMm.isFinite()) return FormErrorCode.HeightNotFinite
        if (!spec.meshMm.isFinite()) return FormErrorCode.MeshNotFinite
        return null
    }

    /** 正负检查：三维度非正（零或负）先拦截；目径非正此处拦截，避免后面除以零。 */
    private fun checkPositive(spec: FormSpec): FormErrorCode? {
        if (isNonPositive(spec.lengthMm)) return FormErrorCode.LengthNonPositive
        if (isNonPositive(spec.heightMm)) return FormErrorCode.HeightNonPositive
        if (isNonPositive(spec.meshMm)) return FormErrorCode.MeshNonPositive
        return null
    }

    /** 非正判定：零与负都归非正层；介于零与下限之间的越界值另由 checkBounds 收口。 */
    private fun isNonPositive(value: Double): Boolean = value <= 0.0

    /** 上下限检查：长高对照维度下限/上限，目径对照细目/粗目双边界；恰等于边界值收下。 */
    private fun checkBounds(spec: FormSpec): FormErrorCode? {
        if (spec.lengthMm < FormLimits.MIN_DIM_MM) return FormErrorCode.LengthOverLimit
        if (spec.heightMm < FormLimits.MIN_DIM_MM) return FormErrorCode.HeightOverLimit
        if (spec.lengthMm > maxLengthMm) return FormErrorCode.LengthOverLimit
        if (spec.heightMm > maxHeightMm) return FormErrorCode.HeightOverLimit
        if (spec.meshMm > maxMeshMm) return FormErrorCode.MeshOverLimit
        if (spec.meshMm < minMeshMm) return FormErrorCode.MeshBelowLimit
        return null
    }

    /** 几何推算：校验全过后执行，所有除法已由目径为正背书。 */
    private fun compute(spec: FormSpec): FormResult {
        val alongLength = floor(spec.lengthMm / spec.meshMm).toLong()
        val alongHeight = floor(spec.heightMm / spec.meshMm).toLong()
        val meshTotal = alongLength * alongHeight

        val linePerMesh = FormLimits.MESH_SIDES * spec.meshMm +
            FormLimits.KNOT_ALLOWANCE_RATIO * spec.meshMm
        val borderLine = 2.0 * (spec.lengthMm + spec.heightMm)
        val lineTotal = meshTotal * linePerMesh + borderLine

        val area = spec.lengthMm * spec.heightMm
        val occupiedArea = alongLength * spec.meshMm * alongHeight * spec.meshMm
        val fillRatio = if (area > 0.0) occupiedArea / area else 0.0

        return FormResult(
            lengthMm = spec.lengthMm,
            heightMm = spec.heightMm,
            meshMm = spec.meshMm,
            meshAlongLength = alongLength,
            meshAlongHeight = alongHeight,
            meshTotal = meshTotal,
            linePerMeshMm = linePerMesh,
            borderLineMm = borderLine,
            lineTotalMm = lineTotal,
            areaMm2 = area,
            fillRatio = fillRatio
        )
    }

    /** 错误码到中文注记的映射：码值稳定，文字只作展示，不上屏参与决策。 */
    private fun reasonOf(code: FormErrorCode): String = when (code) {
        FormErrorCode.LengthNotFinite -> "网长不是有限数值"
        FormErrorCode.HeightNotFinite -> "网高不是有限数值"
        FormErrorCode.MeshNotFinite -> "网目尺寸不是有限数值"
        FormErrorCode.LengthNonPositive -> "网长必须为正"
        FormErrorCode.HeightNonPositive -> "网高必须为正"
        FormErrorCode.MeshNonPositive -> "网目尺寸必须为正"
        FormErrorCode.LengthOverLimit -> "网长不在工艺尺寸区间内（低于下限或超出上限）"
        FormErrorCode.HeightOverLimit -> "网高不在工艺尺寸区间内（低于下限或超出上限）"
        FormErrorCode.MeshOverLimit -> "网目尺寸超出粗目上限"
        FormErrorCode.MeshBelowLimit -> "网目尺寸低于细目下限"
    }

    /** 便捷判定：规格是否可进入推算，供上层做预筛，不改变状态机本身。 */
    fun isAcceptable(spec: FormSpec): Boolean = evaluate(spec) is FormState.Ready

    /**
     * 估算结节总数：每目打一结，上下纲各按目距减半补纲结。
     * 适用条件：结果已通过校验；结节数只作备料估算，不参与形制判码。
     */
    fun knotCount(result: FormResult): Long =
        result.meshTotal + result.meshAlongLength + result.meshAlongHeight

    /** 长向余料：网长减已排目面，不足一目形成的边料长度。 */
    fun lengthRemainderMm(result: FormResult): Double =
        result.lengthMm - result.meshAlongLength * result.meshMm

    /** 高向余料：网高减已排目面，与长向余料共同衡量裁剪损耗。 */
    fun heightRemainderMm(result: FormResult): Double =
        result.heightMm - result.meshAlongHeight * result.meshMm

    /** 目内线占总耗线比例：衡量用料中结节网片与纲线的结构占比。 */
    fun meshLineRatio(result: FormResult): Double {
        if (result.lineTotalMm <= 0.0) return 0.0
        val meshLine = result.meshTotal * result.linePerMeshMm
        return meshLine / result.lineTotalMm
    }

    /** 纲线占总耗线比例：与目内线占比互补，用于评估纲绳用料轻重。 */
    fun borderLineRatio(result: FormResult): Double {
        if (result.lineTotalMm <= 0.0) return 0.0
        return result.borderLineMm / result.lineTotalMm
    }

    /** 目面密度：每平方毫米网身排下的目数，目越密密度越高。 */
    fun meshDensity(result: FormResult): Double {
        if (result.areaMm2 <= 0.0) return 0.0
        return result.meshTotal.toDouble() / result.areaMm2
    }

    /**
     * 两张网身粗排：先比目数，目数相同再比耗线量。
     * 适用条件：用于列表内形制对比，不改变任一方结果。
     */
    fun compareByCapacity(left: FormResult, right: FormResult): Int {
        val byMesh = left.meshTotal.compareTo(right.meshTotal)
        if (byMesh != 0) return byMesh
        return left.lineTotalMm.compareTo(right.lineTotalMm)
    }

    /** 目面实占面积：长向目数乘目径，再乘高向目数乘目径，衡量网片覆盖。 */
    fun occupiedAreaMm2(result: FormResult): Double =
        result.meshAlongLength * result.meshMm * result.meshAlongHeight * result.meshMm

    /** 裁剪损耗率：一名一减填充率，余料越多损耗越高，落在 0–1。 */
    fun wasteRatio(result: FormResult): Double = 1.0 - result.fillRatio

    /** 估算线径：按目径的固定比例折算，线径随目径同步放大，仅作备料参考。 */
    fun estimateLineThicknessMm(meshMm: Double): Double = meshMm * 0.02

    /**
     * 用料束数：总耗线按标准线束长度拆分，向上取整，不足一束按一束计。
     * 适用条件：备料估算；线束长度由调用方给默认值，不可为零。
     */
    fun bundleCount(lineTotalMm: Double, bundleMm: Double = 10_000.0): Long {
        if (bundleMm <= 0.0) return 0L
        val raw = lineTotalMm / bundleMm
        return kotlin.math.ceil(raw).toLong()
    }

    /** 长向是否恰好排满：余料为零即满排，否则留有边料。 */
    fun lengthFitsExactly(result: FormResult): Boolean =
        lengthRemainderMm(result) <= 1e-9

    /** 高向是否恰好排满：与长向满排判定对称。 */
    fun heightFitsExactly(result: FormResult): Boolean =
        heightRemainderMm(result) <= 1e-9

    /** 双向往满排：长、高同时无余料才算满排，用于判断裁片利用率上限。 */
    fun fitsExactly(result: FormResult): Boolean =
        lengthFitsExactly(result) && heightFitsExactly(result)

    /** 排目列数：即长向目数，供排目表按列展开。 */
    fun columns(result: FormResult): Long = result.meshAlongLength

    /** 排目行数：即高向目数，供排目表按行展开。 */
    fun rows(result: FormResult): Long = result.meshAlongHeight

    /** 边角余料面积：名义面积减目面实占，量纲平方毫米。 */
    fun wasteAreaMm2(result: FormResult): Double =
        result.areaMm2 - occupiedAreaMm2(result)

    /** 组装备料排程：汇总结节、线束、损耗与满排结论，一次取齐供卡片展示。 */
    fun buildSchedule(result: FormResult): FormSchedule = FormSchedule(
        knotCount = knotCount(result),
        bundleCount = bundleCount(result.lineTotalMm),
        wasteRatio = wasteRatio(result),
        fitsExactly = fitsExactly(result)
    )

    /** 单目用线占目径倍数：四边加结节余量后的折算系数，便于线径反推。 */
    fun linePerMeshFactor(): Double = FormLimits.MESH_SIDES + FormLimits.KNOT_ALLOWANCE_RATIO
}
