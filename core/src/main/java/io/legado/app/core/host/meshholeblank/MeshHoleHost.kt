package io.legado.app.core.host.meshholeblank

/** 六种兜底宿主：分类→规范化→修补标记，无状态、不抛异常、不返回 null。 */
class MeshHoleHost {

    private val spec = MeshHoleSpec

    /**
     * 分类主入口：按 ALL_NAN→空框→零目→负径→超上限→低于下限顺序判定。
     * 优先级写死：先归整体缺失，再归几何非法，最后归区间越界，避免一参多类。
     */
    fun classify(input: MeshHoleInput): MeshHoleKind {
        if (input.allNaN()) return MeshHoleKind.ALL_NAN
        if (input.diameterMm == 0.0 && input.depthMm == 0.0) return MeshHoleKind.EMPTY_FRAME
        if (input.meshPerInch == 0.0) return MeshHoleKind.ZERO_MESH
        if (input.diameterMm < 0.0) return MeshHoleKind.NEGATIVE_DIAMETER
        if (overLimit(input)) return MeshHoleKind.OVER_LIMIT
        if (underLimit(input)) return MeshHoleKind.UNDER_LIMIT
        return MeshHoleKind.NORMAL
    }

    /** 超上限判定：任一有限参数超过工艺上限即归超上限。 */
    private fun overLimit(input: MeshHoleInput): Boolean {
        return input.diameterMm > spec.DIAMETER_MAX_MM ||
            input.depthMm > spec.DEPTH_MAX_MM ||
            input.meshPerInch > spec.MESH_MAX
    }

    /** 低于下限判定：有限正参数低于下限，或残留 NaN（单参缺失）归入本类兜底。 */
    private fun underLimit(input: MeshHoleInput): Boolean {
        if (input.diameterMm.isNaN() || input.depthMm.isNaN() || input.meshPerInch.isNaN()) return true
        return input.diameterMm < spec.DIAMETER_MIN_MM ||
            input.depthMm < spec.DEPTH_MIN_MM ||
            input.meshPerInch < spec.MESH_MIN
    }

    /** 直径规范化：非法值（NaN/非正/越界）回落兜底直径并打修补标记。 */
    private fun normalizeDiameter(value: Double): Pair<Double, Boolean> {
        val valid = value.isFinite() &&
            value >= spec.DIAMETER_MIN_MM &&
            value <= spec.DIAMETER_MAX_MM
        return if (valid) value to false else spec.FALLBACK_DIAMETER_MM to true
    }

    /** 深度规范化：口径与直径一致，兜底深度取常规筛深。 */
    private fun normalizeDepth(value: Double): Pair<Double, Boolean> {
        val valid = value.isFinite() &&
            value >= spec.DEPTH_MIN_MM &&
            value <= spec.DEPTH_MAX_MM
        return if (valid) value to false else spec.FALLBACK_DEPTH_MM to true
    }

    /** 目数规范化：零、负、NaN、越界均回落兜底目数 24。 */
    private fun normalizeMesh(value: Double): Pair<Double, Boolean> {
        val valid = value.isFinite() &&
            value >= spec.MESH_MIN &&
            value <= spec.MESH_MAX
        return if (valid) value to false else spec.FALLBACK_MESH to true
    }

    /** 兜底主入口：分类后逐字段规范化，输出确定结果；任何分支都有对象返回。 */
    fun resolve(input: MeshHoleInput): MeshHoleResult {
        val kind = classify(input)
        val (diameter, dPatch) = normalizeDiameter(input.diameterMm)
        val (depth, depPatch) = normalizeDepth(input.depthMm)
        val (mesh, mPatch) = normalizeMesh(input.meshPerInch)
        return MeshHoleResult(
            input,
            kind,
            diameter,
            depth,
            mesh,
            PatchFlags(dPatch, depPatch, mPatch)
        )
    }

    /** 批量口径：逐条 resolve，宿主无状态，重复调用结果一致（幂等）。 */
    fun resolveAll(inputs: List<MeshHoleInput>): List<MeshHoleResult> =
        inputs.map { resolve(it) }

    /** 兜底一：空筛框，直径深度双零，目数同步清零表示未编。 */
    fun fromEmpty(): MeshHoleResult = resolve(MeshHoleInput(0.0, 0.0, 0.0))

    /** 兜底二：零目数，框体尺寸正常但筛面无孔。 */
    fun fromZeroMesh(): MeshHoleResult = resolve(MeshHoleInput(300.0, 45.0, 0.0))

    /** 兜底三：负筛径，几何不成立，直径取负值触发归类。 */
    fun fromNegativeDiameter(): MeshHoleResult = resolve(MeshHoleInput(-50.0, 45.0, 24.0))

    /** 兜底四：参数全 NaN，三参同时缺失，整体走兜底常量。 */
    fun fromAllNaN(): MeshHoleResult =
        resolve(MeshHoleInput(Double.NaN, Double.NaN, Double.NaN))

    /** 兜底五：极巨入参，三参同时超上限，触发超上限归类。 */
    fun fromHuge(): MeshHoleResult = resolve(MeshHoleInput(5000.0, 400.0, 500.0))

    /** 兜底六：极微入参，三参同时低于下限，触发低于下限归类。 */
    fun fromTiny(): MeshHoleResult = resolve(MeshHoleInput(1.0, 2.0, 0.5))

    /** 六类兜底齐全性检查：除 NORMAL 外六类是否都被本批覆盖。 */
    fun allKindsCovered(results: List<MeshHoleResult>): Boolean {
        val present = results.map { it.kind }.toSet()
        return MeshHoleKind.values().filter { it != MeshHoleKind.NORMAL }.all { present.contains(it) }
    }

    /** 非法字段名清单：逐字段判断是否需要兜底，返回字段名供追溯。 */
    fun invalidFieldNames(input: MeshHoleInput): List<String> {
        val names = mutableListOf<String>()
        if (normalizeDiameter(input.diameterMm).second) names.add("diameter")
        if (normalizeDepth(input.depthMm).second) names.add("depth")
        if (normalizeMesh(input.meshPerInch).second) names.add("mesh")
        return names
    }

    /** 被修补字段名清单：从结果修补标记反推，口径与规范化一致。 */
    fun patchedFieldNames(result: MeshHoleResult): List<String> {
        val names = mutableListOf<String>()
        if (result.patches.diameterPatched) names.add("diameter")
        if (result.patches.depthPatched) names.add("depth")
        if (result.patches.meshPatched) names.add("mesh")
        return names
    }

    /** 归类标签直取：对外输出中文标签，避免调用方直接暴露枚举名。 */
    fun classifyLabel(input: MeshHoleInput): String = classify(input).label

    /** 兜底常量快照：返回三参默认值，供报表与测试对照规范化口径。 */
    fun fallbackSnapshot(): Triple<Double, Double, Double> =
        Triple(spec.FALLBACK_DIAMETER_MM, spec.FALLBACK_DEPTH_MM, spec.FALLBACK_MESH)

    /** 二次兜底稳定性：已规范化结果再走一次兜底，归类与取值不得再变。 */
    fun recheckStable(result: MeshHoleResult): Boolean {
        val second = resolve(result.input)
        return result.kind == second.kind &&
            result.normalizedDiameterMm == second.normalizedDiameterMm &&
            result.normalizedDepthMm == second.normalizedDepthMm &&
            result.normalizedMesh == second.normalizedMesh
    }
}
