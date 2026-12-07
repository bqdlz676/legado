package io.legado.app.core.host.skintoken

/**
 * 皮肤令牌纯数据模型（为什么这样做：把「纸/墨/金/朱」四组语义令牌到具体色值的
 * 解析收口成不可变快照；适用条件：纯 JVM 调度层，只做令牌映射与回退标记，
 * 不碰 Compose，四包互不 import）。
 */

/** 语义令牌种类：纸（底色）/ 墨（正文）/ 金（点缀）/ 朱（强调）。 */
enum class TokenKind {

    /** 纸：书页底色。 */
    PAPER,

    /** 墨：正文墨色。 */
    INK,

    /** 金：暖金点缀。 */
    GOLD,

    /** 朱：朱红强调。 */
    VERMILION,
}

/** 令牌色值来源：外部覆盖 / 包内默认回退。 */
enum class TokenSource {

    /** 调用方显式覆盖的色值。 */
    OVERRIDE,

    /** 缺令牌或覆盖非法时回退到包内默认色。 */
    DEFAULT,
}

/**
 * 单个令牌解析结果（不可变，外部只读）。
 *
 * @property kind 令牌种类。
 * @property color 解析落地的打包色 0xRRGGBB。
 * @property source 色值来源。
 * @property fallback 是否走过回退支路；true 表示该令牌未拿到有效覆盖。
 */
data class TokenEntry(
    val kind: TokenKind,
    val color: Int,
    val source: TokenSource,
    val fallback: Boolean,
)

/**
 * 宿主状态快照（不可变，外部只读）。
 *
 * @property entries 已解析令牌条目序列，按 TokenKind 声明顺序排列。
 * @property resolved 已解析令牌数；0 表示尚无解析（Empty 判据⑥）。
 */
data class TokenState(
    val entries: List<TokenEntry>,
    val resolved: Int,
)

/** 事件封闭集合：壳层只发事件，默认表与回退规则收口在 [SkintokenHost]。 */
sealed interface TokenEvent {

    /** 解析单个令牌；overrideColor 为 null 或缺令牌时回退默认色并标 fallback。 */
    data class Resolve(val kind: TokenKind, val overrideColor: Int?, val nowMs: Long) : TokenEvent

    /** 批量解析四组令牌；overrides 中缺省的种类一律回退默认色。 */
    data class ResolveAll(val overrides: Map<TokenKind, Int>, val nowMs: Long) : TokenEvent

    /** 复位到空态；累计统计不清零。 */
    data object Reset : TokenEvent
}

/** 本包内收口标记：常规接受 / 回退默认 / 拒入。 */
enum class TokenMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 走过默认色回退支路。 */
    FALLBACK,

    /** 覆盖色打包非法被拒。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（发生过回退）/ Empty（尚无解析）/ Failed。 */
enum class TokenStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
