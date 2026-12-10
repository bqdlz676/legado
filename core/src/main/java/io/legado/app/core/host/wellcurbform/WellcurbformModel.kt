package io.legado.app.core.host.wellcurbform

/**
 * 井具折算域模型：输入井径、井深、桶容，折算单次提水体积、绳索余量与日可提次。
 * 纯 JVM 数据件：不碰系统钟、不做 IO，时间窗由入参给定，便于回放与断言。
 */

/**
 * 折算入参。长度单位米，桶容单位升；时间窗与单吊耗时给默认值，空参兜底走默认口径。
 *
 * @param diameterM 井内径（米），必须为正有限值；过细则桶放不下、折算失真
 * @param depthM 井深（水面至井底，米），必须为正有限值；绳长余量据此计算
 * @param bucketCapacityL 桶容（升），必须为正有限值；为单次提水体积的上限来源
 * @param ropeLengthM 绳索总长（米），须不小于井深；不足即绳短，归 RopeShort
 * @param workWindowMin 每日可提水作业窗（分钟），默认 120；日可提次的时间侧上限
 * @param secondsPerDraw 单次提水耗时（秒），默认 20；含起落、倾桶与归位
 */
data class WellcurbformSpec(
    val diameterM: Double,
    val depthM: Double,
    val bucketCapacityL: Double,
    val ropeLengthM: Double,
    val workWindowMin: Double = 120.0,
    val secondsPerDraw: Double = 20.0
)

/**
 * 归因码：越界一律走 Failed 带码，Host 内部不抛异常。
 * 码值与测试断言一一对应，便于上游按码分流修复，而不是靠解析文案。
 */
enum class WellcurbformCode {
    /** 全部入参在界内，折算成立 */
    Ok,

    /** 井径非正、为零或非有限 */
    DiameterInvalid,

    /** 井深非正、为零或非有限 */
    DepthInvalid,

    /** 桶容非正、为零或非有限 */
    CapacityInvalid,

    /** 绳长不足井深，绳索余量为负 */
    RopeShort,

    /** 作业窗或单吊耗时非正、为零或非有限 */
    TimeInvalid,

    /** 入参含 NaN 或无穷；字段细分码未覆盖时的兜底归类 */
    NaNInput
}

/**
 * 井形归类：按高径比 h/d 分深井、常规、浅阔。
 * 为什么按高径比：同容积下深井绳更长、浅阔井桶更容易磕碰井壁，取用策略不同。
 */
enum class WellcurbformShape {
    /** 深井：高径比大于 2，起吊行程长 */
    Deep,

    /** 常规井：高径比 0.5 到 2 之间 */
    Standard,

    /** 浅阔井：高径比小于 0.5，水面宽而浅 */
    Wide
}

/**
 * 绳余分级：负余量已在前置校验拦截，不入本枚举；只区分宽裕与紧张。
 */
enum class WellcurbformMargin {
    /** 余量不小于 2 米，换绳与起落有缓冲 */
    Ample,

    /** 余量不足 2 米，起落须防磕碰井口 */
    Tight
}

/**
 * 取用可行性：综合桶容占比与绳余分级给出建议档。
 * 为什么单列一档：桶过大与绳过紧是两类不同的处置方向，混在布尔里无法分派。
 */
enum class WellcurbformFeasibility {
    /** 桶容适配、绳余宽裕，可正常取用 */
    Feasible,

    /** 桶容相对井容积偏大，单次容易抽干，建议换小桶 */
    BucketWide,

    /** 绳余紧张，起落须控速防磕碰 */
    RopeTight
}

/**
 * 批量折算汇总：供一次试算多组井具时落总账，不保存逐条入参。
 *
 * @param totalWaterL 各成功折算的日提水总量之和（升）
 * @param averageDrawL 成功条目单次提水体积均值（升）
 * @param entries 参与汇总的成功条目数
 * @param feasible 其中可行性为 Feasible 的条目数
 */
data class WellcurbformSummary(
    val totalWaterL: Double,
    val averageDrawL: Double,
    val entries: Int,
    val feasible: Int
)

/**
 * 折算结果落账。体积用升，余量用米，日可提次向下取整为整数次。
 *
 * @param wellVolumeL 井体总容积（升），按正圆柱 π(d/2)²·h 折算后乘 1000
 * @param singleDrawL 单次提水体积（升），桶容受井内可提水量封顶
 * @param ropeMarginM 绳索余量（米）= 绳长 − 井深，非负
 * @param dailyDrawCount 日可提次，时间侧与水量侧取小后向下取整
 * @param fillRatio 桶容对井体容积的占比，供判断桶相对井是否过大
 * @param circumferenceM 井壁周长（米）= π·d，供桶径与井壁间隙估算
 * @param aspectRatio 高径比 = 井深/井径，井形归类的依据
 * @param bucketsToFillWell 装满一井所需桶数（向上取整），反映桶与井的体量关系
 * @param dailyWaterL 日提水总量（升）= 单次提水 × 日可提次
 * @param shape 井形归类结果
 * @param marginGrade 绳余分级结果
 * @param waterPerMeterL 每米井深对应水量（升/米），供按水深估算可取水量
 * @param bucketFillDepthM 桶容在井筒内折合的水深（米），判断桶是否触底
 * @param feasibility 取用可行性建议档
 * @param diameterM 回显井径，便于结果自洽核对
 * @param depthM 回显井深，便于结果自洽核对
 */
data class WellcurbformResult(
    val wellVolumeL: Double,
    val singleDrawL: Double,
    val ropeMarginM: Double,
    val dailyDrawCount: Int,
    val fillRatio: Double,
    val circumferenceM: Double,
    val aspectRatio: Double,
    val bucketsToFillWell: Int,
    val dailyWaterL: Double,
    val shape: WellcurbformShape,
    val marginGrade: WellcurbformMargin,
    val waterPerMeterL: Double,
    val bucketFillDepthM: Double,
    val feasibility: WellcurbformFeasibility,
    val diameterM: Double,
    val depthM: Double
)

/**
 * 宿主状态：Empty 未入参，Ready 出结果带 Ok 码，Failed 带归因码与原因，
 * Degraded 为同族对齐占位档，本域不产生降级结果。
 */
sealed interface WellcurbformState {

    /** 尚未接收入参的初始态 */
    data object Empty : WellcurbformState

    /** 折算成功态；code 恒为 Ok，保留字段以便与 Failed 同构消费 */
    data class Ready(val result: WellcurbformResult, val code: WellcurbformCode) : WellcurbformState

    /** 校验失败态；reason 为人类可读归因，程序分支走 code */
    data class Failed(val code: WellcurbformCode, val reason: String) : WellcurbformState

    /** 降级占位：本域无降级路径，预留以对齐同族状态机 */
    data object Degraded : WellcurbformState
}
