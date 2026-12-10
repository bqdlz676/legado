package io.legado.app.core.host.presspowderstep

/**
 * 压粉分阶注记：把香篆压粉流程切成五阶，并按压实力度落阶。
 * 只做工序判定，不引用炉具、烟气、香灰或篆刻相关模块。
 */

/** 分阶错误码：与 Host 校验分支一一对应。 */
object StepError {
    const val OK = 0
    const val ERR_NONFINITE = 1
    const val ERR_OUT_OF_RANGE = 2
}

/** 五阶工序：index 为工序先后顺序，forceLow/forceHigh 是该阶对应的力度区间（0–100 量表）。 */
enum class PowderStage(
    val index: Int,
    val label: String,
    val forceLow: Double,
    val forceHigh: Double,
    val note: String
) {
    // 铺灰：只整平灰面，不向粉槽施压，力度区间最左端。
    SPREAD(0, "铺灰", 0.0, 20.0, "整平炉灰，不施压"),
    // 置模：手扶篆模定位，仅承托不下压，力度轻。
    SET(1, "置模", 20.0, 45.0, "定位篆模，轻扶稳位"),
    // 填粉：香粉松填入槽，压实尚未开始，力度偏松。
    FILL(2, "填粉", 45.0, 70.0, "松填粉层，留压实余量"),
    // 压实：逐层加压使粉柱定型，力度中等偏上。
    PACK(3, "压实", 70.0, 90.0, "逐层匀压，粉柱紧实"),
    // 起模：定压后垂直起模，力度落在量表最高段。
    LIFT(4, "起模", 90.0, 100.0, "定压定型，垂直起模");

    companion object {
        // 按工序顺序取阶，越界 index 返回铺灰阶作兜底，不抛异常。
        fun at(index: Int): PowderStage = entries.firstOrNull { it.index == index } ?: SPREAD
    }
}

/** 落阶输入：力度为 0–100 的量表值；hint 用于上层传入期望工序，Host 只做校验不改写。 */
data class StepInput(
    val force: Double,
    val hint: Int = -1
)

/** 落阶结果：ok=false 时带错误码，stage 字段给铺灰阶兜底，数值字段为确定值。 */
data class StepResult(
    val ok: Boolean,
    val errorCode: Int,
    val stage: PowderStage,
    val force: Double,
    val bandLabel: String,
    val boundaryHit: Boolean,
    val message: String
) {
    companion object {
        fun fail(code: Int, message: String, force: Double): StepResult =
            StepResult(
                ok = false,
                errorCode = code,
                stage = PowderStage.SPREAD,
                force = force,
                bandLabel = "",
                boundaryHit = false,
                message = message
            )
    }
}

/** 分阶判定纯函数：边界归属规则写死在此处，Host 与测试共用。 */
object StepMath {

    // 边界值集合：20 / 45 / 70 / 90，用于标记一次判定是否恰好压在阶界上。
    private val BOUNDARIES = listOf(20.0, 45.0, 70.0, 90.0)

    // 等值比较容差：量表值为实测浮点，边界命中判定用 1e-9 epsilon 吸收取整误差。
    private const val EPS = 1e-9

    /**
     * 落阶规则：除末阶外均为左闭右开 [low, high)，末阶 [90,100] 闭右。
     * 理由：边界值归低阶——上一阶刚结束、下一阶尚未开始，闭左开右可避免同一力度被两阶重复判定；
     * 末阶右侧再无更高工序承接，故闭右。测试对 20/45/70/90 四点逐一刻死归属。
     */
    fun resolveStage(force: Double): PowderStage = when {
        force < PowderStage.SET.forceLow -> PowderStage.SPREAD
        force < PowderStage.FILL.forceLow -> PowderStage.SET
        force < PowderStage.PACK.forceLow -> PowderStage.FILL
        force < PowderStage.LIFT.forceLow -> PowderStage.PACK
        else -> PowderStage.LIFT
    }

    // 落阶下标：与 resolveStage 同口径，供工序顺序校验直接比对。
    fun resolveStageIndex(force: Double): Int = resolveStage(force).index

    /** 是否恰好落在阶界：与四个边界值之一差值在 epsilon 内即记命中。 */
    fun isBoundary(force: Double): Boolean =
        BOUNDARIES.any { Math.abs(it - force) <= EPS }

    /** 工序推进：返回下一阶；已在起模阶时原地返回起模阶，不产生 null。 */
    fun nextStage(current: PowderStage): PowderStage =
        if (current.index >= PowderStage.LIFT.index) PowderStage.LIFT
        else PowderStage.at(current.index + 1)

    // 各阶计划用时秒数：铺灰整平最费时，起模最快；与力度档位一一对应。
    private val DURATION_SEC = mapOf(
        PowderStage.SPREAD to 60,
        PowderStage.SET to 30,
        PowderStage.FILL to 90,
        PowderStage.PACK to 120,
        PowderStage.LIFT to 20
    )

    /** 单阶计划时长：未登记的阶返回零秒，不抛异常。 */
    fun durationOf(stage: PowderStage): Int = DURATION_SEC[stage] ?: 0

    /** 全程排程：按工序顺序累计用时，供实操对照节奏快慢。 */
    fun schedule(): List<StepSchedule> {
        var cum = 0
        return PowderStage.entries.map { stage ->
            val dur = durationOf(stage)
            cum += dur
            StepSchedule(
                stage = stage,
                order = stage.index,
                durationSec = dur,
                forceBand = "${stage.forceLow}-${stage.forceHigh}",
                cumulativeSec = cum
            )
        }
    }

    /** 阶入口力度：即区间下界，推进时力度按档位下界逐级抬升。 */
    fun rampFrom(current: PowderStage): Double = current.forceLow

    // 工序顺序是否合法：下标须非递减，回流到前序工序视为排程错误。
    fun sequenceValid(indices: List<Int>): Boolean {
        for (i in 1 until indices.size) {
            if (indices[i] < indices[i - 1]) return false
        }
        return true
    }

    /** 是否末阶：起模阶之后无后续工序。 */
    fun isLastStage(stage: PowderStage): Boolean =
        stage.index == PowderStage.LIFT.index

    /** 力度区间中点：供界面刻度居中显示，区间非正也能给出确定值。 */
    fun bandMid(stage: PowderStage): Double =
        (stage.forceLow + stage.forceHigh) / 2.0
}

/** 单阶工序计划：顺序、计划时长、力度区间、累计用时。 */
data class StepSchedule(
    val stage: PowderStage,
    val order: Int,
    val durationSec: Int,
    val forceBand: String,
    val cumulativeSec: Int
)

/** 工序推进明细：从哪阶到哪阶、力度变化量、说明。 */
data class StepAdvance(
    val from: PowderStage,
    val to: PowderStage,
    val forceDelta: Double,
    val note: String
)
