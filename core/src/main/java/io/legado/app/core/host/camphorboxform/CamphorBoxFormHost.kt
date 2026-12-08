package io.legado.app.core.host.camphorboxform

import kotlin.math.max
import kotlin.math.min

/**
 * 樟木箱—形制计算 Host。
 * 职责：先做有限性与边界校验，再按六面下料口径算面积、内净容积与折算材积。
 * 设计约束：越界一律返回错误码对象，不抛异常；全程不做除法，天然无除零风险。
 */
object CamphorBoxFormHost {

    /** 最小可加工边长：低于此值视为不可用料，防止凑出无意义的薄片箱体。 */
    const val MIN_DIM = 1.0
    /** 最大下料边长：超此值按越界退回，避免极巨参数把面积算成天文数字。 */
    const val MAX_DIM = 10000.0
    /** 板厚下限：低于此值结构上无法榫合。 */
    const val MIN_THICKNESS = 0.1
    /** 板厚上限：与边长上限同口径，单独设限便于将来按木料规格调整。 */
    const val MAX_THICKNESS = 50.0
    /** 开料损耗率：锯路、剔槽与瑕疵剔除的综合折损，材积按此比例上浮。 */
    const val WASTE_RATIO = 0.08

    /** 主入口：输入形制，返回计算结果或错误码对象；校验与下料口径只此一处，录入侧不另造上下限，避免同参数算出两套面积。 */
    fun evaluate(input: CamphorBoxFormInput): CamphorBoxFormResult {
        if (!input.allFinite()) {
            return CamphorBoxFormResult.invalid(
                CamphorBoxFormResult.ERR_NON_FINITE,
                "入参含 NaN 或无穷大，无法计算箱体形制"
            )
        }
        val lengthCheck = checkSide(input.length, "箱长")
        if (lengthCheck != null) return lengthCheck
        val widthCheck = checkSide(input.width, "箱宽")
        if (widthCheck != null) return widthCheck
        val heightCheck = checkSide(input.height, "箱高")
        if (heightCheck != null) return heightCheck
        val thicknessCheck = checkThickness(input.thickness)
        if (thicknessCheck != null) return thicknessCheck

        // 板厚必须小于最短边长的一半，否则左右/前后板叠完后内净尺寸非正。
        val shortest = min(min(input.length, input.width), input.height)
        if (input.thickness >= shortest / 2.0) {
            return CamphorBoxFormResult.invalid(
                CamphorBoxFormResult.ERR_TOO_THICK,
                "板厚 ${input.thickness} 已达或超过最短边长 $shortest 的一半，内净尺寸非正"
            )
        }

        return buildResult(input)
    }

    /** 边长口径校验：有限性已在主入口过掉，这里只判上下限与非正。 */
    private fun checkSide(value: Double, label: String): CamphorBoxFormResult? {
        if (value <= 0.0 || value < MIN_DIM || value > MAX_DIM) {
            val code = when (label) {
                "箱宽" -> CamphorBoxFormResult.ERR_WIDTH
                "箱高" -> CamphorBoxFormResult.ERR_HEIGHT
                else -> CamphorBoxFormResult.ERR_LENGTH
            }
            return CamphorBoxFormResult.invalid(code, "$label $value 越界（合法区间 $MIN_DIM–$MAX_DIM）")
        }
        return null
    }

    /** 板厚校验：非正、薄于下限、厚于上限分别退回不同信息。 */
    private fun checkThickness(value: Double): CamphorBoxFormResult? {
        if (value <= 0.0 || value < MIN_THICKNESS || value > MAX_THICKNESS) {
            return CamphorBoxFormResult.invalid(
                CamphorBoxFormResult.ERR_THICKNESS,
                "板厚 $value 越界（合法区间 $MIN_THICKNESS–$MAX_THICKNESS）"
            )
        }
        return null
    }

    /** 合法分支：逐面算面积、内净尺寸、容积与材积。 */
    private fun buildResult(input: CamphorBoxFormInput): CamphorBoxFormResult {
        val topArea = input.length * input.width
        val bottomArea = input.length * input.width
        val frontArea = input.length * input.height
        val backArea = input.length * input.height
        val leftArea = input.width * input.height
        val rightArea = input.width * input.height
        val totalPanelArea = topArea + bottomArea + frontArea + backArea + leftArea + rightArea

        // 内净口径：四面围板各占一板厚，上下盖再各占一板厚，故三边各扣 2T。
        val innerLength = input.length - 2.0 * input.thickness
        val innerWidth = input.width - 2.0 * input.thickness
        val innerHeight = input.height - 2.0 * input.thickness
        val innerVolume = innerLength * innerWidth * innerHeight

        // 材积 = 六面展开面积 × 板厚，再按损耗率上浮；乘法口径，不存在除零。
        val boardVolume = totalPanelArea * input.thickness * (1.0 + WASTE_RATIO)

        return CamphorBoxFormResult(
            ok = true,
            errorCode = CamphorBoxFormResult.OK,
            message = "形制合法",
            topArea = topArea,
            bottomArea = bottomArea,
            frontArea = frontArea,
            backArea = backArea,
            leftArea = leftArea,
            rightArea = rightArea,
            totalPanelArea = totalPanelArea,
            innerLength = innerLength,
            innerWidth = innerWidth,
            innerHeight = innerHeight,
            innerVolume = innerVolume,
            boardVolume = boardVolume,
            wasteRatio = WASTE_RATIO
        )
    }

    /** 下料单视图：把六面面积拆成逐面记法，供清单/报表逐面核对；尺寸回带输入值。 */
    fun panelsOf(input: CamphorBoxFormInput, result: CamphorBoxFormResult): List<CamphorBoxPanel> {
        if (!result.ok) return emptyList()
        return listOf(
            CamphorBoxPanel("盖板", input.length, input.width, result.topArea),
            CamphorBoxPanel("底板", input.length, input.width, result.bottomArea),
            CamphorBoxPanel("前板", input.length, input.height, result.frontArea),
            CamphorBoxPanel("后板", input.length, input.height, result.backArea),
            CamphorBoxPanel("左板", input.width, input.height, result.leftArea),
            CamphorBoxPanel("右板", input.width, input.height, result.rightArea)
        )
    }

    /** 取指定方位的面积：非法结果返回 0.0，方位枚举兜底盖板。 */
    fun areaOfFace(result: CamphorBoxFormResult, face: CamphorBoxFace): Double = when (face) {
        CamphorBoxFace.TOP -> result.topArea
        CamphorBoxFace.BOTTOM -> result.bottomArea
        CamphorBoxFace.FRONT -> result.frontArea
        CamphorBoxFace.BACK -> result.backArea
        CamphorBoxFace.LEFT -> result.leftArea
        CamphorBoxFace.RIGHT -> result.rightArea
    }

    /** 外廓体积：长×宽×高；输入非法或外廓非正返回 0.0，不做除法冒险。 */
    fun outerVolume(input: CamphorBoxFormInput): Double {
        if (!input.allFinite()) return 0.0
        val outer = input.length * input.width * input.height
        return if (outer > 0.0) outer else 0.0
    }

    /** 单箱板材利用率参考：内净容积与外廓体积之比；外廓体积为 0 时返回 0。 */
    fun fillRatio(input: CamphorBoxFormInput, result: CamphorBoxFormResult): Double {
        if (!result.ok) return 0.0
        val outer = outerVolume(input)
        if (outer <= 0.0) return 0.0
        return result.innerVolume / outer
    }

    /** 长宽比：长除以宽；宽非正返回 0.0，避免除零与负值比例。 */
    fun aspectRatio(input: CamphorBoxFormInput): Double {
        if (!input.allFinite() || input.width <= 0.0) return 0.0
        return input.length / input.width
    }

    /** 按板材幅宽估算下料块数：展开总面积除以单块幅面；幅面非正返回 0。 */
    fun estimateBoardCount(result: CamphorBoxFormResult, boardWidth: Double, boardLength: Double): Int {
        if (!result.ok || boardWidth <= 0.0 || boardLength <= 0.0) return 0
        val boardArea = boardWidth * boardLength
        if (boardArea <= 0.0) return 0
        return (result.totalPanelArea / boardArea).toInt() + 1
    }

    /** 取两箱面材较大值的工具：汇总最大面板面积时复用，口径统一。 */
    fun largerArea(a: Double, b: Double): Double = max(a, b)

    /** 结果描述：一句话带六面总面积与内净容积，供日志与清单直出。 */
    fun describe(result: CamphorBoxFormResult): String = when {
        !result.ok -> "越界：${result.message}"
        else -> "面材 ${result.totalPanelArea}，内净容积 ${result.innerVolume}"
    }
}
