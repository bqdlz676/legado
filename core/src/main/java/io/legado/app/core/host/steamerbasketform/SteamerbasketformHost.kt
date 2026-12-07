package io.legado.app.core.host.steamerbasketform

// 宿主件：只做校验、折算与状态迁移，不触碰平台 API；所有分支返回确定对象。

class SteamerbasketformHost {

    // 当前状态，初始为 Idle；同一份宿主实例可被事件重复驱动，结果幂等。
    private var state: FormState = FormState.Idle

    /** 读取当前状态的只读视图；不向外暴露可变引用。 */
    fun state(): FormState = state

    /** 笼径单项校验：先拦非数值，再拦上下限；返回 null 表示通过。 */
    private fun checkDiameter(diameterCm: Double): FormErrorCode? {
        // 笼径先判非数值：NaN/无穷在后续公式里会污染全部指标，必须最先拦截。
        if (diameterCm.isNaN() || diameterCm.isInfinite()) {
            return FormErrorCode.DIAMETER_NOT_A_NUMBER
        }
        // 笼径越界：负径、零径与超上限同属尺寸不可用，按范围错统一记。
        if (diameterCm < FormBounds.MIN_DIAMETER_CM ||
            diameterCm > FormBounds.MAX_DIAMETER_CM
        ) {
            return FormErrorCode.DIAMETER_OUT_OF_RANGE
        }
        return null
    }

    /** 笼高单项校验：顺序同笼径，避免 NaN 比较恒假绕过范围判断。 */
    private fun checkHeight(heightCm: Double): FormErrorCode? {
        if (heightCm.isNaN() || heightCm.isInfinite()) {
            return FormErrorCode.HEIGHT_NOT_A_NUMBER
        }
        if (heightCm < FormBounds.MIN_HEIGHT_CM ||
            heightCm > FormBounds.MAX_HEIGHT_CM
        ) {
            return FormErrorCode.HEIGHT_OUT_OF_RANGE
        }
        return null
    }

    /** 圈数单项校验：Int 无非数值，只判层位上下限。 */
    private fun checkLayers(layers: Int): FormErrorCode? {
        if (layers < FormBounds.MIN_LAYERS) {
            return FormErrorCode.LAYERS_NOT_A_NUMBER
        }
        if (layers > FormBounds.MAX_LAYERS) {
            return FormErrorCode.LAYERS_OUT_OF_RANGE
        }
        return null
    }

    /**
     * 校验入参并返回错误码；三项逐项短路，首个被拦截项即为返回码。
     * 返回 null 表示全部通过；拆分单项便于后续单独复测与替换阈值。
     */
    private fun validate(input: FormInput): FormErrorCode? {
        checkDiameter(input.diameterCm)?.let { return it }
        checkHeight(input.heightCm)?.let { return it }
        checkLayers(input.layers)?.let { return it }
        return null
    }

    /** 单层容积：圆柱体积 π·(d/2)²·h；半径先取半再平方，避免直径平方后重复放大。 */
    private fun volumePerLayer(diameterCm: Double, heightCm: Double): Double {
        val radius = diameterCm / 2.0
        return Math.PI * radius * radius * heightCm
    }

    /**
     * 需篾总长：围圈篾按每层周长 π·d 计；底盘径向篾按径长折算根数；
     * 顶盖一层另加一圈周长。层数参与乘法，不存在除法，天然无除零风险。
     */
    private fun bambooTotal(diameterCm: Double, layers: Int): Double {
        val circumference = Math.PI * diameterCm
        val baseRibs = FormBounds.BASE_RIB_PER_DM * (diameterCm / 10.0) * diameterCm
        val sideBamboo = layers * circumference
        val lidBamboo = circumference
        return sideBamboo + baseRibs + lidBamboo
    }

    /**
     * 蒸汽通量：上截面积 × 通透率 ÷ 层数；分母先夹到至少 1，
     * 即便上层误传零层也不会触发除零；通量随层数分摊递减。
     */
    private fun steamFlux(diameterCm: Double, layers: Int): Double {
        val radius = diameterCm / 2.0
        val area = Math.PI * radius * radius
        val divisor = if (layers < 1) 1 else layers
        return area * FormBounds.OPENNESS / divisor
    }

    /** 主入口：校验通过则折算三项指标并包成 Ready；否则包成 Invalid，绝不抛异常。 */
    fun compute(input: FormInput): FormResult {
        val code = validate(input)
        if (code != null) {
            // 非法分支：原因文字按错误码区分，原始入参随结果回显。
            val reason = when (code) {
                FormErrorCode.DIAMETER_NOT_A_NUMBER -> "笼径为 NaN 或无穷，无法构形"
                FormErrorCode.DIAMETER_OUT_OF_RANGE -> "笼径超出 ${FormBounds.MIN_DIAMETER_CM}–${FormBounds.MAX_DIAMETER_CM} cm"
                FormErrorCode.HEIGHT_NOT_A_NUMBER -> "笼高为 NaN 或无穷"
                FormErrorCode.HEIGHT_OUT_OF_RANGE -> "笼高超出 ${FormBounds.MIN_HEIGHT_CM}–${FormBounds.MAX_HEIGHT_CM} cm"
                FormErrorCode.LAYERS_NOT_A_NUMBER -> "圈数小于一层"
                FormErrorCode.LAYERS_OUT_OF_RANGE -> "圈数超过 ${FormBounds.MAX_LAYERS} 层"
                FormErrorCode.ZERO_DIVISION_GUARD -> "除零保护拦截"
            }
            return FormResult.Invalid(code, reason, input)
        }
        // 校验通过：依次算容积、篾长、通量，三项互不依赖，便于单项复测。
        val volume = volumePerLayer(input.diameterCm, input.heightCm)
        val bamboo = bambooTotal(input.diameterCm, input.layers)
        val flux = steamFlux(input.diameterCm, input.layers)
        return FormResult.Ready(
            diameterCm = input.diameterCm,
            heightCm = input.heightCm,
            layers = input.layers,
            volumePerLayer = volume,
            bambooTotal = bamboo,
            steamFlux = flux,
        )
    }

    /** 批量折算：逐项独立调用 compute，单项非法不影响其他项结果。 */
    fun computeAll(inputs: List<FormInput>): List<FormResult> = inputs.map { compute(it) }

    /**
     * 批次汇总：只累计 Ready 项的容积、篾长与通量；Invalid 项只计件数，
     * 不把非法指标混入合计，避免越界值拉偏均值。
     */
    fun summarizeAll(inputs: List<FormInput>): FormBatchSummary {
        var ready = 0
        var invalid = 0
        var volume = 0.0
        var bamboo = 0.0
        var flux = 0.0
        for (r in computeAll(inputs)) {
            when (r) {
                is FormResult.Ready -> {
                    ready += 1
                    volume += r.volumePerLayer
                    bamboo += r.bambooTotal
                    flux += r.steamFlux
                }
                is FormResult.Invalid -> invalid += 1
            }
        }
        return FormBatchSummary(ready, invalid, volume, bamboo, flux)
    }

    /** 事件驱动入口：按事件类型迁移状态；Reset 回到 Idle。 */
    fun handle(event: FormHostEvent): FormState {
        state = when (event) {
            is FormHostEvent.ComputeRequested -> when (val r = compute(event.input)) {
                is FormResult.Ready -> FormState.Resolved(r)
                is FormResult.Invalid -> FormState.Failed(r.errorCode, r.reason)
            }
            FormHostEvent.Reset -> FormState.Idle
        }
        return state
    }
}
