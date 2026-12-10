package io.legado.app.core.host.limbtillerstep

// 状态码口径：0 为落阶有效；非零为脏值或非法力值，Host 一律回模型而不抛异常。
// 为什么用状态码：分阶注记要按档排工时，非法条目保留原始力值与判读说明，不能中断整批分阶。
const val STEP_OK = 0
const val STEP_ERR_NUMERIC = 1
const val STEP_ERR_FORCE = 2

// 张弦力量程（斤）：分阶只判非负且不超 300；负力说明录入反向，登记错误码。
const val FORCE_MIN = 0.0
const val FORCE_MAX = 300.0

// 四档边界（斤）：20、60、120。归属口径写死为左闭右开——恰在边界值归入高阶：
// 恰 20 入中弩、恰 60 入重弩、恰 120 入强弩。
// 理由：临界件若归低档，工时、胎具与弦料都按轻档配给会欠工欠料，故达到下限即按该档排产，不往轻档靠。
const val BOUND_MID = 20.0
const val BOUND_HEAVY = 60.0
const val BOUND_STRONG = 120.0

// 制弩五阶工序：选柘（遴选柘木）→ 削臂（修削弓臂）→ 装牙（装弩牙钩弦）→ 张弦（上弦开弓）→ 校准（校射调力）。
// 顺序即工艺先后，不允许跨阶跳装；stageIndex 从 0 起，末阶 4 为校准收尾。
val STAGE_NAMES = listOf("选柘", "削臂", "装牙", "张弦", "校准")

// 四档定名：轻弩、中弩、重弩、强弩；档号 1–4，与边界顺序一一对应。
val GRADE_NAMES = listOf("", "轻弩", "中弩", "重弩", "强弩")

// 力值合法性判定：先拦数值脏值，再判非负量程；返回状态码，供 Host 与预检复用。
fun forceCode(v: Double): Int {
    if (!usableNumber(v)) return STEP_ERR_NUMERIC
    if (v < FORCE_MIN || v > FORCE_MAX) return STEP_ERR_FORCE
    return STEP_OK
}

// 判定一个双精度值是否可参与运算：非 NaN 且非无穷。
// 为什么先筛数值：NaN 与 Inf 参与比较会让落阶结果悬空，必须在分阶前拦住。
fun usableNumber(v: Double): Boolean {
    return !v.isNaN() && !v.isInfinite()
}

// 把状态码翻译成一句中文判读，供台账直接展示；未知码兜底为“未判读”。
fun stepMessageOf(code: Int): String {
    return when (code) {
        STEP_OK -> "落阶有效"
        STEP_ERR_NUMERIC -> "力值含 NaN 或无穷"
        STEP_ERR_FORCE -> "张弦力越界"
        else -> "未判读"
    }
}

/**
 * 制弩分阶注记模型：记录力值所落档位、建议起步工序与当前工序序号。
 * 非法条目档位落 0、工序落首阶，保留原始力值，便于统计剔除而不丢档。
 */
data class LimbtillerstepModel(
    val force: Double,
    val grade: Int,
    val gradeName: String,
    val stageIndex: Int,
    val stageName: String,
    val code: Int,
    val message: String
) {

    // 是否有效落阶：状态码为 0 且档号在 1–4 之间，才算可进入排产。
    fun isValid(): Boolean {
        return code == STEP_OK && grade in 1..4
    }

    // 是否已到末阶校准：工序序号等于末阶下标才算完工待校。
    fun isFinalStage(): Boolean {
        return isValid() && stageIndex == STAGE_NAMES.size - 1
    }

    // 是否压在某条边界上：恰等于 20/60/120 之一，供复核边界归属用。
    fun atBoundary(): Boolean {
        return isValid() && (force == BOUND_MID || force == BOUND_HEAVY || force == BOUND_STRONG)
    }

    // 工序进度：当前工序序号加一除以总阶数，取值 0–1；非法条目回落零，进度条不挂脏值。
    fun progress(): Double {
        if (!isValid()) return 0.0
        return (stageIndex + 1).toDouble() / STAGE_NAMES.size
    }

    // 是否重械：三档重弩与四档强弩归重械组；轻、中弩与非法条目不归。
    fun isHeavyGrade(): Boolean {
        return isValid() && grade >= 3
    }

    // 工序指纹：力值与当前工序拼串，供幂等比对与返工去重。
    fun fingerprint(): String {
        return "$force|$stageIndex"
    }

    // 一行摘要：合法条目回写力值、档位、工序，非法条目回写错误说明，供台账列表展示。
    fun summary(): String {
        if (!isValid()) return message
        return "力 ${force} 斤 · $gradeName · 工序 $stageName"
    }
}
