package io.legado.app.core.settingsdeepen.reset

import io.legado.app.core.settings.items.model.SettingItem

/**
 * 批量重置引擎：选键 → 白名单保留 → 未知键跳过 → 回默认 → 计数留痕（纯 JVM 纯函数）。
 *
 * 为什么计划与落地分两步：计划是只读裁决（动哪些键、留哪些键、跳过哪些键），落地才改
 * 项表；两步分开便于先展示计划让用户确认，也便于单测核对选键口径而不碰项表副本。
 */
object ResetEngine {

    /**
     * 重置计划：三类键清单 + 逐条留痕；不可变。
     * @param resetKeys 本次回默认的键（有序，按键名升序）。
     * @param keptWhitelist 命中白名单保留的键。
     * @param skippedUnknown 清单提及但项表内不存在的键。
     * @param traces 逐条留痕，顺序与处理顺序一致。
     */
    data class ResetPlan(
        val resetKeys: List<String>,
        val keptWhitelist: List<String>,
        val skippedUnknown: List<String>,
        val traces: List<ResetTrace>,
    )

    /**
     * 重置回执：落地后的新项表 + 计划 + 计数画像。
     * @param items 重置后的全量项表；未命中的键原样保留。
     * @param plan 本次裁决计划。
     * @param counters 按分类归集的重置计数。
     */
    data class ResetReport(
        val items: Map<String, SettingItem>,
        val plan: ResetPlan,
        val counters: ResetCounters,
    )

    /**
     * 裁决重置计划（不改项表）。
     *
     * @param request 重置请求；口径 / 白名单 / 显式目标键。
     * @param items 当前项表；键为全限定名。
     * @param categoryOf 键 → 分类映射；缺项归入 [ResetCounters.UNCLASSIFIED]。
     */
    fun plan(
        request: ResetRequest,
        items: Map<String, SettingItem>,
        categoryOf: Map<String, String>,
    ): ResetPlan {
        val candidates = selectCandidates(request, items, categoryOf)
        val resetKeys = mutableListOf<String>()
        val keptWhitelist = mutableListOf<String>()
        val skippedUnknown = mutableListOf<String>()
        val traces = mutableListOf<ResetTrace>()

        candidates.forEach { key ->
            val item = items[key]
            when {
                item == null -> {
                    // 未知键跳过：不补默认项、不抛异常，留痕交接线层核对清单。
                    skippedUnknown.add(key)
                    traces.add(ResetTrace.UnknownKeySkipped(key))
                }
                request.isWhitelisted(key) -> {
                    keptWhitelist.add(key)
                    traces.add(ResetTrace.KeptWhitelist(key))
                }
                else -> {
                    resetKeys.add(key)
                    traces.add(ResetTrace.ResetToDefault(key, categoryOf[key] ?: ResetCounters.UNCLASSIFIED))
                }
            }
        }

        return ResetPlan(
            resetKeys = resetKeys.sorted(),
            keptWhitelist = keptWhitelist.sorted(),
            skippedUnknown = skippedUnknown.sorted(),
            traces = traces.toList(),
        )
    }

    /**
     * 把计划落到新项表：计划内键调 [SettingItem.reset] 回默认，其余键原样保留。
     * 原项表不被修改；白名单键与未知键不出现在重置集合内。
     */
    fun apply(plan: ResetPlan, items: Map<String, SettingItem>): Map<String, SettingItem> {
        val resetSet = plan.resetKeys.toSet()
        return items.mapValues { (key, item) ->
            if (key in resetSet) item.reset() else item
        }
    }

    /**
     * 一步出回执：先裁决计划，再落地，最后归集计数。
     * @param nowMs 计数画像时间戳（毫秒）；由调用方入参，本件不读系统时钟。
     */
    fun run(
        request: ResetRequest,
        items: Map<String, SettingItem>,
        categoryOf: Map<String, String>,
        nowMs: Long,
    ): ResetReport {
        val plan = plan(request, items, categoryOf)
        val nextItems = apply(plan, items)
        var counters = ResetCounters.empty(nowMs)
        plan.traces.forEach { trace ->
            if (trace is ResetTrace.ResetToDefault) {
                counters = counters.increment(trace.category)
            }
        }
        return ResetReport(items = nextItems, plan = plan, counters = counters)
    }

    /** 选键：显式目标键优先；否则 ALL 取全表，CATEGORY 取分类命中项；结果升序去重。 */
    private fun selectCandidates(
        request: ResetRequest,
        items: Map<String, SettingItem>,
        categoryOf: Map<String, String>,
    ): List<String> {
        val explicit = request.explicitKeys
        if (explicit.isNotEmpty()) return explicit.sorted()

        return when (request.scope) {
            ResetScope.ALL -> items.keys.sorted()
            ResetScope.CATEGORY -> items.keys.filter { key ->
                categoryOf[key] == request.category
            }.sorted()
        }
    }
}
