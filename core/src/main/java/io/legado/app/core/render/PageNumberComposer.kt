package io.legado.app.core.render

/**
 * 页脚页码合成器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕给定 [PageNumberRequest]（样式 + 位置 + 当前页 + 可选总页数 + 模板），输出
 * [PageNumberState] 三态之一：已生成（模板占位符替换为当期值，携带文本与位置）、已占位
 * （页码未就绪，携带占位符）、拒绝（样式 / 位置未知、页码非正、比式缺总页数、总页数小于
 * 页码、罗马超上限、模板空 / 超长 / 非法记号，带原因码）。本件不算格宽、不做截断、不读写
 * 设置持久化；真实字形宽度与上屏落格由后置接线层另单消费。
 *
 * 〔判定顺序〕样式闸 → 位置闸 → 模板闸（空 / 超长 / 记号合法）→ 页码就绪闸 → 页码非正闸
 * → 样式专属闸（比式总页数、罗马上限）→ 模板替换成文。任一非法维度落封闭 sealed 分支，
 * 不抛裸异常、不补默认样式 / 位置 / 页码。
 *
 * 〔幂等口径〕纯函数：同一 [PageNumberRequest] 与同一配置重复合成，状态、字段与事件序列
 * 逐项相等；不依赖调用次序、不保留跨请求可变状态、不依赖哈希序（罗马换算表与模板扫描均按
 * 固定顺序遍历）。
 */
object PageNumberComposer {

    /**
     * 合成规格：罗马上限、模板长度上限、占位符集中一处注入，阈值边界见
     * [PageNumberThresholds]；接线层可按页面口径覆盖，缺省走 [Default]。
     *
     * @property romanMax 罗马数字可表示上限；超出落 [PageNumberRejectReason.ROMAN_OUT_OF_RANGE]。
     * @property maxTemplateChars 模板字符数上限；超出落 [PageNumberRejectReason.TEMPLATE_TOO_LONG]。
     * @property pendingPlaceholder 页码未就绪时占位分支携带的上屏文本。
     */
    data class ComposeConfig(
        val romanMax: Int = PageNumberThresholds.ROMAN_MAX,
        val maxTemplateChars: Int = PageNumberThresholds.MAX_TEMPLATE_CHARS,
        val pendingPlaceholder: String = PageNumberThresholds.PENDING_PLACEHOLDER,
    ) {
        companion object {
            /** 默认规格：罗马上限 3999、模板上限 24 字符、占位符三连中点。 */
            val Default: ComposeConfig = ComposeConfig()
        }
    }

    /**
     * 合成结果：最终状态 + 按序记录的事件序列；事件供接线层追溯判定路径，不参与文本计算。
     *
     * @property state 三态互斥合成结果。
     * @property events 事件序列，末条恒为 [PageNumberEvent.DecisionRecorded]。
     */
    data class ComposeOutcome(
        val state: PageNumberState,
        val events: List<PageNumberEvent>,
    )

    /**
     * 合成便捷入口：只取最终状态；需要判定路径事件时走 [composeWithEvents]。
     *
     * @param request 样式 + 位置 + 页码 + 总页数 + 模板请求。
     * @param config 合成规格，缺省走 [ComposeConfig.Default]。
     * @return 三态互斥合成结果。
     */
    fun compose(
        request: PageNumberRequest,
        config: ComposeConfig = ComposeConfig.Default,
    ): PageNumberState = composeWithEvents(request, config).state

    /**
     * 合成全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param request 样式 + 位置 + 页码 + 总页数 + 模板请求。
     * @param config 合成规格。
     */
    fun composeWithEvents(
        request: PageNumberRequest,
        config: ComposeConfig = ComposeConfig.Default,
    ): ComposeOutcome {
        val events = mutableListOf<PageNumberEvent>()
        events += PageNumberEvent.RequestReceived(request)

        // 样式闸：null 视为未知，不就近取纯数字兜底。
        val style = request.style
        if (style == null) {
            val reason = "样式未知：null；不猜纯数字兜底，须上层显式传入样式枚举"
            events += PageNumberEvent.InputChecked(false, reason)
            return reject(events, reason, PageNumberRejectReason.STYLE_UNKNOWN)
        }

        // 位置闸：null 视为未知，不就近取居中兜底。
        val position = request.position
        if (position == null) {
            val reason = "位置未知：null；不猜居中兜底，须上层显式传入位置枚举"
            events += PageNumberEvent.InputChecked(false, reason)
            return reject(events, reason, PageNumberRejectReason.POSITION_UNKNOWN)
        }

        // 模板闸：空串、超长、非法记号分别落不同拒绝码，不静默保留脏模板。
        if (request.template.isEmpty()) {
            val reason = "模板为空：须上层回传含 ${PageNumberThresholds.TOKEN_PAGE} 的非空模板"
            events += PageNumberEvent.InputChecked(false, reason)
            return reject(events, reason, PageNumberRejectReason.TEMPLATE_EMPTY)
        }
        if (request.template.length > config.maxTemplateChars) {
            val reason = "模板长度 ${request.template.length} 字符 > 上限 ${config.maxTemplateChars}；须上层回传短模板"
            events += PageNumberEvent.InputChecked(false, reason)
            return reject(events, reason, PageNumberRejectReason.TEMPLATE_TOO_LONG)
        }
        if (!isTemplateWellFormed(request.template)) {
            val reason = "模板含非法占位符：仅允许 ${PageNumberThresholds.TOKEN_PAGE} / " +
                "${PageNumberThresholds.TOKEN_TOTAL}，不成对花括号与未登记记号均拒绝"
            events += PageNumberEvent.InputChecked(false, reason)
            return reject(events, reason, PageNumberRejectReason.TEMPLATE_MALFORMED)
        }
        events += PageNumberEvent.InputChecked(true, null)

        // 页码就绪闸：null 表示分页尚未完成，落占位分支，不补默认页码。
        val page = request.page
        if (page == null) {
            events += PageNumberEvent.PageChecked(ready = false, valid = true)
            val state: PageNumberState = PageNumberState.Pending(
                placeholder = config.pendingPlaceholder,
                position = position,
            )
            events += PageNumberEvent.DecisionRecorded(state)
            return ComposeOutcome(state, events)
        }

        // 页码非正闸：页码须从 1 起始。
        if (page <= 0) {
            val reason = "页码 $page（非正）；须上层回传 > 0 的页码"
            events += PageNumberEvent.PageChecked(ready = true, valid = false)
            return reject(events, reason, PageNumberRejectReason.PAGE_NOT_POSITIVE)
        }
        events += PageNumberEvent.PageChecked(ready = true, valid = true)

        // 样式专属闸：比式须有合法总页数；罗马数字须在可表示上限内。
        val referencesTotal = request.template.contains(PageNumberThresholds.TOKEN_TOTAL)
        val totalPages = request.totalPages
        if (style == PageNumberStyle.RATIO || referencesTotal) {
            if (totalPages == null) {
                val reason = "比式 / 模板引用总页数但未给总页数；须上层分页完成后回传总页数"
                events += PageNumberEvent.PageChecked(ready = true, valid = false)
                return reject(events, reason, PageNumberRejectReason.TOTAL_MISSING)
            }
            if (totalPages <= 0 || totalPages < page) {
                val reason = "总页数 $totalPages 小于页码 $page（或非正）；页码越界，不静默钳位"
                events += PageNumberEvent.PageChecked(ready = true, valid = false)
                return reject(events, reason, PageNumberRejectReason.TOTAL_LESS_THAN_PAGE)
            }
        }
        if (style == PageNumberStyle.ROMAN && page > config.romanMax) {
            val reason = "页码 $page 超过罗马上限 ${config.romanMax}；标准减法式不可表示，不引入乘千记号"
            events += PageNumberEvent.PageChecked(ready = true, valid = false)
            return reject(events, reason, PageNumberRejectReason.ROMAN_OUT_OF_RANGE)
        }

        // 生成当期页码文本：当前页占位符只代当前页（纯数字直出 / 罗马标准减法式）；
        // 比式「当前页/总页数」由模板里的总页数占位符拼出，不在此把总页数烤进当前页文本，避免再被模板替换追加一次。
        val pageText = when (style) {
            PageNumberStyle.PLAIN -> page.toString()
            PageNumberStyle.RATIO -> page.toString()
            PageNumberStyle.ROMAN -> toRoman(page)
        }
        val totalText = totalPages?.toString()
        val text = renderTemplate(request.template, pageText, totalText)

        events += PageNumberEvent.TextComposed(text)
        val state: PageNumberState = PageNumberState.Rendered(
            text = text,
            position = position,
            style = style,
        )
        events += PageNumberEvent.DecisionRecorded(state)
        return ComposeOutcome(state, events)
    }

    /**
     * 模板记号合法性扫描：逐段配对花括号，仅承认两个登记占位符；
     * 不成对、嵌套或未登记记号一律判非法。扫描按固定下标顺序，结果不依赖哈希序。
     */
    private fun isTemplateWellFormed(template: String): Boolean {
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
            if (close < 0) return false
            val token = template.substring(index, close + 1)
            if (token != PageNumberThresholds.TOKEN_PAGE &&
                token != PageNumberThresholds.TOKEN_TOTAL
            ) {
                return false
            }
            index = close + 1
        }
        return true
    }

    /** 模板替换：当前页占位符替换为 [pageText]；总页数占位符在总页数就绪时替换为 [totalText]。 */
    private fun renderTemplate(template: String, pageText: String, totalText: String?): String {
        val withPage = template.replace(PageNumberThresholds.TOKEN_PAGE, pageText)
        return if (totalText != null) {
            withPage.replace(PageNumberThresholds.TOKEN_TOTAL, totalText)
        } else {
            withPage
        }
    }

    /**
     * 标准减法式罗马数字换算：按千 / 百 / 十 / 个位的固定表贪心拼串；
     * 入参已在上游通过上限闸，此处不再重复判界。
     */
    private fun toRoman(value: Int): String {
        var remaining = value
        val builder = StringBuilder()
        for ((arabic, roman) in ROMAN_TABLE) {
            while (remaining >= arabic) {
                builder.append(roman)
                remaining -= arabic
            }
        }
        return builder.toString()
    }

    /** 落拒绝分支：结论事件收尾；检视事件由各闸口按维度先行追加，返回封闭结果，不补默认值。 */
    private fun reject(
        events: MutableList<PageNumberEvent>,
        reason: String,
        reasonCode: PageNumberRejectReason,
    ): ComposeOutcome {
        val state = PageNumberState.Rejected(reason = reason, reasonCode = reasonCode)
        events += PageNumberEvent.DecisionRecorded(state)
        return ComposeOutcome(state, events)
    }

    /** 罗马换算固定表：大数在前，含 900 / 400 / 90 / 40 / 9 / 4 减法式；顺序固定，禁改哈希序。 */
    private val ROMAN_TABLE: List<Pair<Int, String>> = listOf(
        1000 to "M",
        900 to "CM",
        500 to "D",
        400 to "CD",
        100 to "C",
        90 to "XC",
        50 to "L",
        40 to "XL",
        10 to "X",
        9 to "IX",
        5 to "V",
        4 to "IV",
        1 to "I",
    )
}
