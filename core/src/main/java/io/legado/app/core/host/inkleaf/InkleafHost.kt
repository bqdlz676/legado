package io.legado.app.core.host.inkleaf

import io.legado.app.core.host.inkleaf.InkleafEvent
import io.legado.app.core.host.inkleaf.InkleafMark
import io.legado.app.core.host.inkleaf.InkleafStage
import io.legado.app.core.host.inkleaf.InkleafState
import io.legado.app.core.host.inkleaf.InkleafStats
import io.legado.app.core.host.inkleaf.Leaf
import kotlin.math.min

/**
 * 墨叶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，短段跳过 / 同段去重 /
 * 超长截断 / 按序重排规则收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 段落长度 < 40 字不配墨叶，计 skipped。
 * - ② 叶脉密度逐叶取 min(1, 长度/200)，整体钳到 [0, 1]。
 * - ③ 同 paraIndex 重复保留先到者，计 deduped。
 * - ④ 墨叶总数上限 12，超出只保留最长的 12 个，计 trimmed。
 * - ⑤ leaves 按 paraIndex 稳定排序。
 * - ⑥ 四态 Ready / Degraded（有 skipped / deduped / trimmed）/ Empty（无段落）/ Failed。
 */
class InkleafHost {

    private companion object {
        /** 可配墨叶的最低段落字数（判据①）。 */
        const val MIN_LENGTH = 40

        /** 叶脉密度折算除数（判据②）。 */
        const val DENSITY_DIVISOR = 200f

        /** 墨叶总数上限（判据④）。 */
        const val MAX_LEAVES = 12
    }

    /** 当前墨叶快照（不可变，外部只读）。 */
    var state: InkleafState = InkleafState(leaves = emptyList(), veinDensity = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkleafStage = InkleafStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkleafMark = InkleafMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkleafStats = InkleafStats.Empty
        private set

    /** 当前墨叶序列。 */
    private var leaves: List<Leaf> = emptyList()

    /** 降级置位：发生过 skipped / deduped / trimmed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkleafEvent): InkleafState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkleafEvent.DataReady -> onDataReady(event.paras)
            InkleafEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(paras: List<Leaf>): InkleafState {
        if (stage == InkleafStage.Failed) {
            return reject()
        }

        val seen = HashSet<Int>()
        val kept = ArrayList<Leaf>()
        var skippedNow = 0
        var dedupedNow = 0
        for (para in paras) {
            if (para.length < MIN_LENGTH) {
                skippedNow += 1
                continue
            }
            if (!seen.add(para.paraIndex)) {
                dedupedNow += 1
                continue
            }
            kept.add(para)
        }

        var trimmedNow = 0
        if (kept.size > MAX_LEAVES) {
            trimmedNow = kept.size - MAX_LEAVES
            kept.sortWith(compareByDescending<Leaf> { it.length }.thenBy { it.paraIndex })
            leaves = kept.subList(0, MAX_LEAVES).sortedBy { it.paraIndex }
        } else {
            leaves = kept.sortedBy { it.paraIndex }
        }

        if (skippedNow > 0) {
            degraded = true
            stats = stats.copy(skippedCount = stats.skippedCount + skippedNow)
        }
        if (dedupedNow > 0) {
            degraded = true
            stats = stats.copy(dedupedCount = stats.dedupedCount + dedupedNow)
        }
        if (trimmedNow > 0) {
            degraded = true
            stats = stats.copy(trimmedCount = stats.trimmedCount + trimmedNow)
        }

        lastMark = when {
            trimmedNow > 0 -> InkleafMark.TRIMMED
            dedupedNow > 0 -> InkleafMark.DEDUPED
            skippedNow > 0 -> InkleafMark.SKIPPED
            else -> InkleafMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 逐叶密度取均值，空序列回落 0；整体再钳一次 [0, 1]（判据②）。 */
    private fun veinDensityOf(list: List<Leaf>): Float {
        if (list.isEmpty()) {
            return 0f
        }
        var sum = 0f
        for (leaf in list) {
            sum += min(1f, leaf.length.toFloat() / DENSITY_DIVISOR)
        }
        return (sum / list.size.toFloat()).coerceIn(0f, 1f)
    }

    private fun onReset(): InkleafState {
        leaves = emptyList()
        degraded = false
        stage = InkleafStage.Empty
        reason = null
        lastMark = InkleafMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkleafStage.Failed) {
            return
        }
        stage = when {
            leaves.isEmpty() -> InkleafStage.Empty
            degraded -> InkleafStage.Degraded
            else -> InkleafStage.Ready
        }
    }

    private fun reject(): InkleafState {
        lastMark = InkleafMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): InkleafState {
        state = InkleafState(leaves = leaves, veinDensity = veinDensityOf(leaves))
        return state
    }
}
