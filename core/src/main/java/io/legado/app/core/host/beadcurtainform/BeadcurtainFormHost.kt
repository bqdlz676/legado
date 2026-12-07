package io.legado.app.core.host.beadcurtainform

// 宿主件：把规格动作折叠成状态，校验与几何计算都收敛在这里。
// 只输出 State 与 Action，不直接暴露可变内部字段；纯 JVM，无平台依赖。

/**
 * 帘格宿主。
 * 为什么宿主持有状态而不是纯函数：界面链路需要连续两次动作之间保留当前结果，
 * 同时复位动作要能回到空态；状态折叠规则与 Model 中的 sealed 定义一一对应。
 */
class BeadcurtainFormHost {

    // 当前状态，初始为空态；外部只能通过 act 观察到状态，不能直接改写
    private var state: BeadcurtainFormState = BeadcurtainFormState.Idle

    /** 读取当前状态快照，返回 sealed 状态本身（不可变）。 */
    fun state(): BeadcurtainFormState = state

    /**
     * 动作入口：SetSpec 触发复算，Reset 回空态。
     * when 分支两条语句以上一律加花括号，避免 Kotlin 单语句分支吞掉赋值。
     */
    fun act(action: BeadcurtainFormAction): BeadcurtainFormState {
        return when (action) {
            is BeadcurtainFormAction.SetSpec -> {
                state = compute(action.spec)
                state
            }
            BeadcurtainFormAction.Reset -> {
                state = BeadcurtainFormState.Idle
                state
            }
        }
    }

    /**
     * 对外复算入口：先校验，合法才走几何；非法返回 Failed 状态，不抛异常。
     * 适用条件：任何来源的规格都先经过本方法，不允许绕过校验直接构造 Result。
     */
    fun compute(spec: BeadcurtainFormSpec): BeadcurtainFormState {
        val err = validate(spec)
        return if (err == BeadcurtainFormErr.OK) {
            BeadcurtainFormState.Computed(spec, geometry(spec))
        } else {
            BeadcurtainFormState.Failed(spec, err)
        }
    }

    /**
     * 校验规格，返回首个命中的错误码。
     * 判定顺序：先拦浮点脏值（NaN/无穷），再拦非正数，最后看格数；
     * 为什么先脏值后数值：NaN 参与比较会全部失效，必须在大小判断之前排除。
     */
    fun validate(spec: BeadcurtainFormSpec): BeadcurtainFormErr {
        val all = validateAll(spec)
        return if (all.isEmpty()) BeadcurtainFormErr.OK else all.first()
    }

    /**
     * 全量校验：收集所有命中的错误码，不提前短路。
     * 为什么需要全量口径：界面表单要一次标红全部错误项，只返回首项会漏提示；
     * 首项口径仍由 validate 保留，供状态机快速判定是否合法。
     */
    fun validateAll(spec: BeadcurtainFormSpec): List<BeadcurtainFormErr> {
        val issues = mutableListOf<BeadcurtainFormErr>()
        if (isDirty(spec.widthCm) || isDirty(spec.heightCm)) {
            issues.add(BeadcurtainFormErr.SIZE_NAN)
        }
        if (!isDirty(spec.widthCm) && spec.widthCm <= 0.0) {
            issues.add(BeadcurtainFormErr.WIDTH_NON_POSITIVE)
        }
        if (!isDirty(spec.heightCm) && spec.heightCm <= 0.0) {
            issues.add(BeadcurtainFormErr.HEIGHT_NON_POSITIVE)
        }
        if (spec.cols <= 0) {
            issues.add(BeadcurtainFormErr.COLS_NON_POSITIVE)
        }
        if (spec.rows <= 0) {
            issues.add(BeadcurtainFormErr.ROWS_NON_POSITIVE)
        }
        return issues
    }

    /**
     * 派生几何量：合法规格下先算单格尺寸与密度，供结果与标注复用。
     * 计算口径：
     * 1. 单格宽 = 整幅宽 / 横向格数，单格高 = 整幅高 / 纵向格数；
     * 2. 净透光宽/高 = 单格尺寸减去线材占位直径，截断到 0，避免负面积；
     * 3. 密度 = 总格数 / 整幅面积，反映格面疏密。
     */
    internal fun derive(spec: BeadcurtainFormSpec): BeadcurtainFormDerived {
        val cellW = spec.widthCm / spec.cols
        val cellH = spec.heightCm / spec.rows
        val cellArea = cellW * cellH
        val clearW = (cellW - BeadcurtainFormConstants.WIRE_DIAMETER_CM).coerceAtLeast(0.0)
        val clearH = (cellH - BeadcurtainFormConstants.WIRE_DIAMETER_CM).coerceAtLeast(0.0)
        val gridArea = spec.widthCm * spec.heightCm
        val density = if (gridArea >= BeadcurtainFormConstants.MIN_CELL_AREA_CM2) {
            (spec.cols.toDouble() * spec.rows.toDouble()) / gridArea
        } else {
            0.0
        }
        return BeadcurtainFormDerived(cellW, cellH, cellArea, clearW, clearH, density)
    }

    /**
     * 几何计算：把派生量折叠成对外结果。
     * 透光率 = 净透光面积 / 单格总面积；遮蔽比 = 1 - 透光率。
     * 为什么线材占位按直径扣减：帘线在两个方向都占尺寸，净透光口是内缩后的矩形，
     * 这是室内注记口径，不做透视与重叠修正。
     */
    internal fun geometry(spec: BeadcurtainFormSpec): BeadcurtainFormResult {
        val d = derive(spec)
        val clearArea = d.clearWidthCm * d.clearHeightCm
        val transparency = if (d.cellAreaCm2 >= BeadcurtainFormConstants.MIN_CELL_AREA_CM2) {
            (clearArea / d.cellAreaCm2).coerceIn(0.0, 1.0)
        } else {
            // 退化格：面积小到浮点噪声量级，透光率记 0，防止除零与噪声比
            0.0
        }
        val occlusion = (1.0 - transparency).coerceIn(0.0, 1.0)
        val gridArea = spec.widthCm * spec.heightCm
        return BeadcurtainFormResult(
            cellWidthCm = d.cellWidthCm,
            cellHeightCm = d.cellHeightCm,
            cellAreaCm2 = d.cellAreaCm2,
            gridAreaCm2 = gridArea,
            densityPerCm2 = d.densityPerCm2,
            transparency = transparency,
            occlusion = occlusion,
            label = labelFor(d.densityPerCm2),
            err = BeadcurtainFormErr.OK
        )
    }

    /**
     * 按密度落疏密档。
     * 边界归属写死：密度恰等于 SPARSE_DENSITY 归 SPARSE，恰等于 DENSE_DENSITY 归 DENSE；
     * 区间左闭右开，与遮蔽阶口径保持同一套归属约定，避免界面两套解释。
     */
    fun labelFor(density: Double): BeadcurtainFormLabel {
        return when {
            density <= BeadcurtainFormConstants.SPARSE_DENSITY -> BeadcurtainFormLabel.SPARSE
            density >= BeadcurtainFormConstants.DENSE_DENSITY -> BeadcurtainFormLabel.DENSE
            else -> BeadcurtainFormLabel.EVEN
        }
    }

    /**
     * 生成一句中文注记，供界面直接展示。
     * 为什么注记在宿主内生成：口径文案与数值计算同源，避免界面各写一套导致措辞漂移；
     * 文案只做拼接，不做二次数值判断。
     */
    fun describe(result: BeadcurtainFormResult): String {
        val labelText = when (result.label) {
            BeadcurtainFormLabel.SPARSE -> "稀疏"
            BeadcurtainFormLabel.EVEN -> "匀称"
            BeadcurtainFormLabel.DENSE -> "细密"
        }
        val percent = (result.transparency * 100.0).toInt()
        return "单格${"%.1f".format(result.cellAreaCm2)}cm²，透光约${percent}%，格面${labelText}"
    }

    /** 判断浮点值是否为脏值：NaN 或正负无穷。 */
    private fun isDirty(value: Double): Boolean {
        return value.isNaN() || value.isInfinite()
    }

    /** 整幅面积是否超过极巨上限；超上限不拒绝计算，只做标注。 */
    fun isOversized(spec: BeadcurtainFormSpec): Boolean {
        return area(spec) > BeadcurtainFormConstants.MAX_AREA_CM2
    }

    /** 整幅面积（cm²）。抽成方法便于校验、标注与统计复用同一口径。 */
    fun area(spec: BeadcurtainFormSpec): Double {
        return spec.widthCm * spec.heightCm
    }

    /** 总格数（Long 口径）：Int 相乘先转 Long，避免格数乘积溢出 Int 范围。 */
    fun totalCells(spec: BeadcurtainFormSpec): Long {
        return spec.cols.toLong() * spec.rows.toLong()
    }
}
