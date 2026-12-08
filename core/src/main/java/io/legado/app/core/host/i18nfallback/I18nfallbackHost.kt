package io.legado.app.core.host.i18nfallback

/**
 * 缺失回退链判定层（纯 JVM，不读资源文件；事件进结论出）。
 * 判据：① 先查 语言-地区 精确档 ② 未命中回语言级 ③ 再回简中 zh-CN ④ 最后以原文键兜底
 * ⑤ 命中档随 chain 逐级刷新 ⑥ 四态收口：精确 Ready，兜底 Degraded，无包 Empty，空键 Failed。
 */
class I18nfallbackHost {

    private companion object {
        const val ZH_CN = "zh-CN"
    }

    /** 当前回退结论快照（不可变，外部只读）；快照只经事件入口更新，防止旁路改写。 */
    var state: FallbackState = FallbackState(FallbackState.EMPTY_ENTRY, 0L)
        private set

    /** 宿主显式四态；外露给接线侧判定，不在 Host 内部隐式流转。 */
    var stage: FallbackStage = FallbackStage.Empty
        private set

    /** Failed 携带的拦截原因；常规态为空串，避免残留上一次失败说明。 */
    var reason: String = ""
        private set

    /** 累计统计只读快照；统计只做上报，不参与状态迁移判定。 */
    var stats: FallbackStats = FallbackStats.Empty
        private set

    private var entry: FallbackEntry = FallbackState.EMPTY_ENTRY
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: I18nfallbackEvent): FallbackState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is I18nfallbackEvent.Resolve -> onResolve(event.request, event.nowMs)
            is I18nfallbackEvent.Reset -> onReset()
        }
    }

    private fun onResolve(request: LocaleRequest, nowMs: Long): FallbackState {
        if (stage == FallbackStage.Failed) return reject()
        if (request.key.isBlank()) {
            fail("文案键为空")
            return publish(nowMs)
        }
        if (request.bundles.isEmpty()) {
            entriesEmpty()
            return publish(nowMs)
        }
        val tag = request.locale.trim().lowercase().replace('_', '-')
        val language = tag.substringBefore('-', tag)
        val normalized = request.bundles.mapKeys { it.key.trim().lowercase() }
        val chain = mutableListOf<String>()
        chain.add(tag)
        if (language != tag) chain.add(language)
        chain.add(ZH_CN.lowercase())
        chain.add(FallbackTier.ORIGINAL)

        var resolved: String? = null
        var tier = ""
        normalized[tag]?.get(request.key)?.let {
            resolved = it
            tier = FallbackTier.EXACT
        }
        if (resolved == null && language != tag) {
            normalized[language]?.get(request.key)?.let {
                resolved = it
                tier = FallbackTier.LANGUAGE
            }
        }
        if (resolved == null) {
            normalized[ZH_CN.lowercase()]?.get(request.key)?.let {
                resolved = it
                tier = FallbackTier.ZH_CN
            }
        }
        if (resolved == null) {
            resolved = request.key
            tier = FallbackTier.ORIGINAL
        }
        entry = FallbackEntry(request.key, resolved ?: request.key, tier, chain.toList())
        degraded = tier != FallbackTier.EXACT
        stats = if (degraded) {
            stats.copy(fallbackCount = stats.fallbackCount + 1)
        } else {
            stats.copy(readyCount = stats.readyCount + 1)
        }
        refreshStage()
        return publish(nowMs)
    }

    private fun entriesEmpty() {
        entry = FallbackState.EMPTY_ENTRY
        degraded = false
        stage = FallbackStage.Empty
    }

    private fun onReset(): FallbackState {
        entry = FallbackState.EMPTY_ENTRY
        degraded = false
        reason = ""
        stage = FallbackStage.Empty
        return publish(0L)
    }

    private fun refreshStage() {
        if (stage == FallbackStage.Failed) return
        stage = when {
            degraded -> FallbackStage.Degraded
            else -> FallbackStage.Ready
        }
    }

    private fun reject(): FallbackState {
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = FallbackStage.Failed
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): FallbackState {
        state = FallbackState(entry, nowMs)
        return state
    }
}
