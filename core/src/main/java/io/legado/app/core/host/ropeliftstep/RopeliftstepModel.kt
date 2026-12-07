package io.legado.app.core.host.ropeliftstep

/**
 * 提水分阶枚举：下桶、入水、起吊、摇升、卸水五阶，按吊重（千克）划分。
 * 边界归属约定：上界归入本阶（闭区间），即吊重恰等于某阶上界时落低一阶。
 * 为什么归低阶：吊重刚抵上界时动作仍属前一作业阶段，归低一阶可避免同一提水动作在两阶重复计数。
 */
enum class LiftStep(
    val code: String, // 机器可读阶码，便于注记表落库
    val label: String, // 人读阶名，供史志条目展示
    val lowerBound: Double, // 本阶下界（不含）；下桶阶下界取 0 作为起点
    val upperBound: Double, // 本阶上界（含）；卸水阶上界为正无穷
    val order: Int // 阶序：由下桶到卸水编号，便于比较作业先后
) {
    LOWER_BUCKET("lower_bucket", "下桶", 0.0, 5.0, 0),
    IMMERSE("immerse", "入水", 5.0, 15.0, 1),
    HOIST_START("hoist_start", "起吊", 15.0, 30.0, 2),
    CRANK_UP("crank_up", "摇升", 30.0, 50.0, 3),
    DISCHARGE("discharge", "卸水", 50.0, Double.POSITIVE_INFINITY, 4);

    /**
     * 是否为边界吊重：吊重恰等于本阶上界时为真，供注记标注"抵界"。
     */
    fun isAtUpperBound(load: Double): Boolean = load == upperBound

    /**
     * 本阶是否早于另一阶：按阶序比较，阶序小者作业在先。
     */
    fun earlierThan(other: LiftStep): Boolean = order < other.order
}

/**
 * 落阶结果：阶别、原吊重、是否抵界、错误码与说明。
 * 非法入参也返回确定对象：阶别给下桶作为中性兜底，错误码非 0 表示不可用。
 */
data class StepResult(
    val step: LiftStep, // 判定出的提水阶；非法入参时兜底为 LOWER_BUCKET
    val loadKg: Double, // 原始吊重值，单位千克；不做改写，便于回溯
    val isBoundary: Boolean, // 是否恰落在阶界上
    val errorCode: Int, // 0 成功；2001 吊重非有限；2002 吊重为负
    val message: String // 人读说明，供注记与排查
) {
    /** 是否为有效落阶：错误码为 0 才算通过 */
    val isOk: Boolean
        get() = errorCode == 0
}

/**
 * 分阶聚合统计口径：五阶各自计数，另记抵界条数、吊重极值、抵界率与残缺率。
 */
data class StepStats(
    val total: Int, // 传入落阶条目总数
    val lowerBucketCount: Int, // 下桶阶条数
    val immerseCount: Int, // 入水阶条数
    val hoistStartCount: Int, // 起吊阶条数
    val crankUpCount: Int, // 摇升阶条数
    val dischargeCount: Int, // 卸水阶条数
    val boundaryCount: Int, // 抵界条目数
    val invalidCount: Int, // 非法条目数
    val minLoadKg: Double, // 有效吊重最小值；无有效条目时为 0.0
    val maxLoadKg: Double, // 有效吊重最大值；无有效条目时为 0.0
    val averageLoadKg: Double, // 有效吊重均值；无有效条目时为 0.0
    val boundaryRatio: Double, // 抵界条目占有效条目比例，0 到 1
    val invalidRatio: Double, // 非法条目占总条目比例，0 到 1
    val loadRangeText: String // 有效吊重区间人读写法；无有效条目时为"无有效吊重"
)

/**
 * 两阶对照口径：作业先后次序、吊重差与对照结论。
 */
data class StepComparison(
    val leftStep: LiftStep, // 左条所属阶
    val rightStep: LiftStep, // 右条所属阶
    val loadGap: Double, // 两条吊重差（左减右），千克
    val laterId: String, // 较后一方标识：left、right、tie
    val note: String // 对照结论说明
)
