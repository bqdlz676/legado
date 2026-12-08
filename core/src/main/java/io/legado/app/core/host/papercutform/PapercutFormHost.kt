package io.legado.app.core.host.papercutform

import kotlin.math.isFinite
import kotlin.math.isNaN

/**
 * 纸样形制判定宿主：把原始入参按口径校验后推算三项形制量。
 * 越界一律返回带错误码的确定结果，不抛异常；所有乘法在进入前已确认输入有限，
 * 因此不存在除零与无穷乘爆的问题（本模块口径不含除法，除零防护集中在 Stats 的比值处）。
 */
class PapercutFormHost {

    /** 仅做有限性判定：NaN 与正负无穷都不算有限值，不能进入面积乘法。 */
    private fun isFiniteNumber(value: Double): Boolean {
        // 先排 NaN：NaN 与任何数比较都为 false，必须单独判。
        if (value.isNaN()) return false
        // 再排无穷：无穷参与乘法会把厚度、面积放大到无意义区间。
        return value.isFinite()
    }

    /**
     * 校验入参并返回错误码；返回 FormCode.OK 表示全部通过。
     * 判定顺序先于量纲校验：NaN/无穷属于数值类别错误，优先编号，避免被越界判定掩盖。
     */
    fun validateCode(input: PapercutFormInput): Int {
        // 任一边长为 NaN 即按全量非数字编号；适用条件：浮点录入缺失或串行化丢值。
        if (input.widthMm.isNaN() || input.lengthMm.isNaN() || input.layerThicknessMm.isNaN()) {
            return FormCode.ALL_NAN
        }
        // 任一边长为无穷即按无穷编号；适用条件：上游倍率计算溢出后传入。
        if (!isFiniteNumber(input.widthMm) || !isFiniteNumber(input.lengthMm) || !isFiniteNumber(input.layerThicknessMm)) {
            return FormCode.INFINITE
        }
        // 宽度必须落在正区间：非正视为反向录入，超上限视为单位错位。
        if (input.widthMm <= FormSpec.MIN_DIM_MM || input.widthMm > FormSpec.MAX_DIM_MM) {
            return FormCode.BAD_WIDTH
        }
        // 长度与宽度同口径，单列编号便于在工艺台账里定位是哪一边出错。
        if (input.lengthMm <= FormSpec.MIN_DIM_MM || input.lengthMm > FormSpec.MAX_DIM_MM) {
            return FormCode.BAD_LENGTH
        }
        // 折叠次数为整数：负数没有物理意义，超 MAX_FOLD 层数既超手工能力也有移位溢出风险。
        if (input.foldCount < 0 || input.foldCount > FormSpec.MAX_FOLD) {
            return FormCode.BAD_FOLD
        }
        // 单层厚度必须为正且落在常见纸厚区间；负厚度属于方向录反。
        if (input.layerThicknessMm <= FormSpec.MIN_THICK_MM || input.layerThicknessMm > FormSpec.MAX_THICK_MM) {
            return FormCode.BAD_THICK
        }
        // 全部通过：后续形制推算可以安全进行。
        return FormCode.OK
    }

    /** 折后层数：每对折一次层数翻倍，0 次对折保持 1 层；移位等价于 2 的 foldCount 次幂。 */
    private fun layerCountOf(foldCount: Int): Int {
        // foldCount 已在 validateCode 中限制到 [0, MAX_FOLD]，移位不会越过 Int 上限。
        return 1 shl foldCount
    }

    /**
     * 主入口：校验通过则推算形制量，否则返回哨兵零值结果。
     * 返回对象永远非 null；调用方先读 ok 字段再取数值，禁止把失败结果的零值当真实量。
     */
    fun evaluate(input: PapercutFormInput): PapercutFormResult {
        // 先取错误码：失败分支直接组装兜底结果，不进入任何乘法。
        val code = validateCode(input)
        if (code != FormCode.OK) {
            // 失败说明按错误码类别写死，便于工艺注记区分空纸样、越界与非数值三类问题。
            val reason = describe(code)
            // 哨兵零值：面积、弧长、厚度、层数、周长全部归零，避免沿用上次结果造成误读。
            return PapercutFormResult(
                ok = false,
                code = code,
                message = reason,
                unfoldedAreaMm2 = 0.0,
                cuttableArcMm = 0.0,
                foldedThicknessMm = 0.0,
                layerCount = 0,
                perimeterMm = 0.0
            )
        }
        // 以下分支输入已确认有限且在区间内，乘法结果落在毫米量纲的可控范围。
        val layers = layerCountOf(input.foldCount)
        // 展开面面积：宽 × 长，矩形纸样的平面投影；折痕不改变展开后的总面积。
        val area = input.widthMm * input.lengthMm
        // 展开轮廓周长：矩形两对边之和的两倍；周长是可剪弧长的几何基准。
        val perimeter = 2.0 * (input.widthMm + input.lengthMm)
        // 可剪弧长：沿展开轮廓可走的剪痕总长。叠剪时剪刀一次贯穿整叠，
        // 弧长对应展开后的轮廓边，不再乘层数——乘层数会把同一条剪痕按层重复计量。
        val arc = perimeter
        // 叠层总厚：单层厚 × 折后层数；层数由对折次数决定，与纸幅尺寸无关。
        val totalThickness = input.layerThicknessMm * layers
        // 成功结果：三项形制量连同中间量周长、层数一并留档，便于 Stats 复核口径。
        return PapercutFormResult(
            ok = true,
            code = FormCode.OK,
            message = "形制推算有效",
            unfoldedAreaMm2 = area,
            cuttableArcMm = arc,
            foldedThicknessMm = totalThickness,
            layerCount = layers,
            perimeterMm = perimeter
        )
    }

    /** 按错误码给出固定说明文案；文案随代码走，保证同一错误码在不同批次注记里口径一致。 */
    private fun describe(code: Int): String {
        return when (code) {
            FormCode.BAD_WIDTH -> "纸幅宽度非法：需为有限正数且落在口径区间"
            FormCode.BAD_LENGTH -> "纸幅长度非法：需为有限正数且落在口径区间"
            FormCode.BAD_FOLD -> "折叠次数非法：需为 0 到 MAX_FOLD 的整数"
            FormCode.BAD_THICK -> "单层厚度非法：需为有限正数且落在纸厚区间"
            FormCode.ALL_NAN -> "入参含 NaN：数值缺失，按空纸样兜底处理"
            FormCode.INFINITE -> "入参含无穷：倍率溢出，按越界兜底处理"
            else -> "未知形制错误"
        }
    }

    /** 对折轴向序列：先折长轴再折宽轴交替；适用条件：手工剪纸常规叠法，对折方向尽量不让单边缩到过窄。 */
    private fun axisSequence(foldCount: Int): List<FoldAxis> {
        // 按折次奇偶交替：第 1、3、5 次折长轴，第 2、4、6 次折宽轴。
        return (0 until foldCount).map { index ->
            if (index % 2 == 0) FoldAxis.LENGTH_HALF else FoldAxis.WIDTH_HALF
        }
    }

    /**
     * 推算折后轮廓：长轴对折收长度，宽轴对折收宽度。
     * 入参非法时返回两边均为零的兜底轮廓，不抛异常；适用条件：矩形纸样、交替对折口径。
     */
    fun foldedOutline(input: PapercutFormInput): FoldedOutline {
        // 先复用校验结果：非法入参直接返零轮廓，避免在除半过程中放大错误。
        if (validateCode(input) != FormCode.OK) {
            return FoldedOutline(0.0, 0.0, emptyList())
        }
        // 轴向序列先定下来；两边尺寸随轴向逐次减半。
        val axes = axisSequence(input.foldCount)
        var width = input.widthMm
        var length = input.lengthMm
        // 逐次对折：长轴减半长度，宽轴减半宽度；顺序与 axes 一一对应。
        axes.forEach { axis ->
            if (axis == FoldAxis.LENGTH_HALF) {
                length = length / 2.0
            } else {
                width = width / 2.0
            }
        }
        // 折后轮廓连同轴向序列一起留档，便于复核每一步收的是哪一边。
        return FoldedOutline(width, length, axes)
    }

    /** 纸幅长宽比：长除以宽；宽已确认大于零，不存在除零，比值用于判断横款还是竖款。 */
    fun aspectRatio(input: PapercutFormInput): Double {
        // 非法入参返 0 哨兵；合法时长度除以宽度，宽非零由校验保证。
        if (validateCode(input) != FormCode.OK) return 0.0
        return input.lengthMm / input.widthMm
    }

    /** 批量推算：逐条复用单条判定，批次内单条失败不影响其他条目；返回顺序与入参一致。 */
    fun evaluateBatch(inputs: List<PapercutFormInput>): List<PapercutFormResult> {
        // 空批次返空表，不造哨兵元素；适用条件：上游尚未选入纸样的空态。
        if (inputs.isEmpty()) return emptyList()
        // 逐条映射到 evaluate；Host 无跨条状态，批次结果与逐条连算等价。
        return inputs.map { evaluate(it) }
    }

    /** 批次内最大可剪弧长：只在成功样本中取；空批次或全失败返零。 */
    fun batchMaxArc(results: List<PapercutFormResult>): Double {
        // 先筛成功样本；失败样本的哨兵零值不参与极值。
        val okList = results.filter { it.ok }
        // 空成功集合返零，避免 maxOf 抛无元素异常。
        if (okList.isEmpty()) return 0.0
        return okList.maxOf { it.cuttableArcMm }
    }

    /** 折后轮廓周长：折到最后一层时叠块的外框周长；供细镂阶段估算内部纹样的可用空间。 */
    fun foldedPerimeter(input: PapercutFormInput): Double {
        // 非法入参返零周长；合法时取折后两边再套矩形周长公式。
        val outline = foldedOutline(input)
        if (outline.foldedWidthMm <= 0.0 || outline.foldedLengthMm <= 0.0) return 0.0
        return 2.0 * (outline.foldedWidthMm + outline.foldedLengthMm)
    }

    /**
     * 幂等校验入口：同一入参连算两次结果逐字段相等。
     * 本模块无随机量、无可变状态，两次调用天然一致；该入口供测试固定调用点。
     */
    fun evaluateTwice(input: PapercutFormInput): Pair<PapercutFormResult, PapercutFormResult> {
        // 先算第一次，再算第二次；Host 内部不缓存，重复计算保证结果同源同值。
        val first = evaluate(input)
        val second = evaluate(input)
        return first to second
    }
}
