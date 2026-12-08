package io.legado.app.core.host.i18nplurals

/**
 * 量词与复数档判定层（纯 JVM，不读资源文件；事件进结论出）。
 * 判据：① 中文恒 OTHER 无复数 ② 英文 1 为 ONE 其余 OTHER ③ 俄语末位/末两位分 ONE/FEW/MANY
 * ④ 所选档缺模板回退 OTHER 记 Degraded ⑤ {count}/{n} 占位符替换为数量 ⑥ 四态收口。
 */
class I18npluralsHost {

    /** 当前复数结论快照（不可变，外部只读）；快照只经事件入口更新，防止旁路改写。 */
    var state: PluralState = PluralState(PluralState.EMPTY_ENTRY, 0L)
        private set

    /** 宿主显式四态；外露给接线侧判定，不在 Host 内部隐式流转。 */
    var stage: PluralStage = PluralStage.Empty
        private set

    /** Failed 携带的拦截原因；常规态为空串，避免残留上一次失败说明。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记；随事件留痕，便于观测是否落到兜底档或脏数据挡回。 */
    var lastMark: PluralMark = PluralMark.PLAIN
        private set

    /** 累计统计只读快照；统计只做上报，不参与状态迁移判定。 */
    var stats: PluralStats = PluralStats.Empty
        private set

    private var entry: PluralEntry = PluralState.EMPTY_ENTRY
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: I18npluralsEvent): PluralState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is I18npluralsEvent.Resolve -> onResolve(event.request, event.nowMs)
            is I18npluralsEvent.Reset -> onReset()
        }
    }

    private fun onResolve(request: PluralRequest, nowMs: Long): PluralState {
        if (stage == PluralStage.Failed) return reject()
        if (request.count < 0L) {
            fail("数量为负：${request.count}")
            return publish(nowMs)
        }
        if (request.language.isBlank()) {
            fail("语种为空")
            return publish(nowMs)
        }
        if (request.templates.isEmpty()) {
            entriesEmpty()
            return publish(nowMs)
        }
        val lang = request.language.trim().lowercase()
        val category = pickCategory(lang, request.count)
        val direct = request.templates[category]
        val fallback = direct == null
        val pattern = direct ?: request.templates[PluralCategory.OTHER]
        if (pattern == null) {
            fail("档位 $category 与 other 档均无模板")
            return publish(nowMs)
        }
        val text = substitute(pattern, request.count)
        entry = PluralEntry(request.count, lang, category, text, fallback)
        degraded = fallback
        lastMark = if (fallback) PluralMark.FALLBACK else PluralMark.PLAIN
        stats = if (fallback) {
            stats.copy(fallbackCount = stats.fallbackCount + 1)
        } else {
            stats.copy(readyCount = stats.readyCount + 1)
        }
        refreshStage()
        return publish(nowMs)
    }

    /** 按语种与数量选档：中文无复数；英文单复；俄语三档；其余按英文规则。 */
    private fun pickCategory(lang: String, count: Long): String {
        if (lang.startsWith("zh")) return PluralCategory.OTHER
        if (lang.startsWith("ru")) return pickRussian(count)
        return if (count == 1L) PluralCategory.ONE else PluralCategory.OTHER
    }

    /** 俄语：末位 1 且末两位非 11 为 ONE；末位 2–4 且末两位非 12–14 为 FEW；其余 MANY。 */
    private fun pickRussian(count: Long): String {
        val last = count % 10L
        val lastTwo = count % 100L
        if (last == 1L && lastTwo != 11L) return PluralCategory.ONE
        if (last in 2L..4L && lastTwo !in 12L..14L) return PluralCategory.FEW
        return PluralCategory.MANY
    }

    /** 占位符替换：{count} 与 {n} 均替换为数量字符串，其余原样保留。 */
    private fun substitute(pattern: String, count: Long): String {
        return pattern.replace("{count}", count.toString()).replace("{n}", count.toString())
    }

    private fun entriesEmpty() {
        entry = PluralState.EMPTY_ENTRY
        degraded = false
        stage = PluralStage.Empty
        lastMark = PluralMark.PLAIN
    }

    private fun onReset(): PluralState {
        entry = PluralState.EMPTY_ENTRY
        degraded = false
        reason = ""
        stage = PluralStage.Empty
        lastMark = PluralMark.PLAIN
        return publish(0L)
    }

    private fun refreshStage() {
        if (stage == PluralStage.Failed) return
        stage = when {
            degraded -> PluralStage.Degraded
            else -> PluralStage.Ready
        }
    }

    private fun reject(): PluralState {
        lastMark = PluralMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = PluralStage.Failed
        lastMark = PluralMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): PluralState {
        state = PluralState(entry, nowMs)
        return state
    }
}
