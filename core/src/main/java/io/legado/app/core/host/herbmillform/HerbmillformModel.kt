package io.legado.app.core.host.herbmillform

// 本包只做药碾工艺注记：碾槽形制参数 → 投料量 / 碾磨面积 / 出粉率。
// 与医方四包（pulse/herb/pill/acupoint）、药圃四包（herbplot/seedbed/dryingrack/herbjar）
// 不共享数据模型，也不反向依赖它们的任何类型。

/** 形制输入：槽长、槽口宽、碾轮径，单位均为厘米；非法值由 Host 层兜底判错。 */
data class HerbmillformInput(
    val lengthCm: Double,
    val mouthWidthCm: Double,
    val rollerDiameterCm: Double
)

/**
 * 错误码枚举：越界一律返回错误码对象，不抛异常。
 * 调用方按码分支处理：OK 才取用数值字段，其余码只留注记。
 */
enum class HerbmillformErrorCode {
    OK,               // 参数落在工艺区间内，结果可用
    LENGTH_INVALID,   // 槽长非正、NaN 或超上下限
    WIDTH_INVALID,    // 槽口宽非正、NaN 或超上下限
    DIAMETER_INVALID, // 碾轮径非正、NaN 或超上下限
    RATIO_INVALID     // 碾轮径大于槽长，几何上无法在槽内整周回转
}

/** 单次投料量档位：按每槽投料公斤数分三档，供台账区分小料研末与批量碾制。 */
enum class FeedLevel {
    LOW,    // 小料：单槽不足 0.15kg，多用于细料兑研
    MEDIUM, // 中料：0.15–0.40kg，常规根茎批次
    HIGH    // 大料：超过 0.40kg，需分次粗碾避免料层架空
}

/**
 * 计算结果：success 为 false 时数值字段回退为 0，message 说明判错原因。
 * 明细字段（可用段、轮宽、体积）随成功结果回写，便于复核投料量推算过程。
 */
data class HerbmillformResult(
    val success: Boolean,
    val errorCode: HerbmillformErrorCode,
    val feedKg: Double,
    val grindAreaCm2: Double,
    val yieldRate: Double,
    val usableLengthCm: Double,
    val usableWidthCm: Double,
    val rollerWidthCm: Double,
    val volumeCm3: Double,
    val message: String
)

/**
 * 工艺常量集中登记在此，便于按药材质地统一调参。
 * 每一项都注明取值理由与适用条件，避免散落在算法里变成无法回溯的魔法数。
 */
internal object HerbmillformLimits {
    const val MIN_LENGTH_CM = 10.0     // 小于 10cm 的槽只能研单点药末，不成批次，口径失真
    const val MAX_LENGTH_CM = 300.0    // 超过 300cm 人力推碾行程过长，单次投料口径不再可比
    const val MIN_WIDTH_CM = 3.0       // 窄于 3cm 料条易架空，铺料厚度假设不成立
    const val MAX_WIDTH_CM = 60.0      // 宽槽料层中部受压不足，超出本包经验模型范围
    const val MIN_DIAMETER_CM = 2.0    // 轮径过小碾压强不足，细碾阶段不成立
    const val MAX_DIAMETER_CM = 40.0   // 轮径过大自重压碎槽底，且与常规槽长冲突

    const val FEED_THICKNESS_CM = 1.2        // 槽底铺料厚度：干燥根茎类松散堆积的经验值
    const val LENGTH_USABLE_RATIO = 0.9       // 两端各留 5% 推碾回转余量，铺料只占中段
    const val WIDTH_USABLE_RATIO = 0.8        // 碾轮两侧各留走料间隙，铺料宽取槽口八成
    const val BULK_DENSITY_G_PER_CM3 = 0.55   // 干燥根茎/花叶混合堆积密度均值
    const val ROLLER_WIDTH_RATIO = 0.85       // 碾轮宽略小于槽口宽，避免剐蹭槽壁
    const val YIELD_BASE = 0.55               // 基础出粉率：短槽小轮反复碾压的下限水位
    const val YIELD_RATIO_COEF = 0.35        // 轮槽比每提升 1，出粉率上调的修正系数
    const val YIELD_MIN = 0.30                // 出粉率下界：形制再差也记得到的粗粉比例
    const val YIELD_MAX = 0.95               // 出粉率上界：留 5% 渣料余量，不写 100%

    const val LOW_FEED_KG = 0.15      // 小料档上界：低于此值按兑研小料处理
    const val HIGH_FEED_KG = 0.40     // 大料档下界：高于此值需分次粗碾
    const val DEFAULT_CYCLE_MINUTES = 12.0  // 单槽碾制一轮的常规工时，用于小时产能估算
    const val MIN_CYCLE_MINUTES = 1.0       // 工时下限：低于 1 分钟视为记录异常，不参与产能折算
}
