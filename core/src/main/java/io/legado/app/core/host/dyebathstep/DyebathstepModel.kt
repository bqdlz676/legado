package io.legado.app.core.host.dyebathstep

/**
 * 浸染分阶模块（dyebathstep）：按累计浸染次数把批次判入五阶。
 * 五阶：制靛 / 建缸 / 初染 / 复染 / 固色；四条边界把五阶切开。
 */

/** 阶位枚举：label 为工艺名，tier 为对应档位名，供台账直接展示 */
enum class DyeStage(val label: String, val tier: String) {
    /** 制靛：备料还原阶段，布尚未下缸 */
    INDIGO_MAKING("制靛", "备料档"),

    /** 建缸：试缸调碱阶段，少量试浸探缸性 */
    VAT_BUILDING("建缸", "试缸档"),

    /** 初染：头几道浸染，挂底色 */
    FIRST_DYE("初染", "短染档"),

    /** 复染：反复出缸氧化叠色，加深蓝度 */
    RE_DYE("复染", "常染档"),

    /** 固色：末段浸染兼氧化固着，锁色牢度 */
    FIXING("固色", "深染档")
}

/** 边界一：满 1 次进入建缸；边界值归高阶（见 Host 注释） */
const val BOUNDARY_BUILDING = 1.0

/** 边界二：满 3 次进入初染 */
const val BOUNDARY_FIRST = 3.0

/** 边界三：满 6 次进入复染 */
const val BOUNDARY_REDYE = 6.0

/** 边界四：满 11 次进入固色 */
const val BOUNDARY_FIXING = 11.0

/** 分阶结果：stage 恒为有效枚举，非法入参回错误码而不是抛异常 */
data class StepResult(
    val stage: DyeStage,
    val tier: String,
    val dips: Double,
    val boundaryHit: Boolean,
    val errorCode: Int,
    val note: String
)

/** 错误码登记：0 为落阶成功，其余为非法入参 */
object StepCode {
    /** 落阶成功 */
    const val OK = 0
    /** 浸染次数为负：计数方向反了 */
    const val NEGATIVE = 3
    /** 入参含 NaN 或无穷：脏值不参与分阶 */
    const val DIRTY_FLOAT = 4
}

/** 边界判定口径集中在此，Host 与测试共用，避免阈值两处漂移 */
object StepBoundaries {

    /** 是否恰好压在四条边界之一上；浮点按精确等值判定，调用方传入整数次数 */
    fun isBoundary(dips: Double): Boolean {
        return dips == BOUNDARY_BUILDING || dips == BOUNDARY_FIRST ||
            dips == BOUNDARY_REDYE || dips == BOUNDARY_FIXING
    }

    /** 全部边界值清单：统计边界命中次数时遍历用 */
    fun all(): List<Double> {
        return listOf(BOUNDARY_BUILDING, BOUNDARY_FIRST, BOUNDARY_REDYE, BOUNDARY_FIXING)
    }
}

/** 两次浸染间氧化停歇分钟数：出缸晾氧化再入下一次，歇足才显色匀 */
const val REST_PER_DIP_MINUTES = 10.0

/** 阶位区间档案：下界含边界、上界排他，与 Host 归属口径保持一致 */
data class StageRange(val stage: DyeStage, val lower: Double, val upper: Double?)

/** 分阶扩展档案：在落阶结果上补记停歇建议、阶序与所属区间 */
data class StepProfile(
    val result: StepResult,
    val restMinutes: Double,
    val stageOrder: Int,
    val range: StageRange
)

/** 阶位查表集：顺序、区间与工艺描述集中维护，Host 与 Stats 共用 */
object StepTable {

    /** 五阶顺序号：0 制靛 … 4 固色，台账按序排程 */
    fun orderOf(stage: DyeStage): Int = stage.ordinal

    /** 阶位区间清单：upper 为 null 表示无上界（固色阶段） */
    fun ranges(): List<StageRange> = listOf(
        StageRange(DyeStage.INDIGO_MAKING, 0.0, BOUNDARY_BUILDING),
        StageRange(DyeStage.VAT_BUILDING, BOUNDARY_BUILDING, BOUNDARY_FIRST),
        StageRange(DyeStage.FIRST_DYE, BOUNDARY_FIRST, BOUNDARY_REDYE),
        StageRange(DyeStage.RE_DYE, BOUNDARY_REDYE, BOUNDARY_FIXING),
        StageRange(DyeStage.FIXING, BOUNDARY_FIXING, null)
    )

    /** 阶位工艺描述：供批注栏直接取用，文案与枚举标签分开维护 */
    fun describe(stage: DyeStage): String = when (stage) {
        DyeStage.INDIGO_MAKING -> "备料还原，布未下缸"
        DyeStage.VAT_BUILDING -> "试缸调碱，探缸性"
        DyeStage.FIRST_DYE -> "头几道浸染，挂底色"
        DyeStage.RE_DYE -> "反复氧化叠色，加深蓝度"
        DyeStage.FIXING -> "末段固着，锁色牢度"
    }
}

/** 两次入缸间隔分钟数：氧化停歇之外，缸内调碱还需留一段间隔 */
const val DIP_INTERVAL_MINUTES = 20.0

/** 工序提示条目：当前阶与下一阶配对，供排程表一行展示 */
data class StepHint(val current: String, val next: String)
