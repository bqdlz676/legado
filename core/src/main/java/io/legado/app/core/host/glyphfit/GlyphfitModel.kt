package io.legado.app.core.host.glyphfit

/**
 * 字宽预算与字号适配模型（纯 JVM 整数度量表，不碰系统字体 API）。
 *
 * 解决什么：给定一行字宽预算与基准字号，按纯整数推进宽度贪心装字，给出能放几个字、
 * 已用宽度与余量；装不下整行时显式进入 Degraded，并折算一个仍能容纳整行的缩减字号；
 * 连最小字号都放不下时判 Failed。本件只做数据裁决，不读时钟、不联网、不加载字体文件。
 *
 * 口径（对齐派单判据）：
 * - 全角汉字 / 生僻字推进宽 = 字号；半角拉丁 / 数字推进宽 = 字号 / 2（整数向下取整）；
 * - 贪心装字：依次累加，超出预算即停，余量 = 预算 − 已用宽度（判据①）；
 * - 整行装不下时按整数比例折算缩减字号，钳位到 [1, 基准字号]（判据②）；
 * - 折算后最小字号仍放不下整行判 Failed（判据③）；
 * - 输入预算或字号非正判 Failed（判据④）；
 * - 空码位序列判 Empty；整行恰好装下为 Ready；部分装下为 Degraded（判据⑥）。
 */

/** 字形宽度档：全角 / 半角 / 生僻（生僻按全角计宽，便于统计识别）。 */
enum class GlyphfitClass {
    Full,
    Half,
    Rare,
}

/** 一次装字查询：预算与字号均为整数像素，码位序列为 Unicode codePoint。 */
data class FitQuery(
    val budget: Int,
    val fontSize: Int,
    val codePoints: List<Int>,
    val nowMs: Long,
)

/** 单次装字回执：reducedSize 仅在 Degraded 时给出可放整行的缩减字号，Failed 时为 1。 */
data class FitResult(
    val fitCount: Int,
    val usedWidth: Int,
    val leftover: Int,
    val degraded: Boolean,
    val reducedSize: Int,
    val failed: Boolean,
)

/** 宿主快照（不可变，外部只读）。 */
data class FitState(
    val result: FitResult?,
    val nowMs: Long,
) {
    companion object {
        /** 空快照：尚无任何一次装字查询。 */
        val Empty: FitState = FitState(null, 0L)
    }
}

/** 事件封闭集合：装字 / 复位，输入收口在 GlyphfitHost。 */
sealed interface GlyphfitEvent {

    /** 按预算与字号装载一串码位。 */
    data class Fit(val query: FitQuery) : GlyphfitEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : GlyphfitEvent
}

/** 处置标记：PLAIN 整行装下；PARTIAL 部分装下；REDUCED 已折算缩减字号；EMPTY 空序列；FAILED 脏数据。 */
enum class GlyphfitMark {
    PLAIN,
    PARTIAL,
    REDUCED,
    EMPTY,
    FAILED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class GlyphfitStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 最小可读字号（整数点），缩减字号不得低于此值。 */
const val MIN_SIZE: Int = 1
