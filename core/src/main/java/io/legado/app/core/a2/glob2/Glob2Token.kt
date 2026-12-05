package io.legado.app.core.a2.glob2

/**
 * 通配匹配内核算件 · 模型（辅助件）。
 *
 * 纯算口径：不持线程、不做 IO、不读系统时钟、无可变全局；三态全部用枚举，不散字符串。
 * 本包与 glob2 之外的任何 a2 包互不 import。
 *
 * 路径分隔符口径：只认 `/`；段内 `*` 不跨分隔符，独立成段的 `**` 才跨段匹配。
 */

/**
 * 回执标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN] 模式合法，匹配按字面 / 通配口径一次走完，无推定、钳制、非法情形。
 * - [ASSUMED] 推定态：模式为空串，仅按"空对空"推定匹配，不冒充有效通配规则。
 * - [CLAMPED] 钳制态：`*` 贪心吞段后失败、回退逐字符重试成功；或未闭合字符类按字面量收口。
 * - [INVALID] 非法输入态：模式为空白、入参含 NUL 控制符；回执不命中。
 */
enum class Glob2Mark { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 段内通配 token（不可变）。 */
sealed interface Glob2Tok {

    /** 普通字面字符。 */
    data class Literal(val ch: Char) : Glob2Tok

    /** `?`：匹配单个非分隔符字符。 */
    object QMark : Glob2Tok

    /** `*`：匹配段内零或多个非分隔符字符，不跨 `/`。 */
    object Star : Glob2Tok

    /**
     * 字符类：`[abc]` / `[a-z]` / `[!abc]`。
     *
     * @param literals 显式列举的字符
     * @param ranges 闭区间对（含端点）
     * @param negated 是否为否定类（`!` 或 `^` 开头）
     */
    data class CharClass(
        val literals: Set<Char>,
        val ranges: List<Pair<Char, Char>>,
        val negated: Boolean,
    ) : Glob2Tok
}

/**
 * 解析后的路径段。
 *
 * @param toks 段内 token 序列
 * @param starStar 本段是否为独立成段的 `**`，可跨任意数量路径段
 * @param unclosedClass 段内出现未闭合字符类，已按字面量 `[` 收口
 */
data class Glob2Seg(
    val toks: List<Glob2Tok>,
    val starStar: Boolean,
    val unclosedClass: Boolean = false,
)

/**
 * 匹配结果只读快照：供统计画像件与上层对账使用。
 *
 * @param matched 是否命中
 * @param mark 回执标记
 * @param matchedText 命中段文本；未命中或非法为 null
 */
data class Glob2Result(
    val matched: Boolean,
    val mark: Glob2Mark,
    val matchedText: String?,
)
