package io.legado.app.core.compute

import kotlin.math.abs

/**
 * 字体回退链与字重 / 变体匹配纯 JVM 内核（A 段纯新增，零 Android 依赖，不加载真实字体文件）。
 *
 * 给定一个字符、请求字重与变体（常规 / 斜体）、一条按优先级排好的字体链（覆盖表由上层注入），
 * 判定该字符由链上哪个字体变体承接：逐字体查覆盖表，首个覆盖者命中；字重粗细与家族变体按
 * **最近距离**匹配而非严格相等（权重 / 斜体不达标只记距离，不拒绝承接）；同一字符被多个字体
 * 覆盖时按链序优先，并把其余覆盖者记入备选清单供诊断；链上无人覆盖时走近似字替代（带标记）
 * 或显式方框缺字标记，不静默吞字。
 *
 * 〔与 W81 度量的分工〕W81 [GlyphMetricsCache] 在本件定好「字符归哪个字体变体」之后，才在该
 * 字体 / 字号下量宽度与字高；本件只决定字体归属，不出宽 / 高度量值、不缓存度量、不读 `Paint`。
 *
 * 〔与 W132 检索的分工〕W132 [GlyphSearchKey] 为汉字生成形近检索键并召回形近候选；本件不建
 * 检索键、不做形近召回。近似字替代表（原字 → 替代字）由上层归一 / 检索层折形后注入，本件只消费
 * 这张表，表内映射来源与正确性归上层负责。
 *
 * 〔边界口径〕sealed 四态互斥，禁 `null` 兜底、禁静默降级、禁空白态：字体链为空、链长超上限、
 * 字符为空 / NUL、字重越界、链上覆盖表全缺、链条目标识空白，均落 [FontFallbackResult.InsufficientData]
 * 并带非空原因；全链未覆盖且无替代字落 [FontFallbackResult.Missing]（带方框缺字标记）；
 * 有替代字且替代字被某字体承接落 [FontFallbackResult.Substituted]。
 */
object FontFallbackChain {

    // ---- 常量集中区：改口径只改这里，并回读 KDoc 依据 ----

    /** 合法字重下界（含本值）；与平台字重口径 100~900 对齐，本层只比较距离不做渲染。 */
    const val MIN_WEIGHT: Int = 100

    /** 合法字重上界（含本值）；超出即判字重越界，显式拒绝。 */
    const val MAX_WEIGHT: Int = 900

    /** 默认请求字重：常规正文档；上层未指定粗细时按此值参与最近距离比较。 */
    const val DEFAULT_WEIGHT: Int = 400

    /** 字体链长度上限（含本值）；超出说明链装配失控，显式拒绝而非截断后静默取用。 */
    const val MAX_CHAIN_LENGTH: Int = 16

    /**
     * 方框缺字标记（U+25A1 白方框）：链上无字体覆盖、又无可用替代字时，上层须以此显式画出
     * 缺字方框，本件把标记随结果回传；禁止把缺字画成空白或静默跳过。
     */
    val TOFU_MARK: Char = '□'

    /** NUL 码位：字符输入的空值口径；Char 本身不可为空串，NUL 视同未给字符。 */
    private val NUL_CHAR: Char = '\u0000'

    /**
     * 单字符入口：解析一个字符由链上哪个字体变体承接。
     *
     * @param ch 待承接字符；NUL（U+0000）视同字符为空，落数据不足分支。
     * @param weight 请求字重，须在 [MIN_WEIGHT, MAX_WEIGHT] 之间；越界落数据不足分支。
     * @param style 请求家族变体（常规 / 斜体）；与链上变体不一致只记距离，不拒绝承接。
     * @param chain 按优先级降序的字体变体链；空链 / 超长链落数据不足分支。
     * @param substitutions 近似字替代表（原字 → 替代字）；由上层归一 / 检索层注入，本件不造表。
     * @return 四态封闭结论，不返回 `null`。
     */
    fun resolve(
        ch: Char,
        weight: Int = DEFAULT_WEIGHT,
        style: FontStyle,
        chain: List<FontFace>,
        substitutions: Map<Char, Char> = emptyMap(),
    ): FontFallbackResult {
        val illegal = validate(chain = chain, weight = weight)
        if (illegal != null) return FontFallbackResult.InsufficientData(illegal)

        // 边界分支：字符为空（NUL）；无字符可承接，不造空白态。
        if (ch == NUL_CHAR) {
            return FontFallbackResult.InsufficientData(
                "字符为空（NUL U+0000），无可承接字形；须上层回传有效字符",
            )
        }

        return resolveCovered(ch = ch, weight = weight, style = style, chain = chain, substitutions = substitutions)
    }

    /**
     * 字符串入口：解析单字符；空串 / 纯空白 / 长度不为 1 一律落数据不足分支，避免多字串被静默
     * 取首字冒充单字结论。
     */
    fun resolve(
        raw: String,
        weight: Int = DEFAULT_WEIGHT,
        style: FontStyle,
        chain: List<FontFace>,
        substitutions: Map<Char, Char> = emptyMap(),
    ): FontFallbackResult {
        val illegal = validate(chain = chain, weight = weight)
        if (illegal != null) return FontFallbackResult.InsufficientData(illegal)

        val text = raw.trim()
        // 边界分支：字符为空（空串 / 纯空白）。
        if (text.isEmpty()) {
            return FontFallbackResult.InsufficientData("字符为空（空串 / 纯空白），无可承接字形；须上层回传有效字符")
        }
        if (text.length != 1) {
            return FontFallbackResult.InsufficientData(
                "待承接串长度为 ${text.length}（须为单字符）：本件按单字定字体归属，整串逐字解析归上层",
            )
        }
        return resolveCovered(ch = text[0], weight = weight, style = style, chain = chain, substitutions = substitutions)
    }

    // ---- 内部实现 ----

    /**
     * 输入合法性校验：返回非空原因串即非法；全闸通过返回 `null`。校验顺序固定（链 → 字重 →
     * 标识 → 覆盖表），便于回源定位是哪一道闸拦下的。
     */
    private fun validate(chain: List<FontFace>, weight: Int): String? {
        // 边界分支一：字体链为空；无任何可承接变体，显式拒绝而非取系统兜底冒充正常。
        if (chain.isEmpty()) {
            return "字体链为空：无可承接变体；须上层先经 FontResolvePolicy 装配出非空链"
        }
        // 边界分支二：链长超上限；链装配失控，不截断后静默取用。
        if (chain.size > MAX_CHAIN_LENGTH) {
            return "字体链长度 ${chain.size} 超上限 $MAX_CHAIN_LENGTH；须上层收敛回退候选"
        }
        // 边界分支三：字重越界；字重是最近距离比较的分母口径，非法则距离无意义。
        if (weight < MIN_WEIGHT || weight > MAX_WEIGHT) {
            return "字重越界：weight=$weight（须在 [$MIN_WEIGHT, $MAX_WEIGHT] 之间）"
        }
        // 边界分支四：链条目标识空白；无标识字体无法诊断归属，不静默放行。
        chain.forEachIndexed { index, face ->
            if (face.fontId.isBlank()) {
                return "链第 ${index + 1} 条字体标识为空白；须上层回传有效字体标识"
            }
        }
        // 边界分支五：覆盖表缺失（链上所有变体覆盖集全空）；无覆盖依据，不猜谁承接。
        if (chain.all { it.coverage.isEmpty() }) {
            return "覆盖表缺失：链上 ${chain.size} 个变体覆盖集全空；须上层注入各字体真实覆盖表"
        }
        return null
    }

    /** 校验通过后的承接主路径：先找链上覆盖者，无覆盖再走替代 / 缺字分支。 */
    private fun resolveCovered(
        ch: Char,
        weight: Int,
        style: FontStyle,
        chain: List<FontFace>,
        substitutions: Map<Char, Char>,
    ): FontFallbackResult {
        val covering = chain.mapIndexed { index, face ->
            Candidate(index = index, face = face, delta = matchDelta(face, weight, style))
        }.filter { ch in it.face.coverage }

        if (covering.isNotEmpty()) {
            // 链序优先：首个覆盖者命中；其余覆盖者按原链序记入备选。
            val winner = covering.first()
            val alternates = covering.drop(1).map { it.face }
            return FontFallbackResult.Resolved(
                face = winner.face,
                level = levelOf(winner.index),
                alternates = alternates,
                weightDelta = winner.delta.weightDelta,
                styleDelta = winner.delta.styleDelta,
                exactWeight = winner.delta.weightDelta == 0,
                exactStyle = winner.delta.styleDelta == 0,
            )
        }

        // 链上无人覆盖：先走上层注入的近似字替代；替代表为空 / 替代字亦未覆盖，落缺字方框。
        val replacement = substitutions[ch]
            ?: return FontFallbackResult.Missing(
                ch = ch,
                tofu = TOFU_MARK,
                reason = "缺字「$ch」（码位 U+%04X）：链上 ${chain.size} 个变体均未覆盖，" +
                    "且无近似字替代；按方框缺字标记「$TOFU_MARK」显式出框，不静默吞字".format(ch.code),
            )

        // 替代字不再套替代表：防 ch → r1 → ch 成环；替代字本身按同口径在原链上承接。
        val sub = resolveCovered(
            ch = replacement,
            weight = weight,
            style = style,
            chain = chain,
            substitutions = emptyMap(),
        )
        return when (sub) {
            is FontFallbackResult.Resolved -> FontFallbackResult.Substituted(
                face = sub.face,
                replacement = replacement,
                level = HitLevel.LastResort,
                hostLevel = sub.level,
                reason = "缺字「$ch」（码位 U+%04X）以近似字「$replacement」替代，替代字由${sub.level.label}承接；" +
                    "替代标记随结果回传，待上层字表回填后复核".format(ch.code),
            )
            is FontFallbackResult.Missing -> FontFallbackResult.Missing(
                ch = ch,
                tofu = TOFU_MARK,
                reason = "缺字「$ch」：近似字「$replacement」亦未被链上任何变体覆盖，" +
                    "按方框缺字标记「$TOFU_MARK」显式出框；须上层补覆盖表或另选替代字",
            )
            // 替代路径不再引入新的参数非法（校验已在入口完成）；其余态按原样透传原因。
            is FontFallbackResult.Substituted -> FontFallbackResult.InsufficientData(sub.reason)
            is FontFallbackResult.InsufficientData -> sub
        }
    }

    /** 命中层级：链首为主字体，其余按链序记回退名次；替代 / 兜底另列。 */
    private fun levelOf(chainIndex: Int): HitLevel = when (chainIndex) {
        0 -> HitLevel.Primary
        else -> HitLevel.Fallback(rank = chainIndex)
    }

    /** 变体匹配距离：字重差绝对值 + 变体差（同变体 0，跨常规 / 斜体 1）；只记距离，不据此淘汰候选。 */
    private fun matchDelta(face: FontFace, weight: Int, style: FontStyle): MatchDelta {
        val weightDelta = abs(face.weight - weight)
        val styleDelta = if (face.style == style) 0 else 1
        return MatchDelta(weightDelta = weightDelta, styleDelta = styleDelta)
    }

    /** 链上候选内部载体：链下标 + 变体 + 匹配距离；不可变，次序由链下标表达。 */
    private data class Candidate(
        val index: Int,
        val face: FontFace,
        val delta: MatchDelta,
    )

    /** 匹配距离内部载体：字重差 + 变体差；精确匹配两项均为 0。 */
    private data class MatchDelta(
        val weightDelta: Int,
        val styleDelta: Int,
    )
}

/**
 * 链上一个字体变体条目（不可变纯数据）。
 *
 * @param fontId 字体标识；空白属键字段缺失，入口校验拦截。
 * @param weight 字重（[FontFallbackChain.MIN_WEIGHT]~[FontFallbackChain.MAX_WEIGHT]）；与请求
 *        字重只做最近距离比较，不要求相等。
 * @param style 家族变体（常规 / 斜体）；与请求变体不一致只记距离。
 * @param coverage 该变体覆盖的字符集；由上层从真实字体采集后注入，本件不加载字体文件、不自采覆盖表。
 */
data class FontFace(
    val fontId: String,
    val weight: Int,
    val style: FontStyle,
    val coverage: Set<Char>,
)

/**
 * 家族变体：常规 / 斜体。加粗不单列变体——字重由 [FontFace.weight] 表达，常规与粗体是同一
 * 家族内的字重档位，斜体是独立样式轴。
 */
enum class FontStyle(
    /** 中文类目名，写进原因串与诊断供回源核对。 */
    val label: String,
) {
    /** 常规（正体）。 */
    Regular("常规"),

    /** 斜体。 */
    Italic("斜体"),
}

/**
 * 命中层级：主字体 / 回退名次 / 兜底。层级只表达承接者在链上的位置，不表达字重或变体是否精确。
 */
sealed class HitLevel {

    /** 链首（下标 0）：主字体。 */
    data object Primary : HitLevel()

    /** 链上第 [rank] 个回退（rank ≥ 1，1 即回退1，2 即回退2，依此类推）。 */
    data class Fallback(val rank: Int) : HitLevel()

    /** 兜底：近似字替代或缺字方框，不属于链上任何变体。 */
    data object LastResort : HitLevel()

    /** 层级中文标签：主字体 / 回退N / 兜底，供诊断与展示直接取用。 */
    val label: String
        get() = when (this) {
            Primary -> "主字体"
            is Fallback -> "回退$rank"
            LastResort -> "兜底"
        }
}

/**
 * 字体回退封闭结果（sealed 四态互斥，禁 `null`）。每态携带定位信息与非空理由，供上层逐态消费。
 *
 * 视觉样式、字距微调、真实字体加载与覆盖表采集不在本件，归接线层与后续字体装配单。
 */
sealed class FontFallbackResult {

    /**
     * 命中：链上某变体覆盖该字符。
     *
     * @param face 承接变体。@param level 命中层级（主字体 / 回退N）。
     * @param alternates 其余覆盖者，按原链序排列；链序优先于字重 / 变体距离。
     * @param weightDelta 与请求字重的差绝对值；0 即字重精确命中。
     * @param styleDelta 与请求变体的差（0 同变体，1 跨常规 / 斜体）；0 即变体精确命中。
     * @param exactWeight 字重精确标记；恒等于 `weightDelta == 0`，便于上层分流。
     * @param exactStyle 变体精确标记；恒等于 `styleDelta == 0`。
     */
    data class Resolved(
        val face: FontFace,
        val level: HitLevel,
        val alternates: List<FontFace>,
        val weightDelta: Int,
        val styleDelta: Int,
        val exactWeight: Boolean,
        val exactStyle: Boolean,
    ) : FontFallbackResult()

    /**
     * 近似字替代：原字链上未覆盖，替代字被某变体承接；[replacement] 与 [reason] 带替代标记，
     * 上层须向读者 / 诊断层标明此字为替代字形，待字表回填后复核。
     *
     * @param face 承接替代字的变体；替代路径与主路径同一链口径。
     * @param replacement 实际使用的替代字。
     * @param level 兜底层级（恒为 [HitLevel.LastResort]）：替代属兜底处置，不与链上正常命中混级。
     * @param hostLevel 替代字在链上的实际承接层级（主字体 / 回退N），供诊断定位替代落点。
     * @param reason 替代依据与处置方向。
     */
    data class Substituted(
        val face: FontFace?,
        val replacement: Char,
        val level: HitLevel,
        val hostLevel: HitLevel,
        val reason: String,
    ) : FontFallbackResult()

    /**
     * 缺字方框：链上无覆盖者且无可用替代字；[tofu] 为显式方框缺字标记，上层须画出方框，
     * 不得把缺字画成空白或静默跳过。
     *
     * @param ch 未覆盖原字。@param tofu 方框缺字标记。@param reason 缺失依据与处置方向。
     */
    data class Missing(
        val ch: Char,
        val tofu: Char,
        val reason: String,
    ) : FontFallbackResult()

    /**
     * 数据 / 参数不足：字体链空、链长超上限、字符为空 / NUL、字重越界、标识空白、覆盖表全缺；
     * 上层须先补数据或核对来源再解析，不得猜默认字体兜底。
     */
    data class InsufficientData(val reason: String) : FontFallbackResult()
}
