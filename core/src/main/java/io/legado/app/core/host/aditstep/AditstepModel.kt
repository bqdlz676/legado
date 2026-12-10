package io.legado.app.core.host.aditstep

/**
 * 开采阶枚举：露天、浅井、斜巷、竖井、深井五阶，按硐深划分。
 * 边界归属约定：上界归入本阶（闭区间），即深度恰等于某阶上界时落低一阶。
 * 为什么归低阶：史志注记按"深度已抵该阶上限"入册，边界值归低一阶可避免同一硐段在两阶重复计数。
 */
enum class MineStep(
    val code: String, // 机器可读阶码，便于注记表落库
    val label: String, // 人读阶名，供史志条目展示
    val lowerBound: Double, // 本阶下界（不含）；露天阶下界取 0 作为起点
    val upperBound: Double, // 本阶上界（含）；深井阶上界为正无穷
    val order: Int // 阶序：由浅到深编号，便于比较两阶深浅
) {
    OPEN_PIT("open_pit", "露天", 0.0, 10.0, 0),
    SHALLOW_SHAFT("shallow_shaft", "浅井", 10.0, 40.0, 1),
    INCLINED_ADIT("inclined_adit", "斜巷", 40.0, 100.0, 2),
    VERTICAL_SHAFT("vertical_shaft", "竖井", 100.0, 300.0, 3),
    DEEP_SHAFT("deep_shaft", "深井", 300.0, Double.POSITIVE_INFINITY, 4);

    /**
     * 是否为边界深度：深度恰等于本阶上界时为真，供注记标注"抵界"。
     * 为什么单独判定：抵界条目需在注记里提示"已抵上限"，与阶内中段区别留痕。
     */
    fun isAtUpperBound(depth: Double): Boolean = depth == upperBound

    /**
     * 本阶是否浅于另一阶：按阶序比较，阶序小者更浅。
     * 为什么用阶序而非深度：阶别先于具体深度确定，跨阶深浅以阶序为准，避免同阶内深度差干扰。
     */
    fun shallowerThan(other: MineStep): Boolean = order < other.order
}

/**
 * 落阶结果：阶别、原深度、是否抵界、错误码与说明。
 * 非法入参也返回确定对象：阶别给露天作为中性兜底，错误码非 0 表示不可用。
 */
data class StepResult(
    val step: MineStep, // 判定出的开采阶；非法入参时兜底为 OPEN_PIT
    val depth: Double, // 原始深度值，单位米；不做改写，便于回溯
    val isBoundary: Boolean, // 是否恰落在阶界上
    val errorCode: Int, // 0 成功；2001 深度非有限；2002 深度为负
    val message: String // 人读说明，供注记与排查
) {
    /**
     * 是否为有效落阶：错误码为 0 才算通过。
     * 为什么以错误码为准：兜底阶别可能与正常阶同名，单凭 step 字段无法区分合法与残误条目。
     */
    val isOk: Boolean
        get() = errorCode == 0
}

/**
 * 分阶聚合统计口径：五阶各自计数，另记抵界条数、深度极值、抵界率与残缺率。
 * 为什么成只读快照：统计只作注记展示，判定不反查统计字段，避免计数结果回写落阶口径。
 */
data class StepStats(
    val total: Int, // 传入落阶条目总数
    val openPitCount: Int, // 露天阶条数
    val shallowCount: Int, // 浅井阶条数
    val inclinedCount: Int, // 斜巷阶条数
    val verticalCount: Int, // 竖井阶条数
    val deepCount: Int, // 深井阶条数
    val boundaryCount: Int, // 抵界条目数
    val invalidCount: Int, // 非法条目数
    val minDepth: Double, // 有效深度最小值；无有效条目时为 0.0
    val maxDepth: Double, // 有效深度最大值；无有效条目时为 0.0
    val averageDepth: Double, // 有效深度均值；无有效条目时为 0.0
    val boundaryRatio: Double, // 抵界条目占有效条目比例，0 到 1
    val invalidRatio: Double, // 非法条目占总条目比例，0 到 1
    val depthRangeText: String // 有效深度区间人读写法；无有效条目时为"无有效深度"
)

/**
 * 两阶对照口径：深浅次序、深度差与对照结论。
 * 为什么把结论与原始阶别一并带出：注记层直接渲染即可，不必回头重算对照。
 */
data class StepComparison(
    val leftStep: MineStep, // 左条所属阶
    val rightStep: MineStep, // 右条所属阶
    val depthGap: Double, // 两条深度差（左减右），米
    val deeperId: String, // 较深一方标识：left、right、tie
    val note: String // 对照结论说明
)
