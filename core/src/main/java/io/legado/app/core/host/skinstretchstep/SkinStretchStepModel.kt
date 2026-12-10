package io.legado.app.core.host.skinstretchstep

/**
 * 蒙皮分阶模型：五阶工艺与四档张力边界收口。
 * 张力为工艺相对单位，不绑定物理量纲；边界值左闭右开，归属规则写死在宿主判定处并注释理由。
 */

/** 五阶工艺流程：选皮 → 浸软 → 上绷 → 踩鼓 → 钉边，顺序即工艺先后。 */
enum class StretchStage(val label: String, val order: Int) {
    PICK_HIDE("选皮", 1),
    SOAK("浸软", 2),
    STRETCH("上绷", 3),
    TAMP("踩鼓", 4),
    EDGE_NAIL("钉边", 5);

    /** 下一阶；末阶返回 null 表示工艺走完，调用方须判空，不假设永远有后继。 */
    fun nextStage(): StretchStage? = when (this) {
        PICK_HIDE -> SOAK
        SOAK -> STRETCH
        STRETCH -> TAMP
        TAMP -> EDGE_NAIL
        EDGE_NAIL -> null
    }

    /** 是否为末阶；钉边之后不再回阶补绷。 */
    fun isFinal(): Boolean = this == EDGE_NAIL
}

/** 四档张力边界常量集中管理；改档只动本对象，判定件不出现散见数值。 */
object StretchBoundary {
    const val B1 = 120.0   // 选皮/浸软分界
    const val B2 = 300.0   // 浸软/上绷分界
    const val B3 = 520.0   // 上绷/踩鼓分界
    const val B4 = 760.0   // 踩鼓/钉边分界
    const val MIN = 0.0    // 张力下限，低于零记非法
    const val MAX = 1000.0 // 张力参考上限，超出仍可落钉边阶，仅作注记

    /** 边界按升序排列，便于宿主逐档扫描而不硬写五次比较。 */
    fun ordered(): List<Double> = listOf(B1, B2, B3, B4)

    /** 档位数量：四档边界切成五段，边界数加一即段数。 */
    fun bandCount(): Int = ordered().size + 1
}

/** 分阶规格：张力档位 + 皮号注记；含水率与皮厚仅作工艺参考，批次号供追溯。 */
data class StretchSpec(
    val tensionLevel: Double,
    val hideId: String,
    val moisturePct: Double = 0.0,
    val thicknessMm: Double = 0.0,
    val batchId: String = "",
    val note: String = ""
)

/** 落阶结果：所属阶、所在张力区间、是否恰在边界值上、后继阶与原值留痕。 */
data class StretchResult(
    val stage: StretchStage,
    val lowerBound: Double,
    val upperBound: Double,
    val onBoundary: Boolean,
    val tensionLevel: Double,
    val nextStage: StretchStage?,
    val bandNote: String,
    val finalStage: Boolean
)

/** 分阶校验错误码：非法值收口为码，不抛异常。 */
enum class StepErrorCode {
    OK,
    EMPTY_INPUT,  // 皮号与张力同时缺省
    NOT_FINITE,   // NaN 或无穷值
    NEGATIVE,     // 张力低于下限
    BAD_MOISTURE  // 含水率越出 0–100，仅注记存疑
}

/** 宿主状态四态：Ready 落阶成功，Degraded 注记存疑仍可用，Empty 无输入，Failed 带错误码。 */
sealed class StretchState {
    object Empty : StretchState()
    data class Ready(val spec: StretchSpec, val result: StretchResult) : StretchState()
    data class Degraded(val spec: StretchSpec, val result: StretchResult?, val note: String) : StretchState()
    data class Failed(val code: StepErrorCode, val reason: String) : StretchState()
}

/** 宿主事件：落阶留痕，无副作用。 */
sealed class StretchEvent {
    object Submitted : StretchEvent()
    data class Placed(val stage: StretchStage) : StretchEvent()
    data class Advanced(val from: StretchStage, val to: StretchStage) : StretchEvent()
    data class Rejected(val code: StepErrorCode) : StretchEvent()
}

/** 阶段目录：五阶工艺说明与顺序索引集中管理，判定件不散落文案。 */
object StageCatalog {
    /** 每阶的工艺要点注记；文案只作展示，不参与落阶判定。 */
    fun description(stage: StretchStage): String = when (stage) {
        StretchStage.PICK_HIDE -> "检查皮料厚薄、残损与纹理"
        StretchStage.SOAK -> "浸泡回软，便于拉伸"
        StretchStage.STRETCH -> "上绷定位，初步张拉"
        StretchStage.TAMP -> "踩鼓匀劲，张力趋稳"
        StretchStage.EDGE_NAIL -> "钉边收口，固定成形"
    }

    /** 按工艺顺序反查阶段；越序返回 null，由调用方判空。 */
    fun byOrder(order: Int): StretchStage? =
        StretchStage.values().firstOrNull { it.order == order }

    /** 五阶中文名一览，顺序即工艺先后。 */
    fun allLabels(): List<String> = StretchStage.values().map { it.label }

    /** 阶段总数：枚举条目数，供面板核对五阶是否齐全。 */
    fun count(): Int = StretchStage.values().size

    /** 阶段到说明的对照表，顺序与枚举一致，供面板整表取用。 */
    fun descriptionMap(): Map<StretchStage, String> =
        StretchStage.values().associateWith { description(it) }
}

/** 档位表：四档边界与五阶一一对应，供面板逐档展示。 */
data class BandTable(
    val stages: List<StretchStage>,
    val boundaries: List<Double>
) {
    /** 按顺序取阶；越界返回 null，由调用方判空。 */
    fun stageAt(index: Int): StretchStage? = stages.getOrNull(index)
}

/** 错误码注记表：码值到人话，宿主只引用不重复书写。 */
object StepReasonTable {
    fun reasonOf(code: StepErrorCode): String = when (code) {
        StepErrorCode.OK -> "合法"
        StepErrorCode.EMPTY_INPUT -> "皮号与张力同时缺省"
        StepErrorCode.NOT_FINITE -> "张力含 NaN 或无穷值"
        StepErrorCode.NEGATIVE -> "张力低于下限"
        StepErrorCode.BAD_MOISTURE -> "含水率越出 0–100"
    }

    /** 全部错误码一览，供自检遍历分支覆盖。 */
    fun codes(): List<StepErrorCode> = StepErrorCode.values().toList()
}
