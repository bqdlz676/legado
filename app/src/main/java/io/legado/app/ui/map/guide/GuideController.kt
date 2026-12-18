package io.legado.app.ui.map.guide

import com.google.gson.JsonParser

/**
 * 引导状态机（MAP-GUIDE-01 纯 JVM 核心）。
 *
 * 规则口径：
 * - 首次运行（[GuideLifecycle.NotShown]）且资源可用 → 自动出现一次；
 * - 用户跳过 → 记 [GuideLifecycle.Skipped]，后续不再自动出现；
 * - 走完 → 记 [GuideLifecycle.Completed]，后续不再自动出现；
 * - 主动打开（重看 / 帮助）：无论 Skipped / Completed 都允许进入展示；
 *   关闭后不改变「不再自动出现」的判定（会话结束回落到之前的终态）；
 * - [reset] 清空持久化，回到 NotShown（重装等价）；
 * - 持久化读 / 写异常、坏 JSON、未知枚举值：安全回落 NotShown，不崩溃。
 *
 * 为什么状态机与仓储分两件：自动出现与否只看持久化记录；资源成败走 [GuideResourceOutcome]，
 * 两条判定互不污染，单测可分别喂坏存档与坏资源。
 */
class GuideController(
    private val store: GuideStateStore,
) {

    /** 当前持久化记录；读坏一律回落 NotShown。 */
    fun record(): GuideRecord {
        val raw = try {
            store.loadRaw()
        } catch (t: Throwable) {
            return GuideRecord(GuideLifecycle.NotShown)
        }
        return deserialize(raw)
    }

    /**
     * 是否允许自动出现：终态（Skipped / Completed）之后不再自动出现；
     * 其余状态在资源可用时由宿主决定是否进入展示。
     */
    fun shouldAutoShow(): Boolean {
        val lifecycle = record().lifecycle
        return lifecycle != GuideLifecycle.Skipped && lifecycle != GuideLifecycle.Completed
    }

    /**
     * 自动进入展示（首次 / 杀进程恢复）。
     *
     * @return true = 已进入展示；false = 终态抑制，宿主不挂载叠加层。
     * 资源是否可用由宿主先经 [GuideRepository] 判定，本件不读资源。
     */
    fun enterAutomatically(): Boolean {
        if (!shouldAutoShow()) return false
        persist(GuideLifecycle.Showing)
        return true
    }

    /**
     * 主动进入展示（重看 / 帮助入口）：终态也允许进入。
     *
     * @return 进入前的生命周期，会话关闭时交 [closeManually] 还原，不把终态洗成 NotShown。
     */
    fun enterManually(): GuideLifecycle {
        val prior = record().lifecycle
        persist(GuideLifecycle.Showing)
        return prior
    }

    /** 用户跳过：落 Skipped，后续不再自动出现。 */
    fun skip() = persist(GuideLifecycle.Skipped)

    /** 用户走完引导：落 Completed，后续不再自动出现。 */
    fun complete() = persist(GuideLifecycle.Completed)

    /**
     * 手动重看会话关闭：回落到进入前的终态；进入前是 NotShown / Showing 则保持 NotShown。
     *
     * 为什么不记回 Showing：重看结束后没有「正在引导」这回事，留 Showing 会让杀进程恢复
     * 重复弹引导，回落 NotShown 最稳。
     */
    fun closeManually(prior: GuideLifecycle) {
        val restored = if (prior == GuideLifecycle.Skipped || prior == GuideLifecycle.Completed) {
            prior
        } else {
            GuideLifecycle.NotShown
        }
        persist(restored)
    }

    /** 复位：清空持久化回到 NotShown（重装等价）。清失败不阻断本次内存态。 */
    fun reset() {
        try {
            store.clear()
        } catch (t: Throwable) {
            // 清失败不抛：内存记录已是 NotShown；下次启动再兜底一次。
        }
    }

    /** 写一条新记录：生命周期落位，打开计数自增；写失败不抛到状态机。 */
    private fun persist(lifecycle: GuideLifecycle) {
        val current = record()
        val next = current.copy(lifecycle = lifecycle, openCount = current.openCount + 1)
        val raw = serialize(next)
        try {
            store.saveRaw(raw)
        } catch (t: Throwable) {
            // 写失败不抛：本次会话内存态仍有效，持久化回落交下次启动兜底。
        }
    }

    // ── 序列化 / 反序列化：坏值一律回落 NotShown ──

    private fun serialize(record: GuideRecord): String {
        // 手写最简 JSON，不引额外序列化库；字段名固定，解析层同口径回落。
        val lifecycle = record.lifecycle.name
        return "{\"$KEY_LIFECYCLE\":\"$lifecycle\",\"$KEY_OPEN_COUNT\":${record.openCount}}"
    }

    private fun deserialize(raw: String?): GuideRecord {
        if (raw.isNullOrBlank()) return GuideRecord(GuideLifecycle.NotShown)

        val root = try {
            JsonParser.parseString(raw)
        } catch (t: Throwable) {
            return GuideRecord(GuideLifecycle.NotShown)
        }
        if (root == null || !root.isJsonObject) return GuideRecord(GuideLifecycle.NotShown)
        val obj = root.asJsonObject

        val lifecycleRaw = obj.get(KEY_LIFECYCLE)?.takeIf { it.isJsonPrimitive }?.asString
        val count = obj.get(KEY_OPEN_COUNT)?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
        return GuideRecord(GuideLifecycle.fromRaw(lifecycleRaw), count)
    }

    private companion object {
        const val KEY_LIFECYCLE = "lifecycle"
        const val KEY_OPEN_COUNT = "openCount"
    }
}
