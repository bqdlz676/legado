package io.legado.app.core.host.permplan.state

import io.legado.app.core.host.permplan.ask.PermKind

/**
 * 审计快照：各类当前态、最近一次申请时刻、设置页引导次数。不可变，外部只读。
 *
 * @property states 各类当前态；未登记的类由接线层按未问处理。
 * @property lastAskedMs 各类最近一次申请时刻（毫秒），时刻由入参注入，不读系统钟。
 * @property settingsGuideCount 各类被引导去设置页的次数；未登记为 0。
 */
data class PermAudit(
    val states: Map<PermKind, PermState>,
    val lastAskedMs: Map<PermKind, Long>,
    val settingsGuideCount: Map<PermKind, Int>,
) {

    companion object {
        /** 空基线：三张表全空，计数口径为 0。 */
        val Empty: PermAudit = PermAudit(emptyMap(), emptyMap(), emptyMap())
    }
}

/**
 * 审计记录器：逐条收口申请 / 状态变更 / 设置页引导事件，[snapshot] 出不可变快照。
 *
 * 为什么记录器与快照分开：事件可反复记，快照每次新出一份；外部拿不到可变内部表，
 * 避免展示层顺手改了计数。
 */
class PermAuditRecorder {

    private val states = LinkedHashMap<PermKind, PermState>()
    private val lastAskedMs = LinkedHashMap<PermKind, Long>()
    private val settingsGuideCount = LinkedHashMap<PermKind, Int>()

    /** 记录某类当前态。 */
    fun noteState(kind: PermKind, state: PermState) {
        states[kind] = state
    }

    /** 记录一次申请时刻；后记的覆盖先记的。 */
    fun noteAsk(kind: PermKind, atMs: Long) {
        lastAskedMs[kind] = atMs
    }

    /** 累加一次设置页引导；缺省从 0 起算。 */
    fun noteSettingsGuide(kind: PermKind) {
        settingsGuideCount[kind] = (settingsGuideCount[kind] ?: 0) + 1
    }

    /** 出当前快照（深拷贝口径：三张表都复制成新 Map）。 */
    fun snapshot(): PermAudit = PermAudit(
        states = states.toMap(),
        lastAskedMs = lastAskedMs.toMap(),
        settingsGuideCount = settingsGuideCount.toMap(),
    )
}
