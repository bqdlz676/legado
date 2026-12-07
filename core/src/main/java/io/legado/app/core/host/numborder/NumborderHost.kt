package io.legado.app.core.host.numborder

/**
 * 编号排序边界宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 换算口径：
 * - 编号与排序键均须非负；任一为负进 Failed 态，不登记入册。
 * - 在册列表按键升序维护，同键按编号升序；插入位置取首个更大键的下标。
 * - 同键分组内若在册编号大于新编号，说明次序倒挂，标记需重排并把插入位置提到
 *   该组首位；同键但次序保持记 TIE。
 */
class NumborderHost {

    private val recorder = NumborderStatsRecorder()

    private val entries = mutableListOf<BorderEntry>()
    private var initialized = false
    private var last: BorderState = BorderState(0, 0, 0, 0, false, 0, 0, 0, "")
    private var lastMark: BorderMark = BorderMark.OK

    /** 投递一个排序事件，返回边界只读快照。 */
    fun accept(event: BorderEvent): BorderState = when (event) {
        is BorderEvent.Place -> place(event.number, event.key, event.nowMs)
        is BorderEvent.Reset -> onReset()
    }

    /** 登记一个新编号，给出比较结果、重排标记与建议插入位置。 */
    fun place(number: Int, key: Int, nowMs: Long): BorderState {
        recorder.recordPlace(nowMs)
        if (number < MIN_VALUE || key < MIN_VALUE) {
            recorder.recordInvalid()
            initialized = true
            lastMark = BorderMark.INVALID
            last = BorderState(
                number = number,
                key = key,
                insertIndex = 0,
                relationCode = 0,
                needReorder = false,
                neighborNumber = 0,
                neighborKey = 0,
                existingCount = entries.size,
                reason = "number or key invalid",
            )
            return last
        }
        val existing = entries.size
        var firstGreater = existing
        for (i in entries.indices) {
            if (entries[i].key > key) {
                firstGreater = i
                break
            }
        }
        var equalStart = -1
        for (i in entries.indices) {
            if (entries[i].key == key) {
                equalStart = i
                break
            }
        }
        var insertIdx = firstGreater
        val relation = when {
            existing == 0 -> RELATION_NONE
            insertIdx == 0 -> RELATION_BEFORE
            entries[insertIdx - 1].key == key -> RELATION_EQUAL
            else -> RELATION_AFTER
        }
        var needReorder = false
        if (equalStart >= 0) {
            var bigger = -1
            var i = equalStart
            while (i < entries.size && entries[i].key == key) {
                if (entries[i].number > number) {
                    bigger = i
                    break
                }
                i++
            }
            if (bigger >= 0) {
                needReorder = true
                insertIdx = bigger
            }
        }
        val predIndex = insertIdx - 1
        val neighborNumber = if (predIndex >= 0) entries[predIndex].number else 0
        val neighborKey = if (predIndex >= 0) entries[predIndex].key else 0
        entries.add(insertIdx, BorderEntry(number, key))
        initialized = true
        lastMark = when {
            needReorder -> BorderMark.REORDER
            equalStart >= 0 -> BorderMark.TIE
            else -> BorderMark.OK
        }
        if (needReorder) {
            recorder.recordReorder()
        } else if (equalStart >= 0) {
            recorder.recordTie()
        }
        last = BorderState(
            number = number,
            key = key,
            insertIndex = insertIdx,
            relationCode = relation,
            needReorder = needReorder,
            neighborNumber = neighborNumber,
            neighborKey = neighborKey,
            existingCount = existing,
            reason = "",
        )
        return last
    }

    /** 当前边界只读快照。 */
    fun state(): BorderState = last

    /** 当前在册条数。 */
    fun registeredCount(): Int = entries.size

    /** 当前宿主显式状态。 */
    fun stage(): BorderStage = when {
        !initialized -> BorderStage.Empty
        lastMark == BorderMark.INVALID -> BorderStage.Failed
        lastMark == BorderMark.REORDER -> BorderStage.Degraded
        else -> BorderStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): NumborderStats = recorder.snapshot()

    private fun onReset(): BorderState {
        entries.clear()
        initialized = false
        lastMark = BorderMark.OK
        last = BorderState(0, 0, 0, 0, false, 0, 0, 0, "")
        return last
    }

    private companion object {
        const val MIN_VALUE: Int = 0
        const val RELATION_BEFORE: Int = -1
        const val RELATION_EQUAL: Int = 0
        const val RELATION_AFTER: Int = 1
        const val RELATION_NONE: Int = 0
    }
}
