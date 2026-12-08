package io.legado.app.core.host.clogform


/**
 * 屐板形制模型：屐长、屐宽、齿高（毫米）三类输入在此规约，
 * 几何量（踏面面积、齿底接触面积、需木料体积）的口径常数也集中在本件。
 * 本件只做数据承载与校验口径，不持有可变状态、不调平台与随机源。
 */

/** 形制计算回执码：任何越界输入一律返对应错误码，绝不抛异常，也不返 null。 */
enum class FormCode {
    OK,            // 三参皆落在有效区间，几何量可直接交上层采用
    NON_FINITE,    // 含 NaN 或正负无穷；浮点非有限值参与乘除会污染整套几何量，先拦
    NEGATIVE,      // 任一尺寸为负；木作不存在负长负宽，负数属录入错误
    BELOW_MIN,     // 低于最小可作尺寸；料太小无法成板，再算面积无木作意义
    ABOVE_MAX      // 超出最大可作尺寸；单件料超出常规干料幅面，需改拼板工艺
}

/** 屐板几何输入，单位毫米；三参皆为纯数据字段，不挂时钟、不挂随机源。 */
data class ClogFormInput(
    val length: Double,
    val width: Double,
    val toothHeight: Double
)

/**
 * 形制计算结果。
 * 面积单位平方毫米，体积单位立方毫米；非法入参时几何量一律钳 0，
 * 避免上层拿着脏面积去排料、报价。
 */
data class ClogFormResult(
    val treadArea: Double,
    val contactArea: Double,
    val volume: Double,
    val code: FormCode,
    val reason: String
)

/** 形制口径常数表：阈值与比例集中在此，调档只动本表，散落到算法里的常数会让边界测试失锚。 */
object ClogFormSpec {
    /** 屐长下限（毫米）：短于一寸不成板；下限取 1 毫米作可算边界，真实成板另由上层工艺卡控。 */
    const val MIN_LENGTH = 1.0
    /** 屐长上限（毫米）：单人木屐身长不过半米，留余量到 2 米防异常长料混入。 */
    const val MAX_LENGTH = 2000.0
    /** 屐宽下限（毫米）：宽与长同口径取 1 毫米。 */
    const val MIN_WIDTH = 1.0
    /** 屐宽上限（毫米）：板宽上限 800 毫米，超此为踏板不再是足屐。 */
    const val MAX_WIDTH = 800.0
    /** 齿高下限（毫米）：零齿高是平板，允许进入形制计算，由兜底包另立支路；负齿高才判非法。 */
    const val MIN_HEIGHT = 0.0
    /** 齿高上限（毫米）：齿高超过 120 毫米重心过高，不耐踏，判越界。 */
    const val MAX_HEIGHT = 120.0

    /** 单齿沿屐长方向占板长比例：齿厚取板长 8%，过厚夹脚，过薄齿体易断。 */
    const val TOOTH_DEPTH_RATIO = 0.08
    /** 单齿沿屐宽方向占板宽比例：齿宽取板宽六成，两侧留边棱防顺纹开裂。 */
    const val TOOTH_WIDTH_RATIO = 0.60
    /** 屐板厚度（毫米）：板厚取常用实木屐板定值，不随齿高变化；齿高只计入齿体体积。 */
    const val BOARD_THICKNESS = 8.0
    /** 屐齿对数：传统木屐前一后一共两齿，接触面积与齿体体积皆按双齿折算。 */
    const val TOOTH_PAIR_COUNT = 2

    /** 板型紧凑档上限（毫米）：短于此值归紧凑，长身标准按屐长归三档。 */
    const val BOARD_CLASS_SHORT = 150.0

    /** 板型标准档上限（毫米）：介于紧凑上限与此值之间归标准，超出归长身。 */
    const val BOARD_CLASS_STANDARD = 280.0
}

/** 校验器：纯函数，三参依次过四道闸；顺序写死，先拦非有限值，再拦负值，最后比区间。 */
object ClogFormValidator {

    /** 按口径返回回执码；不入参也不抛异常，调用方据 code 分流。 */
    fun validate(input: ClogFormInput): FormCode {
        if (!input.length.isFinite() || !input.width.isFinite() || !input.toothHeight.isFinite()) {
            return FormCode.NON_FINITE
        }
        if (input.length < 0.0 || input.width < 0.0 || input.toothHeight < 0.0) {
            return FormCode.NEGATIVE
        }
        if (input.length < ClogFormSpec.MIN_LENGTH ||
            input.width < ClogFormSpec.MIN_WIDTH ||
            input.toothHeight < ClogFormSpec.MIN_HEIGHT
        ) {
            return FormCode.BELOW_MIN
        }
        if (input.length > ClogFormSpec.MAX_LENGTH ||
            input.width > ClogFormSpec.MAX_WIDTH ||
            input.toothHeight > ClogFormSpec.MAX_HEIGHT
        ) {
            return FormCode.ABOVE_MAX
        }
        return FormCode.OK
    }

    /** 错误码转中文理由：回执带文案便于工艺注记落档，不依赖上层再查表。 */
    fun reasonOf(code: FormCode): String = when (code) {
        FormCode.OK -> "形制参数在有效区间"
        FormCode.NON_FINITE -> "尺寸含 NaN 或无穷，非有限值不参与几何计算"
        FormCode.NEGATIVE -> "尺寸为负，木作不存在负料"
        FormCode.BELOW_MIN -> "尺寸低于最小可作下限"
        FormCode.ABOVE_MAX -> "尺寸超出最大可作上限"
    }
}

/** 单个尺寸字段：便于按字段定位是长、宽还是齿高越界，回执可点名出错项。 */
enum class FormDimension(val label: String) {
    LENGTH("屐长"),
    WIDTH("屐宽"),
    TOOTH_HEIGHT("齿高")
}

/** 字段级校验器：与整包校验同口径，单独判某一字段，供上层逐字段回填提示。 */
object FormFieldValidator {

    /** 判单字段回执码；顺序仍为先非有限、再负、再区间。 */
    fun validateField(dimension: FormDimension, value: Double): FormCode {
        if (!value.isFinite()) return FormCode.NON_FINITE
        if (value < 0.0) return FormCode.NEGATIVE
        val (min, max) = boundsOf(dimension)
        if (value < min) return FormCode.BELOW_MIN
        if (value > max) return FormCode.ABOVE_MAX
        return FormCode.OK
    }

    /** 取字段上下限：长、宽、齿高各有独立幅面，不可共用一套阈值。 */
    fun boundsOf(dimension: FormDimension): Pair<Double, Double> = when (dimension) {
        FormDimension.LENGTH -> ClogFormSpec.MIN_LENGTH to ClogFormSpec.MAX_LENGTH
        FormDimension.WIDTH -> ClogFormSpec.MIN_WIDTH to ClogFormSpec.MAX_WIDTH
        FormDimension.TOOTH_HEIGHT -> ClogFormSpec.MIN_HEIGHT to ClogFormSpec.MAX_HEIGHT
    }

    /** 字段中文名与回执码拼成注记文案。 */
    fun describe(dimension: FormDimension, code: FormCode): String {
        return "${dimension.label}：${ClogFormValidator.reasonOf(code)}"
    }
}

/** 整板评估：总回执码之外，带逐字段回执，便于定位是哪一项尺寸越界。 */
data class FormAssessment(
    val overall: FormCode,
    val fieldCodes: Map<FormDimension, FormCode>
)

/** 评估汇总器：把整包校验与字段级校验并到一份 assessment，上层一次取全。 */
object FormAssessor {

    /** 先出总码，再逐字段挂码；任一字段非法则总码取最严重的那一支。 */
    fun assess(input: ClogFormInput): FormAssessment {
        val fields = mapOf(
            FormDimension.LENGTH to FormFieldValidator.validateField(FormDimension.LENGTH, input.length),
            FormDimension.WIDTH to FormFieldValidator.validateField(FormDimension.WIDTH, input.width),
            FormDimension.TOOTH_HEIGHT to FormFieldValidator.validateField(FormDimension.TOOTH_HEIGHT, input.toothHeight)
        )
        val overall = ClogFormValidator.validate(input)
        return FormAssessment(overall = overall, fieldCodes = fields)
    }
}

/** 形制报告：输入、几何回执与字段评估打包，供上层一次取全备查，不拆成多次调用。 */
data class FormReport(
    val input: ClogFormInput,
    val result: ClogFormResult,
    val assessment: FormAssessment
)
