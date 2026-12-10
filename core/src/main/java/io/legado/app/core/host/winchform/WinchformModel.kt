package io.legado.app.core.host.winchform

import kotlin.math.PI

/**
 * 辘轳形制口径：只做提水工艺注记，不接井渠、水磨、扇车等相邻工种。
 * 几何关系：卷筒周长 = π × 卷筒直径；摇柄转一圈，桶被提上一个周长的绳长。
 * 所有常量集中在本对象，便于注记页核对口径，Host 与 Stats 不另造常数。
 */
object WinchformConstants {
    /** 标准满桶容量（升）：传统木斗注记常取一斗上下，缺实测桶容时按此折算 */
    const val BUCKET_CAPACITY_L = 12.0
    /** 绳头系留余量（米）：绳在卷筒上缠留与桶把系结的额外长度，不计入有效提程 */
    const val ROPE_MARGIN_M = 0.5
    /** 标准摇柄半径（米）：人体摇转最省力的握柄回转半径参照值 */
    const val REF_CRANK_RADIUS_M = 0.25
    /** 标准半径下每转耗时（秒）：人力匀速摇转的经验值，缺实测转速时使用 */
    const val BASE_TURN_SECONDS = 1.2
    /** 卷筒直径上限（米）：超过则视为形制残误，不参与计算 */
    const val MAX_DIAMETER_M = 2.0
    /** 摇柄半径上限（米）：摇柄过长会失去力矩优势，故设限 */
    const val MAX_CRANK_M = 1.5
    /** 井深上限（米）：本地注记覆盖的人工辘轳井深区间 */
    const val MAX_DEPTH_M = 200.0
    /** 正向下限（米）：小于该值视为零尺寸残误，避免除零与过小分母放大误差 */
    const val MIN_POSITIVE_M = 1e-6
}

/**
 * 形制输入：卷筒直径、摇柄半径、井深，三项均以米计。
 * 数据类保留原始入参，非法值也原样带回，便于注记排查残误来源。
 */
data class FormInput(
    val drumDiameter: Double, // 卷筒直径，米
    val crankRadius: Double, // 摇柄回转半径，米
    val wellDepth: Double // 井深（桶口到水面/井底提程），米
)

/**
 * 形制计算结果：每转提水量、绳长需求、单次提水耗时等派生量与错误码。
 * 非法入参也返回确定对象：派生量取中性兜底值，错误码非 0 表示不可用，禁止抛异常。
 */
data class FormResult(
    val input: FormInput, // 原始三项入参，不做改写
    val circumference: Double, // 卷筒周长，米；非法时兜底 0.0
    val ropePerTurn: Double, // 每转卷绳长，米；数值等同周长
    val turns: Double, // 一次提水所需转数；非法时兜底 0.0
    val ropeLengthNeeded: Double, // 绳长需求（提程加系留余量），米
    val volumePerTurnL: Double, // 每转提水量，升；按满桶容量分摊到各转
    val bucketVolumeL: Double, // 本次折算满桶容量，升
    val liftTimeSeconds: Double, // 单次提水耗时，秒；非法时兜底 0.0
    val leverageRatio: Double, // 出力比 = 摇柄半径 / 卷筒半径，越大越省力
    val errorCode: Int, // 0 成功；3001 非有限；3002 直径非正；3003 摇柄非正；3004 井深为负；3005 超上限；3006 低于下限
    val message: String // 人读说明，供注记与排查
) {
    /** 是否为有效形制：错误码为 0 才算通过 */
    val isOk: Boolean
        get() = errorCode == 0
}

/**
 * 形制聚合统计口径：逐条形制结果计数，另记转数、耗时、提水量、出力比的极值与均值。
 * 无效条目只计次，不摊进有效极值与均值，避免残误把均值拉偏。
 */
data class FormStats(
    val total: Int, // 传入形制条目总数
    val validCount: Int, // 有效条目数
    val invalidCount: Int, // 非法条目数
    val minTurns: Double, // 有效转数最小值；无有效条目时为 0.0
    val maxTurns: Double, // 有效转数最大值；无有效条目时为 0.0
    val averageTurns: Double, // 有效转数均值；无有效条目时为 0.0
    val minTimeSeconds: Double, // 有效耗时最小值，秒
    val maxTimeSeconds: Double, // 有效耗时最大值，秒
    val averageTimeSeconds: Double, // 有效耗时均值，秒
    val averageVolumePerTurnL: Double, // 每转提水量均值，升
    val averageLeverage: Double, // 出力比均值；无有效条目时为 0.0
    val invalidRatio: Double, // 非法条目占总条目比例，0 到 1
    val depthRangeText: String // 有效井深区间人读写法；无有效条目时为"无有效井深"
)

/**
 * 两则形制对照：出力比高低、转数多少与对照结论。
 * 任一则无效时结论记为持平，不抛异常。
 */
data class FormComparison(
    val leftResult: FormResult, // 左则形制结果
    val rightResult: FormResult, // 右则形制结果
    val leverageGap: Double, // 出力比差（左减右）
    val turnsGap: Double, // 转数差（左减右）
    val betterId: String, // 较省力一方标识：left、right、tie
    val note: String // 对照结论说明
)
