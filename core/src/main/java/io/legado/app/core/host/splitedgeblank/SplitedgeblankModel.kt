package io.legado.app.core.host.splitedgeblank

// 六种兜底标签：空扇面 / 零扇面径 / 负柄长 / 全 NaN / 极巨 / 极微，外加正常态。
// 为什么标签显式枚举：兜底条目要按成因分流补录，不能只靠数值范围猜成因。
const val TAG_NORMAL = "NORMAL"
const val TAG_EMPTY = "EMPTY_FAN"
const val TAG_ZERO = "ZERO_DIAMETER"
const val TAG_NEG_HANDLE = "NEGATIVE_HANDLE"
const val TAG_ALL_NAN = "ALL_NAN"
const val TAG_HUGE = "OVER_UPPER"
const val TAG_TINY = "BELOW_LOWER"

// 兜底回补量程：与形制包一致，扇面径 1–60，柄长 0–60，扇骨数 1–32。
// 适用条件：越界值先夹回量程再落档，保证下游拿到的回补值始终可参与推算。
const val BLANK_DIAMETER_MIN = 1.0
const val BLANK_DIAMETER_MAX = 60.0
const val BLANK_HANDLE_MIN = 0.0
const val BLANK_HANDLE_MAX = 60.0
const val BLANK_RIBS_MIN = 1
const val BLANK_RIBS_MAX = 32

// 空扇面专用骨数占位：与全 NaN 的负骨数占位区分，避免两种成因互相覆盖。
const val EMPTY_RIB_MARKER = -2

// 回补默认值：信息缺失时按常规中小扇补型，便于排产先占位、后复核。
const val FALLBACK_DIAMETER = 20.0
const val FALLBACK_HANDLE = 10.0
const val FALLBACK_RIBS = 12

// 标签中文成因说明；未知标签兜底为正常态说明。
fun blankReasonOf(tag: String): String {
    return when (tag) {
        TAG_NORMAL -> "参数齐备"
        TAG_EMPTY -> "扇面信息缺失，按标准扇面补型"
        TAG_ZERO -> "扇面径为零，回补常规径"
        TAG_NEG_HANDLE -> "柄长为负，夹回零位起算"
        TAG_ALL_NAN -> "参数全为 NaN，按默认形制回补"
        TAG_HUGE -> "超出上限，夹回上限"
        TAG_TINY -> "低于下限，抬回下限"
        else -> "参数齐备"
    }
}

/**
 * 六种兜底注记模型：原始入参留档，回补值单列；recovered 标记是否经过兜底夹补。
 * 所有字段非空、数值可参与运算；禁止 null 与异常出现在返回路径上。
 */
data class SplitedgeblankModel(
    val tag: String,
    val rawDiameter: Double,
    val rawHandle: Double,
    val rawRibs: Int,
    val safeDiameter: Double,
    val safeHandle: Double,
    val safeRibs: Int,
    val recovered: Boolean,
    val reason: String
) {

    // 是否走了兜底：六种异常标签均为已回补；正常态未回补。
    fun isRecovered(): Boolean {
        return recovered
    }

    // 兜底指纹：标签加回补三元组，供幂等比对。
    fun fingerprint(): String {
        return "$tag|$safeDiameter|$safeHandle|$safeRibs"
    }

    // 是否正常态：未经过兜底夹补，可直接进入排产环节。
    fun isNormal(): Boolean {
        return tag == TAG_NORMAL
    }

    // 回补三元组快照：safe 三值打包，供批量对账逐件比对回补结果。
    fun safeSnapshot(): Triple<Double, Double, Int> {
        return Triple(safeDiameter, safeHandle, safeRibs)
    }

    // 回补动作文字：按标签回写夹补方向，台账复核时一眼看清补了哪一维。
    fun clampLabel(): String {
        return when (tag) {
            TAG_ZERO -> "径抬回下限"
            TAG_NEG_HANDLE -> "柄压回零位"
            TAG_HUGE -> "值压回上限"
            TAG_TINY -> "值抬回下限"
            TAG_ALL_NAN -> "按默认形制回补"
            TAG_EMPTY -> "按标准扇面补型"
            else -> "无需夹补"
        }
    }
}
