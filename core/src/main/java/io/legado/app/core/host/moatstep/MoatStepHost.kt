package io.legado.app.core.host.moatstep

/**
 * 防御等级五阶判定宿主。
 * 口径：百分制分值落入夯/版筑/砖包/瓮城/多重五阶；阶边界与等值归属写死，
 * 越界分值兜底最低阶并返回错误码，不抛异常。
 */
object MoatStepHost {

    /** 错误码 0：分值合法，落阶结果可信。 */
    const val ERR_OK = 0

    /** 错误码 1：分值低于 0 或高于 100，落阶结果仅作兜底。 */
    const val ERR_SCORE_OUT_OF_RANGE = 1

    /** 全部阶边界表：按枚举顺序排列，相邻阶首尾相接、不留空档。 */
    fun boundaries(): List<StageBoundary> = DefenseStage.values().map {
        StageBoundary(it, it.minScore, it.maxScore)
    }

    /** 全部阶序列表：由低到高，供遍历落榜与路径拼接。 */
    fun stages(): List<DefenseStage> = DefenseStage.values().toList()

    /** 阶数：固定五阶，与 Model 层 STAGE_COUNT 对齐。 */
    fun stageCount(): Int = DefenseStage.values().size

    /** 按名次取阶；名次越界返回 null，调用方兜底夯土。 */
    fun stageAtRank(rank: Int): DefenseStage? = DefenseStage.values().getOrNull(rank)

    /** 两阶是否相邻：名次差一为邻阶，跨阶升 path 时可据此判断跳级。 */
    fun isAdjacent(a: DefenseStage, b: DefenseStage): Boolean =
        kotlin.math.abs(a.ordinal - b.ordinal) == 1

    /** 阶分值中心：上下界均值，供阶间参照点使用。 */
    fun scoreCenter(stage: DefenseStage): Double =
        (stage.minScore + stage.maxScore).toDouble() / 2.0

    /** 全部阶名汉文列表：按阶序排列，落榜列序以此为准。 */
    fun allLabels(): List<String> = DefenseStage.values().map { it.label }

    /** 阶分值跨度：上界减下界，五阶跨度均为 19，改边界时以此复核。 */
    fun scoreSpan(stage: DefenseStage): Int = stage.maxScore - stage.minScore

    /** 是否最高阶：多重阶为防御顶点。 */
    fun isTopStage(stage: DefenseStage): Boolean = stage == DefenseStage.DUOCHONG

    /** 是否最低阶：夯土阶为防御起点。 */
    fun isBottomStage(stage: DefenseStage): Boolean = stage == DefenseStage.HANGTU

    /** 是否边界阶：最低阶或最高阶，处于五阶序列两端。 */
    fun isEdgeStage(stage: DefenseStage): Boolean = isBottomStage(stage) || isTopStage(stage)

    /** 阶名次汉文：一阶到五阶，供注记排序使用。 */
    fun stageRankName(stage: DefenseStage): String = "第${stage.ordinal + 1}阶"

    /**
     * 阶边界汉文注记：阶名加分值区间，一行落榜。
     * 为什么由 Host 拼：区间上下界来自枚举，注记与落阶口径同源，避免文案另写一张表。
     */
    fun describeBoundary(stage: DefenseStage): String =
        "%s %d–%d 分".format(stage.label, stage.minScore, stage.maxScore)

    /**
     * 分值在本阶内的相对位置，截断到 [0,1]。
     * 为什么先落阶再算位置：越界分值没有所属阶，相对位置以兜底阶边界为准。
     */
    fun relativePosition(score: Int): Double {
        val assigned = assign(score)
        val span = scoreSpan(assigned.stage)
        if (span <= 0) return 0.5
        val clamped = clampScore(score)
        return ((clamped - assigned.stage.minScore).toDouble() / span).coerceIn(0.0, 1.0)
    }

    /** 取单阶边界；枚举固定五阶，不存在查不到的情形。 */
    fun boundaryOf(stage: DefenseStage): StageBoundary =
        StageBoundary(stage, stage.minScore, stage.maxScore)

    /**
     * 分值是否落在合法百分制区间内。
     * 为什么先判合法再落阶：越界分值没有所属阶，落阶结果只能作兜底，须靠此门区分。
     */
    fun isValidScore(score: Int): Boolean = score in SCORE_MIN..SCORE_MAX

    /**
     * 落阶判定主入口。
     * 等值归属写死：边界值归本阶下界，例如 20 归版筑而不归夯土；
     * 越界分值兜底夯土阶，同时置错误码，调用方按 errorCode 决定是否采信。
     */
    fun assign(score: Int): StageAssigned {
        if (!isValidScore(score)) {
            val fallback = DefenseStage.HANGTU
            return StageAssigned(fallback, score, boundaryOf(fallback), ERR_SCORE_OUT_OF_RANGE)
        }
        val stage = DefenseStage.values().first { score >= it.minScore && score <= it.maxScore }
        return StageAssigned(stage, score, boundaryOf(stage), ERR_OK)
    }

    /** 阶序名次：夯土 0，多重 4，供升阶路径与阶间比较使用。 */
    fun stageOrder(stage: DefenseStage): Int = stage.ordinal

    /**
     * 两阶比较：返回负数表示 a 低于 b，正数表示 a 高于 b。
     * 适用条件：只比较阶序，不比较具体分值；同分不同阶的情形不会出现。
     */
    fun compare(a: DefenseStage, b: DefenseStage): Int = a.ordinal - b.ordinal

    /**
     * 阶间升阶路径：从低阶到高阶经过的全部阶（含两端）。
     * 反向调用时自动交换起讫，保证路径始终由低到高排列。
     */
    fun upgradePath(from: DefenseStage, to: DefenseStage): List<DefenseStage> {
        val low = kotlin.math.min(from.ordinal, to.ordinal)
        val high = kotlin.math.max(from.ordinal, to.ordinal)
        return DefenseStage.values().slice(low..high).toList()
    }

    /** 阶名汉文注记：直接取枚举 label，落榜文案与枚举保持单一来源。 */
    fun describeStage(stage: DefenseStage): String = stage.label

    /** 阶中分分值：上下界取中取整，供阶间参照点使用。 */
    fun midScore(stage: DefenseStage): Int = (stage.minScore + stage.maxScore) / 2

    /**
     * 是否落在阶边界上：等于任一阶下界或上界即算边界分。
     * 为什么单独判定：边界分是等值归属的分界点，统计侧需单列复核，不能与阶内分混算。
     */
    fun isBoundaryScore(score: Int): Boolean {
        return DefenseStage.values().any { score == it.minScore || score == it.maxScore }
    }

    /** 全部阶边界分值：下界与上界合并去重，顺序按阶序排列。 */
    fun boundaryScores(): List<Int> {
        val out = ArrayList<Int>()
        for (stage in DefenseStage.values()) {
            if (!out.contains(stage.minScore)) out.add(stage.minScore)
            if (!out.contains(stage.maxScore)) out.add(stage.maxScore)
        }
        return out
    }

    /**
     * 升阶差距：两阶名次差的绝对值。
     * 适用条件：只衡量阶数跨度，不代表分值差；跨几阶由 ordinal 直接相减。
     */
    fun upgradeGap(from: DefenseStage, to: DefenseStage): Int =
        kotlin.math.abs(from.ordinal - to.ordinal)

    /** 分值截断到百分制区间：越界分值收敛到 0 或 100，供兜底展示使用。 */
    fun clampScore(score: Int): Int = when {
        score < SCORE_MIN -> SCORE_MIN
        score > SCORE_MAX -> SCORE_MAX
        else -> score
    }

    /** 分值对应阶名：越界分值兜底夯土阶名，不抛异常。 */
    fun stageLabel(score: Int): String = assign(score).stage.label

    /**
     * 分值汉文注记：阶名加原始分值，一行落榜。
     * 为什么保留原始分值：落榜要同时看阶名与越界原值，单给阶名会丢掉越界留痕。
     */
    fun scoreLabel(score: Int): String = "%s（%d 分）".format(stageLabel(score), score)

    /** 两分值比较：先比合法落阶，阶相同再比分值本身。 */
    fun compareScore(a: Int, b: Int): Int {
        val stageDiff = compare(assign(a).stage, assign(b).stage)
        if (stageDiff != 0) return stageDiff
        return a - b
    }

    /**
     * 离分值最近的阶边界分值；同距时取较低边界，结果确定。
     * 适用条件：用于标注分值处于阶内位置，不参与落阶判定。
     */
    fun nearestBoundary(score: Int): Int {
        val bounds = boundaryScores()
        return bounds.minByOrNull { kotlin.math.abs(it - score) } ?: SCORE_MIN
    }

    /**
     * 落阶结果中文注记：阶名、分值、边界区间一行汇总。
     * 为什么带上错误码注记：兜底落阶与合法落阶外观相近，须在文案上标明是否越界。
     */
    fun describeAssignment(a: StageAssigned): String =
        "%s（%d 分，区间 %d–%d，%s）".format(
            a.stage.label,
            a.score,
            a.boundary.lower,
            a.boundary.upper,
            describeErrorCode(a.errorCode)
        )

    /** 错误码中文注记：供落榜与测试断言引用。 */
    fun describeErrorCode(code: Int): String = when (code) {
        ERR_OK -> "分值合法"
        ERR_SCORE_OUT_OF_RANGE -> "分值越界，兜底最低阶"
        else -> "未知错误码"
    }
}
