package io.legado.app.core.host.basketbodyform

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 篾篓身形制注记模型：只做工艺估算，不做材料力学实测。
 * 口径 / 高 / 篾宽三项输入，推出展开篾条总长、单位容积耗篾、理论承重上限。
 * 全部越界情形走错误码，不在计算路径上抛异常，调用方按 errorCode 分流。
 */

/** 工艺边界常量：单位 mm。取值依据常见家用篾篓样例，超出即视为越界输入。 */
object BasketBodyFormBound {
    // 口径下限：小于 1mm 已不是篓，是篾片；下限以下归入兜底包处理
    const val MIN_DIAMETER = 1.0
    // 口径上限：超过 2 米口径在编织工艺上无法手工收口，判越界
    const val MAX_DIAMETER = 2000.0
    // 篓高下限：1mm 高不成器身
    const val MIN_HEIGHT = 1.0
    // 篓高上限：1.5 米以上高篓需竹骨加强，本估算不覆盖
    const val MAX_HEIGHT = 1500.0
    // 篾宽下限：0.1mm 细篾已属丝篾，另案处理
    const val MIN_STRIP = 0.1
    // 篾宽上限：20mm 宽篾只能做筐沿，不做篓身
    const val MAX_STRIP = 20.0
    // 容积保护阈值：低于此值视为容积退化，禁止拿它做除法分母
    const val VOLUME_EPS = 1.0e-6
    // 承重裁顶：理论值超过此上限直接压到上限，避免公式外推失真
    const val MAX_LOAD_N = 50000.0
    // 承重估算系数：纯工艺相对比较用，无量纲换算依据见承重公式注释
    const val LOAD_FACTOR = 0.02
    // 耗篾密度低档分界：低于此值记低耗（mm/mm³）
    const val GRADE_LOW_CONSUMPTION = 0.004
    // 耗篾密度中档分界：达到此值记密料，介于两界之间记均衡
    const val GRADE_MID_CONSUMPTION = 0.007
}

/** 错误码表：0 为成功，其余各码对应一类越界；注释写明触发条件便于调用方分流。 */
object FormErrorCode {
    // 入参合法，计算完成
    const val OK = 0
    // 篓口径非正（≤0 或缺失语义下的退化值）
    const val ERR_DIAMETER = 1
    // 篓高非正
    const val ERR_HEIGHT = 2
    // 篾宽非正
    const val ERR_STRIP = 3
    // 任一入参为 NaN 或无穷大，数值域不可参与计算
    const val ERR_NAN = 4
    // 入参超出工艺上下限（极巨 / 极微由兜底包先拦，此处再兜底一层）
    const val ERR_OUT_OF_RANGE = 5
    // 折算容积过小，除零保护拦截
    const val ERR_VOLUME = 6
}

/** 形制输入：三项均为工艺量纲，调用方负责单位统一为 mm。 */
data class BasketBodyFormInput(
    // 篓口径（mm）：圆篓取上口直径，扁篓取等效直径
    val diameter: Double,
    // 篓高（mm）：从起底到收口的净身高，不含提梁
    val height: Double,
    // 篾宽（mm）：单根篾片宽度，沿口径方向平铺计量
    val stripWidth: Double
)

/** 形制输出：成功项可参与排序，失败项保留原始入参与错误码，不置 null。 */
data class BasketBodyFormOutput(
    // 回显口径，便于批次汇总时定位是哪一条
    val diameter: Double,
    // 回显篓高
    val height: Double,
    // 回显篾宽
    val stripWidth: Double,
    // 竖向篾条数：周长按篾宽均分后向上取整，保证圆周不漏缝
    val verticalCount: Int,
    // 横向缠绕层数：篓高按篾宽均分后向上取整，保证壁面全覆盖
    val horizontalCount: Int,
    // 展开篾条总长（mm）：竖篾总长加横篾总长，未含起底收口损耗
    val totalStripLengthMm: Double,
    // 篓身容积（mm³）：圆柱近似，口径视为平均直径
    val volumeMm3: Double,
    // 单位容积耗篾（mm/mm³）：总长除以容积，反映编身用料密度
    val consumptionPerVolume: Double,
    // 理论承重上限（N）：工艺相对估算，不代表实测破坏荷载
    val loadLimitN: Double,
    // 首尾搭接余量（mm）：竖篾起底与收口各搭一段，排料时需预留
    val lapAllowanceMm: Double,
    // 侧边压边余量（mm）：横篾收口回折压住口沿的估算长度
    val sideSeamMm: Double,
    // 用料档位标签：按耗篾密度分低耗 / 均衡 / 密料三档，供选型速览
    val gradeLabel: String,
    // 搭接废篾率：搭接余量占总长比例，排料时据此加备篾余量
    val wasteRatio: Double,
    // 错误码：0 成功，非 0 时下列工艺字段置 0
    val errorCode: Int,
    // 错误说明：中文短语，随错误码一一对应，便于界面落字
    val errorMessage: String?
)

/** 形制计算核心：纯函数，无外部状态，同入参必得同结果。 */
object BasketBodyFormCalc {

    // 判别一个 Double 是否落在有限数值域：NaN 与 ±Inf 都不能进四则运算
    private fun finite(v: Double): Boolean = v.isFinite()

    // 先判数值域再判正负再判边界，顺序不能换：NaN 做比较运算会恒假，放后面会漏拦
    private fun validate(diameter: Double, height: Double, stripWidth: Double): Int {
        if (!finite(diameter) || !finite(height) || !finite(stripWidth)) {
            return FormErrorCode.ERR_NAN
        }
        if (diameter <= 0.0) return FormErrorCode.ERR_DIAMETER
        if (height <= 0.0) return FormErrorCode.ERR_HEIGHT
        if (stripWidth <= 0.0) return FormErrorCode.ERR_STRIP
        val bound = BasketBodyFormBound
        if (diameter < bound.MIN_DIAMETER || diameter > bound.MAX_DIAMETER) {
            return FormErrorCode.ERR_OUT_OF_RANGE
        }
        if (height < bound.MIN_HEIGHT || height > bound.MAX_HEIGHT) {
            return FormErrorCode.ERR_OUT_OF_RANGE
        }
        if (stripWidth < bound.MIN_STRIP || stripWidth > bound.MAX_STRIP) {
            return FormErrorCode.ERR_OUT_OF_RANGE
        }
        return FormErrorCode.OK
    }

    // 错误码到人话映射：集中一处，调用方与测试都按这张表核对文案
    private fun messageOf(code: Int): String? = when (code) {
        FormErrorCode.OK -> null
        FormErrorCode.ERR_DIAMETER -> "篓口径必须为正数"
        FormErrorCode.ERR_HEIGHT -> "篓高必须为正数"
        FormErrorCode.ERR_STRIP -> "篾宽必须为正数"
        FormErrorCode.ERR_NAN -> "存在 NaN 或无穷大入参"
        FormErrorCode.ERR_OUT_OF_RANGE -> "入参超出工艺上下限"
        FormErrorCode.ERR_VOLUME -> "容积退化，已触发除零保护"
        else -> "未知错误"
    }

    /** 主计算入口：校验不通过时返回带错误码的确定对象，工艺字段一律置 0。 */
    fun evaluate(diameter: Double, height: Double, stripWidth: Double): BasketBodyFormOutput {
        val code = validate(diameter, height, stripWidth)
        if (code != FormErrorCode.OK) {
            return BasketBodyFormOutput(
                diameter = diameter,
                height = height,
                stripWidth = stripWidth,
                verticalCount = 0,
                horizontalCount = 0,
                totalStripLengthMm = 0.0,
                volumeMm3 = 0.0,
                consumptionPerVolume = 0.0,
                loadLimitN = 0.0,
                lapAllowanceMm = 0.0,
                sideSeamMm = 0.0,
                gradeLabel = "",
                wasteRatio = 0.0,
                errorCode = code,
                errorMessage = messageOf(code)
            )
        }
        val bound = BasketBodyFormBound
        // 周长：圆篓上口圆周，竖篾沿圆周方向排列
        val perimeter = PI * diameter
        // 竖篾条数：周长 / 篾宽，向上取整；若整除仍取整，不留半根缝
        val vertical = ceil(perimeter / stripWidth).toInt()
        // 横篾层数：篓高 / 篾宽，向上取整；缠绕方向每一层闭合一圈
        val horizontal = ceil(height / stripWidth).toInt()
        // 竖篾总长：每根竖篾从底到口走一个篓高
        val verticalLength = vertical * height
        // 横篾总长：每层一圈周长，层数乘周长
        val horizontalLength = horizontal * perimeter
        val totalLength = verticalLength + horizontalLength
        // 容积：圆柱近似（圆台上下口径差在本注记中忽略，扁篓另行折算）
        val volume = PI * (diameter / 2.0) * (diameter / 2.0) * height
        // 除零保护：容积低于阈值直接判退化，不拿阈值以下的数做分母
        if (volume <= bound.VOLUME_EPS) {
            return BasketBodyFormOutput(
                diameter = diameter,
                height = height,
                stripWidth = stripWidth,
                verticalCount = vertical,
                horizontalCount = horizontal,
                totalStripLengthMm = totalLength,
                volumeMm3 = volume,
                consumptionPerVolume = 0.0,
                loadLimitN = 0.0,
                lapAllowanceMm = 0.0,
                sideSeamMm = 0.0,
                gradeLabel = "",
                wasteRatio = 0.0,
                errorCode = FormErrorCode.ERR_VOLUME,
                errorMessage = messageOf(FormErrorCode.ERR_VOLUME)
            )
        }
        // 单位容积耗篾：总长 / 容积，值越大说明壁面用料越密
        val consumption = totalLength / volume
        // 承重估算：竖篾根数越多、篾越宽、口径越大，承重越高；篓高越大越易失稳，
        // 故分母叠加篾宽做柔度折算。系数仅用于同批方案相对排序，不做破坏荷载断言。
        val rawLoad = vertical * stripWidth * diameter / (height + stripWidth) * bound.LOAD_FACTOR
        // 裁顶：公式外推到超大体型时失真，压到工艺上限内
        val loadLimit = min(max(rawLoad, 0.0), bound.MAX_LOAD_N)
        // 搭接余量：每根竖篾首尾各留一个篾宽的搭头，起底收口都靠它咬牢
        val lapAllowance = 2.0 * vertical * stripWidth
        // 压边余量：横篾收口回折一圈，按层数乘篾宽估压边总长
        val sideSeam = horizontal * stripWidth
        // 用料档位：按单位容积耗篾密度分档，阈值为工艺经验分界，仅供选型速览
        val gradeLabel = gradeOf(consumption)
        return BasketBodyFormOutput(
            diameter = diameter,
            height = height,
            stripWidth = stripWidth,
            verticalCount = vertical,
            horizontalCount = horizontal,
            totalStripLengthMm = totalLength,
            volumeMm3 = volume,
            consumptionPerVolume = consumption,
            loadLimitN = loadLimit,
            lapAllowanceMm = lapAllowance,
            sideSeamMm = sideSeam,
            gradeLabel = gradeLabel,
            wasteRatio = if (totalLength > 0.0) lapAllowance / totalLength else 0.0,
            errorCode = FormErrorCode.OK,
            errorMessage = null
        )
    }

    // 耗篾密度分档：阈值按常见篓样耗篾分布取经验分界，低于低档为省篾，高于高档为密料
    private fun gradeOf(consumption: Double): String = when {
        consumption < BasketBodyFormBound.GRADE_LOW_CONSUMPTION -> "低耗"
        consumption < BasketBodyFormBound.GRADE_MID_CONSUMPTION -> "均衡"
        else -> "密料"
    }
}
