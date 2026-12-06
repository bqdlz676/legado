package io.legado.app.core.audiobridge.cue

/**
 * 音效触发规则裁决器（纯 JVM，零平台依赖）。
 *
 * 干什么：对每个候选 [CueEvent] 裁决放行或压制——三类音效各自可停用、各带冷却档位；
 * 同类同锚点重复事件去重；冷却期内同类新事件压制并回剩余毫秒。
 *
 * 〔划界〕冷却判定只用入参 nowMs 与上次放行盖戳的 lastFiredAtMs，不读系统钟、不读
 * 设备音量；时间非法（负）原样拒绝。
 *
 * 〔裁决顺序〕入参校验 → 类别停用 → 同事件去重 → 冷却期判定 → 放行。
 * 为什么去重先于冷却：同一事件重复投递，无论间隔多久都不该放第二遍。
 */
class CueTrigger {

    private val enabled: MutableMap<CueKind, Boolean> = mutableMapOf()
    private val cooldownMs: MutableMap<CueKind, Long> = mutableMapOf()

    // 上次放行状态：去重锚点与盖戳时间；未放行为 null / -1。
    private var lastKind: CueKind? = null
    private var lastRefId: String? = null
    private var lastFiredAtMs: Long = -1L

    init {
        // 为什么：默认全部启用，冷却取各档默认值；规则缺省时也有确定口径。
        CueKind.entries.forEach { kind ->
            enabled[kind] = true
            cooldownMs[kind] = DEFAULT_COOLDOWN.getValue(kind)
        }
    }

    /**
     * 配置某类音效：启用开关与冷却毫秒数。
     * @return true 配置生效；false 冷却毫秒为负，配置被拒且原档保留。
     */
    fun configure(kind: CueKind, enabledFlag: Boolean, cooldownMs: Long): Boolean {
        if (cooldownMs < 0) return false // 为什么：负冷却无物理意义，拒绝并保留旧档，不静默改档。
        enabled[kind] = enabledFlag
        this.cooldownMs[kind] = cooldownMs
        return true
    }

    /** 某类当前是否启用；供接线层渲染开关状态。 */
    fun isEnabled(kind: CueKind): Boolean = enabled[kind] == true

    /** 某类当前冷却档位（毫秒）。 */
    fun currentCooldown(kind: CueKind): Long = cooldownMs.getValue(kind)

    /**
     * 裁决候选事件。
     * @param nowMs 调用方传入的毫秒时间戳；本件不读系统钟。
     */
    fun evaluate(event: CueEvent, nowMs: Long): CueVerdict {
        if (event.refId.isBlank()) {
            return CueVerdict.Rejected("事件锚点 refId 为空：kind=${event.kind}")
        }
        if (event.atMs < 0) {
            return CueVerdict.Rejected("事件时间戳不能为负：atMs=${event.atMs}")
        }
        if (nowMs < 0) {
            return CueVerdict.Rejected("裁决时间戳不能为负：nowMs=$nowMs")
        }

        if (enabled[event.kind] == false) {
            return CueVerdict.Disabled(event, "类别 ${event.kind} 已停用")
        }

        // 同事件去重：同类同锚点上次已放行，重复候选直接压制，不更新放行状态。
        if (lastKind == event.kind && lastRefId == event.refId) {
            return CueVerdict.SuppressedDedup(
                event,
                "同类同锚点事件已放行过：refId=${event.refId}",
            )
        }

        val cd = cooldownMs.getValue(event.kind)
        // 冷却判定：只比较入参 nowMs 与上次放行盖戳时间；跨类别不共享冷却。
        if (lastKind == event.kind && lastFiredAtMs >= 0) {
            val elapsed = nowMs - lastFiredAtMs
            if (elapsed < cd) {
                return CueVerdict.SuppressedCooldown(
                    event,
                    remainingMs = cd - elapsed,
                    reason = "同类音效冷却中：剩余 ${cd - elapsed}ms",
                )
            }
        }

        lastKind = event.kind
        lastRefId = event.refId
        lastFiredAtMs = nowMs
        return CueVerdict.Fired(event, nowMs)
    }

    private companion object {
        /** 默认冷却档位：翻页最短、章节切换居中、达标最长；可被 configure 覆盖。 */
        val DEFAULT_COOLDOWN: Map<CueKind, Long> = mapOf(
            CueKind.PAGE_FLIP to 300L,
            CueKind.CHAPTER_CHANGE to 500L,
            CueKind.GOAL_MET to 1000L,
        )
    }
}
