package io.legado.app.core.host.clothshoeform

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 鞋楦形制 Host：承接量体输入，完成合法性判定与三项工艺标量计算。
 * 为什么判定与计算放同一类：错误码口径必须和公式输入口径一致，拆开会导致校验与算法各说各话。
 * 适用条件：本类无状态、可并发调用；所有非法输入返回错误对象，禁止抛异常、禁止除零。
 */
class ClothshoeformHost {

    /**
     * 主入口：由量体记录算出形制标量。
     * 为什么先判有限性再判区间：NaN 参与比较会静默落进区间外分支，先挡掉才能给出确定错误码。
     * 适用条件：入参任意 Double 均可传入；非法情况一律返回带错误码的兜底结果。
     */
    fun judge(input: ClothshoeformInput): ClothshoeformResult {
        val code = validate(input)
        if (code != ClothshoeformError.OK) {
            // 错误分支统一兜底零值：调用方无需判空即可读取字段。
            return ClothshoeformResult(
                ok = false,
                errorCode = code,
                errorMessage = messageOf(code),
                upperAreaMm2 = 0.0,
                clothLayers = 0,
                stitchTotalMm = 0.0
            )
        }
        val area = upperArea(input.footLengthMm, input.footWidthMm)
        val layers = clothLayers(input.footLengthMm, input.lastGirthMm)
        val stitch = stitchLength(input.footLengthMm, input.footWidthMm)
        return ClothshoeformResult(
            ok = true,
            errorCode = ClothshoeformError.OK,
            errorMessage = "形制估算完成",
            upperAreaMm2 = area,
            clothLayers = layers,
            stitchTotalMm = stitch
        )
    }

    /**
     * 合法性判定：按 有限性 → 脚长 → 脚宽 → 楦围 → 一致性 的顺序短路返回。
     * 为什么顺序固定：前面的标量不合法时，后面的区间比较没有意义；短路也保证错误码唯一可归因。
     * 适用条件：返回 OK 即表示三项均可安全进入公式。
     */
    fun validate(input: ClothshoeformInput): Int {
        if (!input.footLengthMm.isFinite() ||
            !input.footWidthMm.isFinite() ||
            !input.lastGirthMm.isFinite()
        ) {
            // NaN 与正负无穷一律拒收，防止面积/层数出现非有限值。
            return ClothshoeformError.ERR_NAN
        }
        if (input.footLengthMm < ClothshoeformBounds.LENGTH_MIN ||
            input.footLengthMm > ClothshoeformBounds.LENGTH_MAX
        ) {
            return ClothshoeformError.ERR_LENGTH
        }
        if (input.footWidthMm < ClothshoeformBounds.WIDTH_MIN ||
            input.footWidthMm > ClothshoeformBounds.WIDTH_MAX
        ) {
            return ClothshoeformError.ERR_WIDTH
        }
        if (input.lastGirthMm < ClothshoeformBounds.GIRTH_MIN ||
            input.lastGirthMm > ClothshoeformBounds.GIRTH_MAX
        ) {
            return ClothshoeformError.ERR_GIRTH
        }
        // 一致性：围长至少要包过左右两侧脚掌，两倍脚宽是包拢的几何下界。
        if (input.lastGirthMm < input.footWidthMm * 2.0) {
            return ClothshoeformError.ERR_CONSISTENCY
        }
        return ClothshoeformError.OK
    }

    /**
     * 鞋面展开面积 = 脚掌投影面积 × 展开系数。
     * 为什么乘 1.28：平面布片隆起成拱弧后裁片要放出弧面余料，28% 为圆口布鞋常用放量。
     * 适用条件：常规圆口布鞋；异形尖帮、套楦鞋型需另立系数，不在本公式覆盖范围。
     */
    fun upperArea(footLengthMm: Double, footWidthMm: Double): Double {
        // 投影面积直接用脚长乘脚宽；入参合法性已由 validate 保证，此处不再重复除零防护。
        return footLengthMm * footWidthMm * ClothshoeformBounds.OPEN_FACTOR
    }

    /**
     * 需布层数 = ceil((脚长 + 楦围) / 折算基数)，再截断到 [LAYER_MIN, LAYER_MAX]。
     * 为什么用 ceil：层数只能整块叠压，多出半层也必须备足一层，不能向下取整导致薄底透底。
     * 适用条件：基数 60mm 为常值，除数恒正；截断保证层数始终落在工艺可纳区间内。
     */
    fun clothLayers(footLengthMm: Double, lastGirthMm: Double): Int {
        val raw = ceil((footLengthMm + lastGirthMm) / ClothshoeformBounds.LAYER_BASE_MM).toInt()
        return max(ClothshoeformBounds.LAYER_MIN, min(ClothshoeformBounds.LAYER_MAX, raw))
    }

    /**
     * 鞋底纳线总长 = 纵向纳线总长 + 横向纳线总长。
     * 为什么分两向：纳底呈十字网格，沿脚长方向一排线、沿脚宽方向一排线，缺一向都会脱底。
     * 适用条件：针距取常值 3mm；线数按宽度/长度均分后向上取整，边缘不满一针也补一针。
     */
    fun stitchLength(footLengthMm: Double, footWidthMm: Double): Double {
        val pitch = ClothshoeformBounds.STITCH_PITCH_MM
        // 纵向：沿脚长走线，线数由脚宽均分针距得到，每条线长近似脚长。
        val lengthWiseCount = ceil(footWidthMm / pitch).toInt()
        val lengthWiseTotal = lengthWiseCount * footLengthMm
        // 横向：沿脚宽走线，线数由脚长均分针距得到，每条线长近似脚宽。
        val widthWiseCount = ceil(footLengthMm / pitch).toInt()
        val widthWiseTotal = widthWiseCount * footWidthMm
        return lengthWiseTotal + widthWiseTotal
    }

    /**
     * 错误码转中文说明。
     * 为什么单独成方法：错误文案要进工艺单备注，集中维护避免 Host 与测试各写一版。
     * 适用条件：未知码值回退为通用描述，不返回 null。
     */
    fun messageOf(code: Int): String = when (code) {
        ClothshoeformError.OK -> "正常"
        ClothshoeformError.ERR_NAN -> "量体值含 NaN 或无穷大，无法换算"
        ClothshoeformError.ERR_LENGTH -> "脚长超出合法区间"
        ClothshoeformError.ERR_WIDTH -> "脚宽超出合法区间"
        ClothshoeformError.ERR_GIRTH -> "楦围超出合法区间"
        ClothshoeformError.ERR_CONSISTENCY -> "楦围包不住脚掌两侧，量体不自洽"
        else -> "未知形制错误"
    }

    /**
     * 结果一句话工艺注记。
     * 为什么提供注记方法：工艺单需要可读摘要，避免下游各自拼字符串造成口径不一。
     * 适用条件：错误结果返回错误码说明；正常结果给出面积、层数、纳线总长摘要。
     */
    fun describe(result: ClothshoeformResult): String {
        if (!result.ok) {
            return "拒收：${result.errorMessage}（码 ${result.errorCode}）"
        }
        return "鞋面 ${result.upperAreaMm2.toInt()}mm²，袼褙 ${result.clothLayers} 层，纳线 ${result.stitchTotalMm.toInt()}mm"
    }

    /**
     * 帮面裁片片数：一双鞋左右脚各一片，恒为 2。
     * 为什么单列常量方法：排料按片数发料，不能在 Host 外散落字面量 2。
     */
    fun pairPieceCount(): Int = ClothshoeformBounds.PAIR_PIECES

    /**
     * 鞋底压实厚度 = 层数 × 单层压实厚度。
     * 为什么按层厚相乘：袼褙干压后每层约 1.2mm，层数决定底厚，厚度又影响定型吃工。
     * 适用条件：层数已在合法区间内；入参非法时由调用方先走 judge。
     */
    fun soleThicknessMm(clothLayers: Int): Double = clothLayers * ClothshoeformBounds.LAYER_THICKNESS_MM

    /**
     * 五分制鞋码 = 脚长毫米数 ÷ 5。
     * 为什么用五分制：国内布鞋尺码按脚长每 5mm 进一档，便于与鞋楦号对照。
     * 适用条件：返回值取一位小数；脚长合法性由 validate 保证。
     */
    fun shoeSizeCode(footLengthMm: Double): Double = footLengthMm / 5.0

    /**
     * 鞋面用布克重 = 展开面积 × 面料面密度。
     * 为什么给克重：备料按重量发布，面积只够排裁片，克重才对应采购量。
     * 适用条件：面密度取常值 0.18g/1000mm²；厚绒面另算，不在此公式。
     */
    fun upperWeightGram(upperAreaMm2: Double): Double = upperAreaMm2 * ClothshoeformBounds.CLOTH_DENSITY

    /**
     * 帮口沿条长度 ≈ 鞋楦投影周长 = 2 × (脚长 + 脚宽)。
     * 为什么用周长近似：绱帮沿条要绕帮口一周，投影周长是最稳的下限估算。
     */
    fun bindingMm(footLengthMm: Double, footWidthMm: Double): Double =
        ClothshoeformBounds.BINDING_FACTOR * (footLengthMm + footWidthMm)

    /**
     * 围宽余量 = 楦围 − 2 × 脚宽。
     * 为什么单独算：余量为正说明包拢有余量，余量过小则鞋面绷紧，此值供试楦参考。
     */
    fun fitMarginMm(lastGirthMm: Double, footWidthMm: Double): Double =
        lastGirthMm - footWidthMm * 2.0

    /**
     * 单层布片面积 = 展开面积 ÷ 层数。
     * 为什么保留单层口径：备料时要按单层布片核对排版利用率，不能只看总面。
     */
    fun areaPerLayer(upperAreaMm2: Double, clothLayers: Int): Double {
        // 层数为工艺结果恒不小于下限，此处仍判一次避免极端调用除零。
        if (clothLayers <= 0) {
            return 0.0
        }
        return upperAreaMm2 / clothLayers
    }

    /**
     * 单校验脚长：供表单逐字段提示，不必等整单提交。
     * 为什么拆单字段校验：录入界面逐格纠错，整单校验要到提交才报，体验差。
     */
    fun validateLength(footLengthMm: Double): Int = when {
        !footLengthMm.isFinite() -> ClothshoeformError.ERR_NAN
        footLengthMm < ClothshoeformBounds.LENGTH_MIN || footLengthMm > ClothshoeformBounds.LENGTH_MAX ->
            ClothshoeformError.ERR_LENGTH
        else -> ClothshoeformError.OK
    }

    /** 单校验脚宽：口径与整单校验一致，避免两处区间漂移。 */
    fun validateWidth(footWidthMm: Double): Int = when {
        !footWidthMm.isFinite() -> ClothshoeformError.ERR_NAN
        footWidthMm < ClothshoeformBounds.WIDTH_MIN || footWidthMm > ClothshoeformBounds.WIDTH_MAX ->
            ClothshoeformError.ERR_WIDTH
        else -> ClothshoeformError.OK
    }

    /** 单校验楦围：口径与整单校验一致。 */
    fun validateGirth(lastGirthMm: Double): Int = when {
        !lastGirthMm.isFinite() -> ClothshoeformError.ERR_NAN
        lastGirthMm < ClothshoeformBounds.GIRTH_MIN || lastGirthMm > ClothshoeformBounds.GIRTH_MAX ->
            ClothshoeformError.ERR_GIRTH
        else -> ClothshoeformError.OK
    }

    /**
     * 生成单件报价记录：把 Host 已算好的标量折算成备料参数包。
     * 为什么集中装配：报价字段多，散在调用方拼装容易漏项。
     */
    fun buildQuote(input: ClothshoeformInput, result: ClothshoeformResult): ClothshoeformQuote {
        val thickness = soleThicknessMm(result.clothLayers)
        val weight = upperWeightGram(result.upperAreaMm2)
        val binding = bindingMm(input.footLengthMm, input.footWidthMm)
        return ClothshoeformQuote(
            sizeCode = shoeSizeCode(input.footLengthMm),
            thicknessMm = thickness,
            weightGram = weight,
            bindingMm = binding,
            fitMarginMm = fitMarginMm(input.lastGirthMm, input.footWidthMm),
            areaPerLayerMm2 = areaPerLayer(result.upperAreaMm2, result.clothLayers)
        )
    }

    /**
     * 单件排料损耗面积：展开面积按 8% 估边料。
     * 为什么单独给损耗：净面积够用不等于排料够用，损耗量要单独领料。
     */
    fun pieceWasteMm2(upperAreaMm2: Double): Double =
        upperAreaMm2 * ClothshoeformBounds.WASTE_RATIO

    /**
     * 单层纳线长度：总纳线除以层数，供核对每层针脚密度。
     */
    fun stitchPerLayer(stitchTotalMm: Double, clothLayers: Int): Double {
        if (clothLayers <= 0) {
            return 0.0
        }
        return stitchTotalMm / clothLayers
    }

    /**
     * 是否厚底：层数达到厚底档阈值即判厚底。
     * 为什么单列标记：排产要把厚底单拣出来绱帮定型，薄底可先走纳底线。
     */
    fun isThickSole(clothLayers: Int): Boolean =
        clothLayers >= ClothshoeformBounds.THICK_SOLE_LAYER

    /** 鞋码文案：五分制码数保留一位小数，供工艺单标注。 */
    fun sizeLabel(footLengthMm: Double): String = "鞋码 ${shoeSizeCode(footLengthMm)} 码"
}
