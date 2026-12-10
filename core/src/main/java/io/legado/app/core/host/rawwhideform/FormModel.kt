package io.legado.app.core.host.rawwhideform

// 生皮形制模块（rawwhideform）：只做手工业史注记口径下的折算估算，
// 不接现代制革车间的工艺曲线，也不对外暴露平台依赖。
// 分层约定：Model 只承载入参、错误码与不可变结果；Host 负责编排校验与折算；
// Stats 只做汇总，三层之间不反向引用。

/**
 * 估算错误码。
 * 为什么用枚举码而不是抛异常：手工业史注记场景要成批处理残缺样本，
 * 越界样本必须留在结果列表里带码说明，而不是中断整批流程。
 */
enum class FormCode {
    OK,                       // 入参落在经验区间内，估算数值可用
    AREA_NAN,                 // 面积不是有限数，体积无法成立
    THICKNESS_NAN,            // 厚度不是有限数
    MOISTURE_NAN,             // 含水率不是有限数
    AREA_ZERO,                // 面积为零，皮张为空，禁止据此除零
    THICKNESS_ZERO,           // 厚度为零，体积退化为零
    AREA_OUT_OF_RANGE,        // 面积超出单张皮经验上下限
    THICKNESS_OUT_OF_RANGE,   // 厚度超出经验上下限
    MOISTURE_OUT_OF_RANGE     // 含水率超出鲜皮经验区间
}

/** 原始入参：面积 ㎡、厚度 mm、含水率为 0–1 小数（不是百分数）。 */
data class FormInput(
    val areaSquareMeter: Double,
    val thicknessMm: Double,
    val moistureRatio: Double
)

/**
 * 估算结果。
 * 入参非法时所有折算量落零值，由 code 标明原因；调用方判 usable 再取数，
 * 这样结果对象永远确定，不会出现 null 或半初始化状态。
 */
data class FormModel(
    val input: FormInput,
    val code: FormCode,
    val grossWeightKg: Double,       // 鲜皮毛重估算（含水含软组织折算前）
    val netWeightKg: Double,         // 鞣制前净重（干物质基）
    val penetrationDepthMm: Double,  // 鞣剂沿厚度方向的渗透深度估算
    val yieldRatio: Double,          // 成革率估算（成革重 / 鲜皮重）
    val finishedEstimateKg: Double,  // 成革量估算
    val note: String                 // 一句手工业史注记
) {
    /** 只有 OK 码下下游才允许引用折算数值；其余码只做留档。 */
    val usable: Boolean get() = code == FormCode.OK

    companion object {
        /** 非法样本工厂：数值全部归零，只保留入参与错误码，保证对象确定。 */
        fun invalid(input: FormInput, code: FormCode, note: String): FormModel =
            FormModel(input, code, 0.0, 0.0, 0.0, 0.0, 0.0, note)

        /** 合法样本工厂：把 Host 算出的各段量打包成不可变结果。 */
        fun valid(
            input: FormInput,
            gross: Double,
            net: Double,
            penetration: Double,
            yield: Double,
            finished: Double,
            note: String
        ): FormModel = FormModel(
            input,
            FormCode.OK,
            gross,
            net,
            penetration,
            yield,
            finished,
            note
        )
    }
}

/** 经验常数集中在此处；每条注释说明取值依据与适用条件，避免散落在算法里被误改。 */
object FormConstants {
    // 单张牛皮常见面积区间 0.05–12.0 ㎡；低于 0.05 视为残片，高于 12.0 视为拼幅。
    const val AREA_MIN: Double = 0.05
    const val AREA_MAX: Double = 12.0
    // 鲜皮厚度区间 0.3–8.0 mm；过薄撑不起革身，过厚内层透鞣不足。
    const val THICK_MIN: Double = 0.3
    const val THICK_MAX: Double = 8.0
    // 鲜皮含水率区间 0.20–0.85；低于 0.20 已偏干皮，高于 0.85 属浸渍过度。
    const val MOIST_MIN: Double = 0.20
    const val MOIST_MAX: Double = 0.85
    // 鲜皮近似密度 1050 kg/m³，略高于水，含毛血与软组织；史注口径取整经验值。
    const val DENSITY_RAW_KG_PER_M3: Double = 1050.0
    // 手工植鞣基准成革率 0.42，即鲜皮百斤出革约四十二斤，为传统作坊经验中值。
    const val BASE_YIELD: Double = 0.42
    // 渗透深度基准比 0.62：标准含水率下鞣剂沿厚度方向渗入的相对深度。
    const val PENETRATION_BASE: Double = 0.62
    // 成革率经验上下限，防止公式把边界样本放大成失真比例。
    const val YIELD_MIN: Double = 0.10
    const val YIELD_MAX: Double = 0.70
    // 厚度最优中值 2.5 mm：贴近手工鞍革常用厚度，偏离它成革率折减。
    const val THICK_OPT_MM: Double = 2.5
    // 含水率最优中值 0.48：纤维适度膨胀又不致腐烂的作坊经验区间中值。
    const val MOIST_OPT: Double = 0.48
}

/** 纯函数折算工具：不读可变状态，Host 与 Stats 复用同一口径，避免两套算法漂移。 */
object FormMath {

    /** 有限性判定：NaN 与正负无穷都视为无效，先于任何算术运算拦截。 */
    fun isFiniteValue(v: Double): Boolean = v.isFinite()

    /** 数值夹取：低于下限取下限，高于上限取上限；入参非有限时回落默认值。 */
    fun clamp(v: Double, lo: Double, hi: Double, fallback: Double): Double {
        if (!v.isFinite()) return fallback
        if (v < lo) return lo
        if (v > hi) return hi
        return v
    }

    /** 体积 m³：面积 ㎡ × 厚度 mm ÷ 1000；任一维度非正或非有限时返回 0，杜绝负体积。 */
    fun volumeCubicMeter(area: Double, thicknessMm: Double): Double {
        if (!area.isFinite() || !thicknessMm.isFinite()) return 0.0
        if (area <= 0.0 || thicknessMm <= 0.0) return 0.0
        return area * thicknessMm / 1000.0
    }

    /** 鲜皮毛重 = 体积 × 鲜皮密度；体积为零时重量为零，不做隐含除零。 */
    fun grossWeight(volumeM3: Double): Double =
        if (volumeM3 <= 0.0) 0.0 else volumeM3 * FormConstants.DENSITY_RAW_KG_PER_M3

    /** 鞣制前净重 = 毛重 × (1 − 含水率)；含水率按小数传入，超出 0–1 由校验层先拦截。 */
    fun netWeight(grossKg: Double, moistureRatio: Double): Double {
        if (grossKg <= 0.0) return 0.0
        if (!moistureRatio.isFinite()) return 0.0
        return grossKg * (1.0 - moistureRatio)
    }

    /**
     * 渗透深度比：基准比随含水率上下浮动——含水率高纤维膨胀充分，鞣剂走得深；
     * 浮动幅度 0.22 是作坊经验折减，最终夹在 0.15–0.95 之间，不允许穿透整皮或停在表层。
     */
    fun penetrationRatio(moistureRatio: Double): Double {
        if (!moistureRatio.isFinite()) return 0.15
        val raw = FormConstants.PENETRATION_BASE + (moistureRatio - 0.5) * 0.22
        return clamp(raw, 0.15, 0.95, FormConstants.PENETRATION_BASE)
    }

    /** 厚度折减因子：偏离最优中值 2.5 mm 越多折减越大，夹在 0.70–1.05 区间。 */
    fun thicknessFactor(thicknessMm: Double): Double {
        if (!thicknessMm.isFinite()) return 0.70
        val raw = 1.0 - Math.abs(thicknessMm - FormConstants.THICK_OPT_MM) * 0.08
        return clamp(raw, 0.70, 1.05, 0.70)
    }

    /** 含水率折减因子：偏离最优中值 0.48 折减，夹在 0.70–1.05 区间。 */
    fun moistureFactor(moistureRatio: Double): Double {
        if (!moistureRatio.isFinite()) return 0.70
        val raw = 1.0 - Math.abs(moistureRatio - FormConstants.MOIST_OPT) * 0.5
        return clamp(raw, 0.70, 1.05, 0.70)
    }

    /** 成革率 = 基准成革率 × 厚度因子 × 含水率因子，再夹回经验上下限。 */
    fun estimateYield(thicknessMm: Double, moistureRatio: Double): Double {
        val raw = FormConstants.BASE_YIELD * thicknessFactor(thicknessMm) * moistureFactor(moistureRatio)
        return clamp(raw, FormConstants.YIELD_MIN, FormConstants.YIELD_MAX, FormConstants.BASE_YIELD)
    }
}
