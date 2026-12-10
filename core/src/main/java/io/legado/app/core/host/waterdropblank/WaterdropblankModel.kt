package io.legado.app.core.host.waterdropblank

// 空态类别：六种异常输入各占一个 code；出口一律为确定对象，禁止 null、禁止抛异常。
// 适用条件：本包只做异常入参的兜底注记，不做数值估算、不接平台。
enum class BlankKind(val code: Int, val label: String, val key: String) {
    EMPTY_CAKE(1, "空墨锭", "empty-cake"),
    ZERO_WATER(2, "零水量", "zero-water"),
    NEGATIVE_LAPS(3, "负圈数", "negative-laps"),
    NAN_DIM(4, "尺寸全 NaN", "nan-dim"),
    HUGE(5, "极巨入参", "huge"),
    TINY(6, "极微入参", "tiny"),
    ;

    companion object {
        // 按 code 反查类别；未知名归空墨锭兜底，保证报表分支总有落点。
        fun byCode(code: Int): BlankKind = entries.firstOrNull { it.code == code } ?: EMPTY_CAKE
    }
}

// 原始入参记录：六类空态都从这组标量判定；字段允许非法值，由主机分类兜底。
data class BlankInput(
    val lengthMm: Double,
    val widthMm: Double,
    val thicknessMm: Double,
    val laps: Double,
    val waterMl: Double
) {
    companion object {
        // 全零入参工厂：供空态测试与兜底构造，字段全零。
        fun zero(): BlankInput = BlankInput(0.0, 0.0, 0.0, 0.0, 0.0)
    }
}

// 兜底注记：三个量恒为零，flagged 标红提示；不携带任何估算值。
data class BlankMeasure(
    val concentration: Double = 0.0,
    val writableChars: Double = 0.0,
    val evaporationRatio: Double = 0.0,
    val flagged: Boolean = true
)

// 空态出口：kind 标明类别，determinismKey 为稳定字符串，同类入参两次调用 key 逐字相同。
data class BlankOutcome(
    val kind: BlankKind,
    val code: Int,
    val reason: String,
    val measure: BlankMeasure,
    val determinismKey: String
)

// 空态原因模板：按类别取固定文案，保证同类出口文案逐字一致。
object BlankReasons {
    // 空墨锭文案：三边皆零。
    const val EMPTY_CAKE = "墨锭三边皆零，按空墨锭兜底"
    // 零水量文案：砚面无水。
    const val ZERO_WATER = "水量为零，按零水量兜底"
    // 负圈数文案：携带实际负圈数值由主机拼接。
    const val NEGATIVE_LAPS = "圈数为负，按负圈数兜底"
    // NaN 尺寸文案：外形非有限。
    const val NAN_DIM = "长宽厚含 NaN，按尺寸全 NaN 兜底"
    // 极巨文案：任一项超上限。
    const val HUGE = "任一项超上限，按极巨入参兜底"
    // 极微文案：尺寸小于最小可磨值。
    const val TINY = "尺寸小于最小可磨值，按极微入参兜底"

    // 按类别取模板：未知名归空墨锭，与枚举兜底口径一致。
    fun templateOf(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY_CAKE -> EMPTY_CAKE
        BlankKind.ZERO_WATER -> ZERO_WATER
        BlankKind.NEGATIVE_LAPS -> NEGATIVE_LAPS
        BlankKind.NAN_DIM -> NAN_DIM
        BlankKind.HUGE -> HUGE
        BlankKind.TINY -> TINY
    }
}

// 兜底阈值：与研磨估算包同口径维护；此处只做分类边界判断。
object BlankConstants {
    // 墨锭最小可磨尺寸：低于此值的正数记极微。
    const val MIN_DIM_MM = 0.1
    // 墨锭尺寸上限：超过此值记极巨。
    const val MAX_DIM_MM = 500.0
    // 圈数上限：超过此值记极巨。
    const val MAX_LAP = 10000.0
    // 水量上限：超过此值记极巨。
    const val MAX_WATER_ML = 200.0
    // 零值判定容差：恰等于 0 记空态；小于此正数但非零归极微。
    const val ZERO_TOLERANCE = 0.0
    // 空态类别总数：覆盖率分母以此为准。
    const val KIND_COUNT = 6
}
