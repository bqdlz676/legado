package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoTemplate
import io.legado.app.help.config.ReaderInfoValues

/**
 * 落文 · 页眉页脚**六槽**上屏快照（纯 JVM，可离线单测）。
 *
 * 与旧四段快照 [InkChromeSegments] 的关系：
 *  - [InkChromeSegments] 是 patch210 的「书名 / 章节名 / 页码 / 进度 / 剩余」五段派生结果，
 *    槽位位置写死在 `InkChromeOverlay` 里（页眉右槽恒空），无法表达用户配置；
 *  - 本件是**用户配置口径**：页眉左 / 中 / 右 + 页脚左 / 中 / 右 六个槽位各自一份文本，
 *    文本由 `ReadTipConfig` 的槽位类型编号 / 自定义模板 + [ReaderInfoTemplate] 占位符真替换得到。
 *
 * 槽位归属、模板选取、可见性仍收口在 [InkChrome] / `ReadTipConfig`，本件不抄第二份规则。
 *
 * @property headerLeft 页眉左槽文本（占位符已替换）。
 * @property headerMiddle 页眉中槽文本。
 * @property headerRight 页眉右槽文本。
 * @property footerLeft 页脚左槽文本。
 * @property footerMiddle 页脚中槽文本。
 * @property footerRight 页脚右槽文本。
 * @property headerVisible 页眉整行是否可见（模式判定 ∧ 至少一槽有字）。
 * @property footerVisible 页脚整行是否可见（模式判定 ∧ 至少一槽有字）。
 */
data class ChromeSlotTexts(
    val headerLeft: String = "",
    val headerMiddle: String = "",
    val headerRight: String = "",
    val footerLeft: String = "",
    val footerMiddle: String = "",
    val footerRight: String = "",
    val headerVisible: Boolean = false,
    val footerVisible: Boolean = false,
) {

    /** 按区域 / 槽位取文本。 */
    fun text(region: ChromeRegion, slot: ChromeSlot): String = when (region) {
        ChromeRegion.Header -> when (slot) {
            ChromeSlot.Left -> headerLeft
            ChromeSlot.Middle -> headerMiddle
            ChromeSlot.Right -> headerRight
        }

        ChromeRegion.Footer -> when (slot) {
            ChromeSlot.Left -> footerLeft
            ChromeSlot.Middle -> footerMiddle
            ChromeSlot.Right -> footerRight
        }
    }

    /** 页眉三槽是否至少一槽有字。 */
    val headerHasText: Boolean
        get() = headerLeft.isNotEmpty() || headerMiddle.isNotEmpty() || headerRight.isNotEmpty()

    /** 页脚三槽是否至少一槽有字。 */
    val footerHasText: Boolean
        get() = footerLeft.isNotEmpty() || footerMiddle.isNotEmpty() || footerRight.isNotEmpty()

    companion object {
        /**
         * 旧四段口径映射（无六槽配置时的回落，保证视觉与 patch210 完全一致）：
         * 页眉左=书名 / 中=章节名 / 右=空；页脚左=页码 / 中=进度 / 右=剩余时长。
         */
        fun fromSegments(segments: InkChromeSegments): ChromeSlotTexts = ChromeSlotTexts(
            headerLeft = segments.bookName,
            headerMiddle = segments.chapterName,
            headerRight = "",
            footerLeft = segments.pageLabel,
            footerMiddle = segments.progressLabel,
            footerRight = segments.remainLabel,
            headerVisible = segments.headerVisible,
            footerVisible = segments.footerVisible,
        )
    }
}

/**
 * 六槽装配纯逻辑：槽位归属 → 模板选取 → 占位符真替换 → 可见性裁决。
 *
 * 口径（全部复用既有实现，不新造）：
 *  - 模板选取：[resolveTemplate]（自定义模板优先；缺省 / 含非法占位符回落 `ReaderInfoTemplate.fromLegacy`）；
 *  - 占位符替换：[ReaderInfoTemplate.parse] 逐段解析，`{书名} {章节} {页码} {总页数} {阅读进度}
 *    {章节序号} {章节总数} {时间} {电量}` 全部由 [ReaderInfoValues] 真值灌入；`{电量图标}`
 *    编码为「标记一 + 百分比」、`{电量图标数值}` 编码为「标记二 + 百分比」，交浮层画
 *    Canvas 电池图标（数值槽在壳内内嵌数字，见 `InkChromeBatteryIcon`），不进文本渲染；
 *  - 可见性：[InkChrome.headerVisible] / [InkChrome.footerVisible] 的模式判定，再与「三槽是否
 *    有字」取合，避免空行占位；页眉**不做整行门禁**，只对引用进度类占位符的槽位落空（见
 *    [gateSlotByChapter]），时间 / 电量 / 书名槽照常上屏；页脚门禁口径由 [gateFooterProgress]
 *    开关选择：默认 `true` 保持整行门禁（行可见再叠 `chapterReady`），`false` 改为与页眉对称
 *    的按槽门禁（行可见不再受 `chapterReady` 约束，进度类槽各自落空）；按槽「哪一槽需要门禁」
 *    由 [footerSlotNeedsChapterReady] / [footerGateMask] 按绑定内容自动推导（W12）；
 *  - 空白模板（null / 空串 / 纯空白）落空槽，不上屏、不留空格残迹。
 *
 * 本件不持有 View / Context / 时钟 / ReadBook，普通 JVM 单测可构造。
 */
object InkChromeSix {

    /** 进度类占位符：章 / 页未就绪时引用它们的槽位落空，避免孤立 `0%` / `0` / `~0`。 */
    private val PROGRESS_PLACEHOLDERS = listOf(
        ReaderInfoTemplate.READ_PROGRESS,
        ReaderInfoTemplate.PAGE,
        ReaderInfoTemplate.TOTAL_PAGES,
        ReaderInfoTemplate.CHAPTER,
        ReaderInfoTemplate.TOTAL_CHAPTERS,
    )

    /** 在册占位符全集（回源 `ReaderInfoTemplate.placeholders`）；其余 `{...}` 均判非法。 */
    private val KNOWN_PLACEHOLDERS: Set<String> = ReaderInfoTemplate.placeholders.toSet()

    /**
     * 模板串里未在册的 `{占位符}` 清单（纯扫描，不改写模板）。
     *
     * 花括号配对扫描（与 `ReaderInfoTemplate.collectTokens` 同套配对规则）；命中在册占位符
     * 不入表，未命中即非法。null / 空白模板返回空表。
     */
    fun unknownPlaceholders(template: String?): List<String> {
        if (template.isNullOrBlank()) return emptyList()
        val unknown = mutableListOf<String>()
        var index = 0
        while (index < template.length) {
            if (template[index] != '{') {
                index++
                continue
            }
            var depth = 0
            var close = -1
            var cursor = index
            while (cursor < template.length) {
                when (template[cursor]) {
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            close = cursor
                            break
                        }
                    }
                }
                cursor++
            }
            if (close < 0) break
            val token = template.substring(index, close + 1)
            if (token !in KNOWN_PLACEHOLDERS) unknown.add(token)
            index = close + 1
        }
        return unknown
    }

    /**
     * 槽位最终模板解析（X118：非法占位符回落旧类型原始模板）。
     *
     * 口径：
     *  - 自定义模板 `null`（缺省）→ 回落 `ReaderInfoTemplate.fromLegacy(legacyType)`；
     *  - 自定义模板空白串 → 显式清空，落空串（与基线「空串不视为缺省」一致）；
     *  - 自定义模板含未在册占位符（[unknownPlaceholders] 非空）→ 判为模板配置非法，
     *    回落旧类型编号对应的原始模板（`fromLegacy`），不把未知 `{xxx}` 原文抛上屏；
     *  - 其余 → 自定义模板原样采用（静态文字 + 合法占位符照常保留）。
     */
    fun resolveTemplate(binding: ChromeBinding): String {
        val custom = binding.customTemplate ?: return ReaderInfoTemplate.fromLegacy(binding.legacyType)
        if (custom.isBlank()) return ""
        if (unknownPlaceholders(custom).isNotEmpty()) {
            return ReaderInfoTemplate.fromLegacy(binding.legacyType)
        }
        return custom
    }

    /** 六槽固定顺序：页眉左 / 中 / 右 → 页脚左 / 中 / 右。 */
    val slots: List<Pair<ChromeRegion, ChromeSlot>> = listOf(
        ChromeRegion.Header to ChromeSlot.Left,
        ChromeRegion.Header to ChromeSlot.Middle,
        ChromeRegion.Header to ChromeSlot.Right,
        ChromeRegion.Footer to ChromeSlot.Left,
        ChromeRegion.Footer to ChromeSlot.Middle,
        ChromeRegion.Footer to ChromeSlot.Right,
    )

    /**
     * 六槽绑定构造：入参顺序与 [slots] 一致（页眉三槽在前，页脚三槽在后）。
     *
     * @param headerLeft `ReadTipConfig.tipHeaderLeft` 类型编号；0 = 无内容。
     * @param headerLeftTemplate `ReadTipConfig.tipHeaderLeftTemplate`；null = 回落类型编号模板。
     */
    fun bindingsOf(
        headerLeft: Int,
        headerLeftTemplate: String?,
        headerMiddle: Int,
        headerMiddleTemplate: String?,
        headerRight: Int,
        headerRightTemplate: String?,
        footerLeft: Int,
        footerLeftTemplate: String?,
        footerMiddle: Int,
        footerMiddleTemplate: String?,
        footerRight: Int,
        footerRightTemplate: String?,
    ): List<ChromeBinding> = listOf(
        ChromeBinding(ChromeRegion.Header, ChromeSlot.Left, headerLeft, headerLeftTemplate),
        ChromeBinding(ChromeRegion.Header, ChromeSlot.Middle, headerMiddle, headerMiddleTemplate),
        ChromeBinding(ChromeRegion.Header, ChromeSlot.Right, headerRight, headerRightTemplate),
        ChromeBinding(ChromeRegion.Footer, ChromeSlot.Left, footerLeft, footerLeftTemplate),
        ChromeBinding(ChromeRegion.Footer, ChromeSlot.Middle, footerMiddle, footerMiddleTemplate),
        ChromeBinding(ChromeRegion.Footer, ChromeSlot.Right, footerRight, footerRightTemplate),
    )

    /**
     * 单槽渲染：模板 → 文本。
     *
     * 空白模板直接落空串；未知占位符由 [ReaderInfoTemplate.parse] 原样保留（不吞字、不改写）。
     * W98 拼接口径：空段不参与拼接，夹在两段之间的分隔符只在相邻两段都非空时插入；
     * 首尾字面量（前缀 / 后缀文字）原样保留（前缀尾随空格不被裁掉）。
     */
    fun renderTemplate(template: String, values: ReaderInfoValues): String {
        if (template.isBlank()) return ""
        val base = ReaderInfoTemplate.collectTokens(template, values)
        // 配对段先收口：页码段 / 章节段各走格式化器——单边空不残留邻接分隔符，
        // 章节总数未知或为 1（单章书）时整段省略（W98 口径）。
        val tokens = mutableListOf<ReaderInfoTemplate.TemplateToken>()
        fun matchPair(index: Int, first: String, second: String): ReaderInfoTemplate.TemplateToken.Value? {
            val firstToken = base[index] as? ReaderInfoTemplate.TemplateToken.Value ?: return null
            if (firstToken.placeholder != first) return null
            if (index + 2 >= base.size) return null
            if (base[index + 1] !is ReaderInfoTemplate.TemplateToken.Literal) return null
            val third = base[index + 2] as? ReaderInfoTemplate.TemplateToken.Value ?: return null
            return third.takeIf { it.placeholder == second }
        }
        var i = 0
        while (i < base.size) {
            val pageMatch = matchPair(i, ReaderInfoTemplate.PAGE, ReaderInfoTemplate.TOTAL_PAGES)
            if (pageMatch != null) {
                val firstText = (base[i] as ReaderInfoTemplate.TemplateToken.Value).text
                tokens.add(
                    ReaderInfoTemplate.TemplateToken.Value(
                        ReaderInfoTemplate.PAGE,
                        ReaderInfoTemplate.pagePair(firstText, pageMatch.text),
                    ),
                )
                i += 3
                continue
            }
            val chapMatch = matchPair(i, ReaderInfoTemplate.CHAPTER, ReaderInfoTemplate.TOTAL_CHAPTERS)
            if (chapMatch != null) {
                val firstText = (base[i] as ReaderInfoTemplate.TemplateToken.Value).text
                tokens.add(
                    ReaderInfoTemplate.TemplateToken.Value(
                        ReaderInfoTemplate.CHAPTER,
                        ReaderInfoTemplate.chapterPair(firstText, chapMatch.text),
                    ),
                )
                i += 3
                continue
            }
            tokens.add(base[i])
            i++
        }
        val out = StringBuilder()
        tokens.forEachIndexed { index, token ->
            when (token) {
                is ReaderInfoTemplate.TemplateToken.Literal -> {
                    // 首尾字面量是前缀 / 后缀文字，原样保留；夹在两段真值之间的字面量才算分隔符，
                    // 仅在相邻两段真值都非空时插入，单边空不残留邻接分隔符。
                    // 落空段（电量哨兵 <0 的数值段 / 图标段）也算空段：其邻接分隔符一并丢弃，
                    // 不残留尾随空格；段间纯空白分隔符归一为单空格（W98 段间统一单空格口径）。
                    val prevToken = tokens.getOrNull(index - 1)
                    val nextToken = tokens.getOrNull(index + 1)
                    if (prevToken == null || nextToken == null) {
                        out.append(token.text)
                        return@forEachIndexed
                    }
                    val prevBlank = segmentIsBlank(prevToken, values)
                    val nextBlank = segmentIsBlank(nextToken, values)
                    if (!prevBlank && !nextBlank) {
                        out.append(if (token.text.trim().isEmpty()) " " else token.text)
                    }
                }
                is ReaderInfoTemplate.TemplateToken.Value -> {
                    if (token.placeholder == ReaderInfoTemplate.BATTERY) {
                        if (values.battery >= 0) out.append("${values.battery.coerceIn(0, 100)}%")
                    } else {
                        out.append(token.text)
                    }
                }
                is ReaderInfoTemplate.TemplateToken.Icon -> {
                    // 纯图标槽（`{电量图标}`，showLevel=false）：编码为「标记一 + 百分比」；
                    // 图标 + 数值槽（`{电量图标数值}`，showLevel=true）：编码为「标记二 + 百分比」，
                    // 浮层识别标记后画 Canvas 电池图标并在壳内内嵌数字（见 InkChromeBatteryIcon），
                    // 不进文本渲染。电量不可用（level < 0，见 InkChromeLive）段落落空，
                    // 标记与数字都不上屏，不假 0%。
                    if (token.level >= 0) {
                        val clamped = token.level.coerceIn(0, 100)
                        if (token.showLevel) {
                            out.append(BATTERY_NUMBER_MARKER).append(clamped)
                        } else {
                            out.append(BATTERY_ICON_MARKER).append(clamped)
                        }
                    }
                }
            }
        }
        return out.toString()
    }

    /**
     * 判定一段（Value / Icon）在当前真值下是否落空：空白文本算空；电量哨兵（battery < 0）的
     * 数值段与图标段也落空（不上屏、不假 0%），供分隔符邻接判定把落空段当作空段。
     */
    private fun segmentIsBlank(
        token: ReaderInfoTemplate.TemplateToken,
        values: ReaderInfoValues,
    ): Boolean = when (token) {
        is ReaderInfoTemplate.TemplateToken.Value ->
            (token.placeholder == ReaderInfoTemplate.BATTERY && values.battery < 0) ||
                token.text.isBlank()
        is ReaderInfoTemplate.TemplateToken.Icon -> token.level < 0
        else -> false
    }

    /**
     * 槽位是否引用了进度类占位符：`{阅读进度}` / `{页码}` / `{总页数}` / `{章节序号}` /
     * `{章节总数}` 任一命中即 `true`。
     *
     * `{时间}` / `{电量}` / `{电量图标}` / `{电量图标数值}` / `{书名}` / `{章节}` /
     * `{剩余时长}` 不属于进度类，章未就绪时不受门禁影响。
     */
    fun slotNeedsChapterReady(template: String?): Boolean {
        if (template.isNullOrBlank()) return false
        return PROGRESS_PLACEHOLDERS.any { template.contains(it) }
    }

    /**
     * 按槽门禁：章未就绪且槽模板引用了进度类占位符时，槽文本落空串；否则原样返回。
     *
     * 保守口径：槽内只要含任一进度占位符（如 `{书名} {页码}`），整槽落空，不做半槽保留；
     * 未就绪时进度 / 页码真值本身为空，半槽保留易留下残字或孤立分隔符。空槽仍占 1/3 列位，
     * 不改变三槽等宽布局。
     */
    fun gateSlotByChapter(text: String, template: String?, chapterReady: Boolean): String =
        if (!chapterReady && slotNeedsChapterReady(template)) "" else text

    /**
     * 页脚槽位是否需要「章节就绪」门禁（W12 按槽自动推导；纯 JVM 纯函数，无 android / Compose 依赖）。
     *
     * 判定依据 = 该槽位绑定的**最终模板**实际产出内容是否依赖章节进度真值：
     *  - 最终模板取自 [resolveTemplate]：自定义模板非 `null` 原样采用，仅 `null`（缺省）或含
     *    非法占位符时回落旧类型编号对应的 `ReaderInfoTemplate.fromLegacy` 模板（依据 baseline
     *    `InkChromeSlots.kt:68` `InkChrome.templateFor`；桶内 `ReaderInfoTemplate.kt:124-137` `fromLegacy`）；
     *  - 模板命中进度类占位符 → 需门禁。进度类清单 = 本件 [PROGRESS_PLACEHOLDERS]
     *    （`InkChromeSix.kt:100-106`）：`{阅读进度}` / `{页码}` / `{总页数}` / `{章节序号}` /
     *    `{章节总数}`（常量见桶内 `ReaderInfoTemplate.kt:28-32`）；
     *  - 其余占位符 → 不需要门禁：`{书名}` / `{章节}` / `{时间}` / `{电量}` / `{电量图标}` /
     *    `{电量图标数值}` / `{剩余时长}`（桶内 `ReaderInfoTemplate.kt:22-27,33`；`{剩余时长}`
     *    未纳入进度清单，与本件 [slotNeedsChapterReady] 既有口径一致）；
     *  - 空模板 / `null` 模板 / 未知旧类型编号（`fromLegacy` 回落空串，桶内 `ReaderInfoTemplate.kt:136`）
     *    → 不需要门禁。
     *
     * 与页眉既有 [slotNeedsChapterReady] 同源：进度占位符清单不另造第二份；本件只是把判定输入
     * 从「模板串」换成「槽位绑定」，旧类型编号经 `fromLegacy` 解析后再判占位符。
     */
    internal fun footerSlotNeedsChapterReady(binding: ChromeBinding): Boolean =
        slotNeedsChapterReady(resolveTemplate(binding))

    /**
     * 页脚三槽门禁掩码（W12）：整行门禁开关 + 按槽推导合成 `[Left, Middle, Right]` 三槽布尔表。
     *
     * @param bindings 六槽绑定（顺序同 [slots]）；页眉绑定忽略，只取页脚三槽。
     * @param rowGate 整行门禁开关：
     *   - `false` → 三槽全放行（掩码 `[false, false, false]`），保留旧「不做章节就绪门禁」回退口径；
     *   - `true` → 逐槽推导：命中进度类占位符的槽置 `true`（未就绪需落空），其余置 `false`。
     * @return 与 [ChromeSlot.Left] / [ChromeSlot.Middle] / [ChromeSlot.Right] 一一对应的三槽掩码；
     *   绑定缺失的页脚槽位按 `false` 兜底（放行）。
     */
    internal fun footerGateMask(bindings: List<ChromeBinding>, rowGate: Boolean = true): List<Boolean> {
        val footerBindings = bindings.filter { it.region == ChromeRegion.Footer }
        return listOf(ChromeSlot.Left, ChromeSlot.Middle, ChromeSlot.Right).map { slot ->
            val binding = footerBindings.firstOrNull { it.slot == slot }
            rowGate && binding != null && footerSlotNeedsChapterReady(binding)
        }
    }

    /** 页脚槽位在 [footerGateMask] 三槽表中的序号：左 0 / 中 1 / 右 2。 */
    private fun footerSlotOrdinal(slot: ChromeSlot): Int = when (slot) {
        ChromeSlot.Left -> 0
        ChromeSlot.Middle -> 1
        ChromeSlot.Right -> 2
    }

    /**
     * 六槽装配。
     *
     * @param bindings 槽位绑定，顺序按 [slots]；同一槽位重复给定时后写覆盖先写。
     * @param values 占位符真值。
     * @param headerMode 页眉模式（[HeaderMode]）。
     * @param footerMode 页脚模式（[FooterMode]）。
     * @param statusBarVisible 当前状态栏是否显示（页眉 FOLLOW_STATUS_BAR 模式用）。
     * @param chapterReady 章 / 页是否已就绪（总页 > 0 且当前页 > 0）；未就绪时页脚门禁口径见
     *   [gateFooterProgress]；页眉不做整行门禁，仅引用进度类占位符的槽位落空。
     * @param gateHeaderProgress 页眉进度槽门禁开关，默认 `true`；置 `false` 回退旧行为（页眉槽不做
     *   chapterReady 门禁，进度 / 页码文本原样上屏），便于对照与紧急回退。页脚门禁不受此开关影响。
     * @param gateFooterProgress 页脚进度门禁开关，默认 `true`（前 7 个形参名 / 类型 / 顺序冻结不改，
     *   仅在末尾追加本形参）：
     *   - `true`：保持现有**整行门禁**，一字不改——`footerVisible = chapterReady && hasText && mode`，
     *     页脚槽不做按槽门禁；未就绪时整行收空态，不出孤立的 `0%` 进度段（口径对齐
     *     `InkChromeSegments.footerVisible` 的 chapterReady 门禁）；
     *   - `false`：改为与页眉对称的**按槽门禁**——行可见不再受 `chapterReady` 约束，
     *     `footerVisible = hasText && mode`；页脚三槽各走 [gateSlotByChapter]，只收引用进度类
     *     占位符（`{阅读进度}` / `{页码}` / `{总页数}` / `{章节序号}` / `{章节总数}`）的槽，
     *     `{时间}` / `{电量}` / `{书名}` 等非进度槽照显。
     *
     * W12 按槽推导：页脚「哪一槽需要章节就绪门禁」由 [footerSlotNeedsChapterReady] /
     * [footerGateMask] 按槽位绑定内容自动推导，装配层不硬编码槽位；`gateFooterProgress` 形参名 /
     * 类型 / 顺序 / 默认值与旧两口径外部行为均保持不变。
     */
    fun assemble(
        bindings: List<ChromeBinding>,
        values: ReaderInfoValues,
        headerMode: Int = HeaderMode.SHOW,
        footerMode: Int = FooterMode.SHOW,
        statusBarVisible: Boolean = false,
        chapterReady: Boolean = true,
        gateHeaderProgress: Boolean = true,
        gateFooterProgress: Boolean = true,
    ): ChromeSlotTexts {
        var headerLeft = ""
        var headerMiddle = ""
        var headerRight = ""
        var footerLeft = ""
        var footerMiddle = ""
        var footerRight = ""
        // 页脚三槽门禁掩码：整行开关（gateFooterProgress）+ 按槽自动推导合成。
        // 旧两口径外部行为不变：true 整行门禁（可见性层裁决，槽文本不收空）；false 按槽门禁
        // （进度类槽未就绪落空，非进度槽照显）。「哪一槽需要门禁」的推导收口在 [footerGateMask]。
        val footerMask = footerGateMask(bindings, rowGate = true)
        bindings.forEach { binding ->
            val template = resolveTemplate(binding)
            var text = renderTemplate(template, values)
            if (binding.region == ChromeRegion.Header && gateHeaderProgress) {
                text = gateSlotByChapter(text, template, chapterReady)
            }
            // 页脚按槽门禁仅在 gateFooterProgress=false 分支生效；true 分支保持整行门禁现状，
            // 槽文本不做按槽收空，与 patch244 行为完全一致。
            if (binding.region == ChromeRegion.Footer && !gateFooterProgress &&
                footerMask[footerSlotOrdinal(binding.slot)]
            ) {
                text = gateSlotByChapter(text, template, chapterReady)
            }
            when (binding.region) {
                ChromeRegion.Header -> when (binding.slot) {
                    ChromeSlot.Left -> headerLeft = text
                    ChromeSlot.Middle -> headerMiddle = text
                    ChromeSlot.Right -> headerRight = text
                }

                ChromeRegion.Footer -> when (binding.slot) {
                    ChromeSlot.Left -> footerLeft = text
                    ChromeSlot.Middle -> footerMiddle = text
                    ChromeSlot.Right -> footerRight = text
                }
            }
        }
        val texts = ChromeSlotTexts(
            headerLeft = headerLeft,
            headerMiddle = headerMiddle,
            headerRight = headerRight,
            footerLeft = footerLeft,
            footerMiddle = footerMiddle,
            footerRight = footerRight,
        )
        return texts.copy(
            headerVisible = texts.headerHasText &&
                InkChrome.headerVisible(headerMode, statusBarVisible),
            footerVisible = if (gateFooterProgress) {
                // 整行门禁（默认，等价现状）：行可见再叠 chapterReady，未就绪整行收空态。
                chapterReady && texts.footerHasText && InkChrome.footerVisible(footerMode)
            } else {
                // 按槽门禁：行可见只看模式与有无字，不受 chapterReady 约束；进度类槽已在上面落空。
                texts.footerHasText && InkChrome.footerVisible(footerMode)
            },
        )
    }
}
