package io.legado.app.core.host.weavestage

/**
 * 编织分阶注记：按篾宽把工艺过程切成五阶——破篾 / 起底 / 编身 / 收口 / 上提梁。
 * 分阶只看篾宽一项；口径与身高作为上下文随结果回显，不参与落阶。
 * 非法输入返回错误码对象，不抛异常、不置 null。
 */

/** 五阶枚举：code 即工序序号，label 为工序名，bandLow / bandHigh 为篾宽档位区间。 */
enum class WeaveStage(
    val code: Int,
    val label: String,
    val bandLow: Double,
    val bandHigh: Double,
    val note: String
) {
    // 破篾：细篾备料段，最细一档；区间下限不设工艺下界，由校验层拦非正数
    SPLIT(0, "破篾", 0.0, 1.0, "劈丝起料，篾片最薄最窄"),
    // 起底：1.0mm 及以上转入，边界归本高阶档
    BASE(1, "起底", 1.0, 2.0, "铺经打络，扎定篓底"),
    // 编身：2.0mm 及以上转入，主壁编织档
    BODY(2, "编身", 2.0, 3.5, "经纬交织，围成器身"),
    // 收口：3.5mm 及以上转入，篾料加粗以压住口沿
    RIM(3, "收口", 3.5, 5.0, "回折锁口，加固沿边"),
    // 上提梁：5.0mm 及以上转入，承重件最宽一档
    HANDLE(4, "上提梁", 5.0, Double.POSITIVE_INFINITY, "穿梁系提，承整篓重量")
}

/** 错误码表：0 成功，1 非有限值，2 非正数。 */
object StageErrorCode {
    const val OK = 0
    const val ERR_NAN = 1
    const val ERR_NON_POSITIVE = 2
}

/** 分阶输入：篾宽为落阶依据；口径、身高仅作上下文回显。 */
data class WeaveStageInput(
    val stripWidth: Double,
    val diameter: Double = 0.0,
    val height: Double = 0.0
)

/** 分阶输出：命中工序与档位区间；非法条目 stageCode 置 -1。 */
data class WeaveStageResult(
    val stripWidth: Double,
    val stageCode: Int,
    val stageLabel: String,
    val bandLow: Double,
    val bandHigh: Double,
    // 是否恰落在分界值上：供统计层单独盘点边界归属样本
    val boundaryHit: Boolean,
    // 口径上下文回显：不参与落阶，仅随结果留痕
    val diameter: Double,
    // 身高上下文回显：同上
    val height: Double,
    // 下一阶做工提示：给出转入相邻工序时的备料要点
    val nextHint: String,
    val errorCode: Int,
    val errorMessage: String?
)

/** 跃迁报告：两工序之间的跨度、相邻性、方向与一句话结论。 */
data class TransitionReport(
    val fromCode: Int,
    val toCode: Int,
    val span: Int,
    val adjacent: Boolean,
    val direction: String,
    val conclusion: String
)

/** 分界值表：与枚举档位一一对应；归属规则写死在 classify 注释里。 */
object StageBoundaries {
    const val B1 = 1.0
    const val B2 = 2.0
    const val B3 = 3.5
    const val B4 = 5.0
}

/** 分阶判定核心：纯函数，边界归属规则全局统一。 */
object WeaveStageClassifier {

    // 归属规则：边界归高阶（右档）。理由：篾宽一旦达到分界值，刚度已满足上一档
    // 工序要求，按就高不就低排产，避免细篾误用粗工、粗篾误下细工。
    // 档位因此为左闭右开：[B1, B2) 起底、[B2, B3) 编身、[B3, B4) 收口、[B4, ∞) 提梁；
    // 破篾为最细段，w < B1。

    private fun messageOf(code: Int): String? = when (code) {
        StageErrorCode.OK -> null
        StageErrorCode.ERR_NAN -> "篾宽为 NaN 或无穷大，不可落阶"
        StageErrorCode.ERR_NON_POSITIVE -> "篾宽必须为正数"
        else -> "未知错误"
    }

    /** 兼容单参入口：只给篾宽时按无上下文样本处理。 */
    fun classify(stripWidth: Double): WeaveStageResult = classify(WeaveStageInput(stripWidth))

    /** 主判定入口：先数值域、后正负、再落阶；上下文字段随结果回显。 */
    fun classify(input: WeaveStageInput): WeaveStageResult {
        val stripWidth = input.stripWidth
        if (!stripWidth.isFinite()) {
            return WeaveStageResult(
                stripWidth = stripWidth,
                stageCode = -1,
                stageLabel = "",
                bandLow = 0.0,
                bandHigh = 0.0,
                boundaryHit = false,
                diameter = 0.0,
                height = 0.0,
                nextHint = "",
                errorCode = StageErrorCode.ERR_NAN,
                errorMessage = messageOf(StageErrorCode.ERR_NAN)
            )
        }
        if (stripWidth <= 0.0) {
            return WeaveStageResult(
                stripWidth = stripWidth,
                stageCode = -1,
                stageLabel = "",
                bandLow = 0.0,
                bandHigh = 0.0,
                boundaryHit = false,
                diameter = 0.0,
                height = 0.0,
                nextHint = "",
                errorCode = StageErrorCode.ERR_NON_POSITIVE,
                errorMessage = messageOf(StageErrorCode.ERR_NON_POSITIVE)
            )
        }
        val b = StageBoundaries
        // 四档边界值逐一比对：恰等任一界值即标记 boundaryHit，便于验收归属结论
        val boundaryHit = stripWidth == b.B1 || stripWidth == b.B2 ||
            stripWidth == b.B3 || stripWidth == b.B4
        // 左闭右开逐级落档：先判最粗档再回退，避免区间重叠
        val stage = when {
            stripWidth >= b.B4 -> WeaveStage.HANDLE
            stripWidth >= b.B3 -> WeaveStage.RIM
            stripWidth >= b.B2 -> WeaveStage.BODY
            stripWidth >= b.B1 -> WeaveStage.BASE
            else -> WeaveStage.SPLIT
        }
        return WeaveStageResult(
            stripWidth = stripWidth,
            stageCode = stage.code,
            stageLabel = stage.label,
            bandLow = stage.bandLow,
            bandHigh = stage.bandHigh,
            boundaryHit = boundaryHit,
            diameter = input.diameter,
            height = input.height,
            nextHint = hintOf(stage),
            errorCode = StageErrorCode.OK,
            errorMessage = null
        )
    }

    // 各阶转入下一工序的备料提示：按工序顺序写死，便于界面随阶落字
    private fun hintOf(stage: WeaveStage): String = when (stage) {
        WeaveStage.SPLIT -> "转起底：备齐底经，扎定络口"
        WeaveStage.BASE -> "转编身：续织壁面，保持经纬间距"
        WeaveStage.BODY -> "转收口：篾料加粗，回折压边"
        WeaveStage.RIM -> "转提梁：选承重宽篾，穿系扣牢"
        WeaveStage.HANDLE -> "成篓校验：查底身口梁四处结实度"
    }
}

/** 工序跃迁判定：两阶之间的跨度、相邻性与方向，供排产与质检核对。 */
object StageTransition {

    // 跨度：阶次序号之差的绝对值；跨几阶就是几道工序的距离
    fun span(fromCode: Int, toCode: Int): Int = kotlin.math.abs(fromCode - toCode)

    // 相邻：跨度为 1 才算上下工序直连；跨两阶及以上属于跳档，需复核排产
    fun adjacent(fromCode: Int, toCode: Int): Boolean = span(fromCode, toCode) == 1

    // 方向：升阶 / 降阶 / 同位；质检沿工艺顺序巡检时据此判断走向
    fun direction(fromCode: Int, toCode: Int): String = when {
        toCode > fromCode -> "升阶"
        toCode < fromCode -> "降阶"
        else -> "同位"
    }

    // 跃迁结论一句话：相邻给通过提示，跳档给复核提示，非法阶次给存疑提示
    fun describe(fromCode: Int, toCode: Int): String {
        if (fromCode < 0 || toCode < 0) return "阶次非法，不可判跃迁"
        if (adjacent(fromCode, toCode)) return "相邻工序，可顺次转款"
        if (fromCode == toCode) return "停留本阶，续做工序"
        return "跨 ${span(fromCode, toCode)} 阶，需复核排产跨度"
    }

    // 下一阶序号：末阶之后返回 -1，表示工序链已到终点
    fun nextCode(code: Int): Int = if (code >= WeaveStage.HANDLE.code) -1 else code + 1

    // 上一阶序号：首阶之前返回 -1，表示工序链已到起点
    fun prevCode(code: Int): Int = if (code <= WeaveStage.SPLIT.code) -1 else code - 1

    // 按序号反查工序：非法序号返回 null，供报表层做容错展示
    fun stageByCode(code: Int): WeaveStage? = listOf(
        WeaveStage.SPLIT,
        WeaveStage.BASE,
        WeaveStage.BODY,
        WeaveStage.RIM,
        WeaveStage.HANDLE
    ).firstOrNull { it.code == code }

    // 工序链全长：五阶常量，供排产表计算工序节点数
    fun stageCount(): Int = 5
}
