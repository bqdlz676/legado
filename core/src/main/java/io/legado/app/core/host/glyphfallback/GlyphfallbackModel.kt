package io.legado.app.core.host.glyphfallback

/**
 * 字形字体槽位回退模型（纯 JVM 整数码位表，不碰系统字体 API）。
 *
 * 解决什么：把一串码位按汉字 / 拉丁 / 标点 / 生僻四档分类，每档绑定一个字体槽家族；
 * 裁决时先定档再取家族，某档未注册或整库无规则时，显式列出缺字码位。本件只做区间裁决，
 * 不加载真实字体、不读网络与时钟。
 *
 * 口径（对齐派单判据）：
 * - 汉字档：CJK 统一表意文字及扩展 A / 兼容区；拉丁档：拉丁字母与半角数字；
 *   标点档：CJK 符号、全角半角形式与通用标点；其余落生僻档（判据①）；
 * - 码位命中已注册档即回退到该档家族，结果按码位 -> 家族记录（判据②）；
 * - 未注册档对应的码位计入缺字列表，去重且保持首次出现顺序（判据③）；
 * - 整库无规则时裁决全部判缺，进 Failed 并列出缺字码（判据④）；
 * - 家族名为空的注册请求判 Failed，不写入槽位（判据⑤）；
 * - 四态收口：Ready 全覆盖 / Degraded 部分缺字 / Empty 尚未注册 / Failed 脏数据或全无覆盖（判据⑥）。
 */

/** 字体槽位档：汉字 / 拉丁 / 标点 / 生僻。 */
enum class GlyphSlot {
    Han,
    Latin,
    Punct,
    Rare,
}

/** 一条槽位注册：档 -> 家族名，ranges 为该档声明的码位区间元数据。 */
data class SlotEntry(
    val slot: GlyphSlot,
    val family: String,
    val ranges: List<IntRange>,
)

/** 宿主快照（不可变，外部只读）。 */
data class FallbackState(
    val entries: List<SlotEntry>,
    val nowMs: Long,
) {
    companion object {
        /** 空快照：尚未注册任何槽位。 */
        val Empty: FallbackState = FallbackState(emptyList(), 0L)
    }
}

/** 批量裁决回执：matched 为命中码位 -> 家族；missing 为未覆盖码位（去重保序）。 */
data class ResolveOutcome(
    val matched: Map<Int, String>,
    val missing: List<Int>,
    val allCovered: Boolean,
)

/** 事件封闭集合：注册槽位 / 批量裁决 / 复位，输入收口在 GlyphfallbackHost。 */
sealed interface GlyphfallbackEvent {

    /** 注册某一档的字体家族与码位区间。 */
    data class Register(
        val slot: GlyphSlot,
        val family: String,
        val ranges: List<IntRange>,
        val nowMs: Long,
    ) : GlyphfallbackEvent

    /** 批量裁决一串码位归属。 */
    data class Resolve(val codePoints: List<Int>, val nowMs: Long) : GlyphfallbackEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : GlyphfallbackEvent
}

/** 处置标记：PLAIN 全覆盖；PARTIAL 部分缺字；MISS 全无覆盖；REJECTED 注册非法；EMPTY 空裁决。 */
enum class GlyphfallbackMark {
    PLAIN,
    PARTIAL,
    MISS,
    REJECTED,
    EMPTY,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class GlyphfallbackStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
