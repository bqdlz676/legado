package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.AuthorKeyEmptyRejected
import io.legado.app.core.annotate.AnnotationReorderState.DuplicateAnchor
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.DuplicateAnchorRejected
import io.legado.app.core.annotate.AnnotationReorderState.MAX_COORDINATE
import io.legado.app.core.annotate.AnnotationReorderState.MAX_FLOOR_COUNT
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.OffsetOutOfRangeRejected
import io.legado.app.core.annotate.AnnotationReorderState.OffsetViolation
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.OverLimitRejected
import io.legado.app.core.annotate.AnnotationReorderState.ReorderEvent
import io.legado.app.core.annotate.AnnotationReorderState.ReorderFloor
import io.legado.app.core.annotate.AnnotationReorderState.ReorderedFloor
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.ReversedOffsetRejected
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.AuthorKeyEmptyRejected
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.DuplicateAnchorRejected
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.OffsetOutOfRangeRejected
import io.legado.app.core.annotate.AnnotationReorderState.ReorderState.OverLimitRejected

/**
 * 批注回复楼层按正文位置重排器：稳定排序 + 封闭校验的纯函数内核。
 *
 * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表；状态模型与阈值定义见
 * [AnnotationReorderState]。本件只做楼层按正文偏移定序与序号重排；楼层构树 / 折叠归
 * [AnnotationReplyFolder]，锚点找回 / 坐标平移归 [AnnotationAnchor] 与 [AnchorShiftState]，
 * 导出模板与分卷归 [ExportTemplatePlanner] / [ExportVolumeSplitter]。
 *
 * 〔重排口径〕
 * - 定序：先按正文起点 `start` 升序；同 `start` 按原序号 `originalFloor` 升序兜底保序；稳定排序，
 *   不依赖输入原序或 hash 序。
 * - 新序号自 1 连续；每条回报跨度 `span = end - start`、序号位移 `shift = newFloor - originalFloor`。
 * - 幂等：对一份已重排结果（以其新序号回填为原序号）再喂入本器，输出序列与序号不变。
 * - 拒绝闸次序：空批 → 超上限 → 作者键空 → 偏移倒置 → 偏移越界 → 锚点重复；任一闸不过整批退回，
 *   涉事明细随拒绝态带回。
 */
object AnnotationFloorReorder {

    /**
     * 重排入口：六闸校验 → 确定性稳定定序 → 新序号连续落定 → 回报移动条数与逐条位移。
     *
     * @param floors 待重排楼层列表（顺序任意，入口内按确定性键重排；不就地改动）
     */
    fun reorder(floors: List<ReorderFloor>): ReorderState {
        val events = mutableListOf<ReorderEvent>(ReorderEvent.BatchProvided(floors.size))

        if (floors.isEmpty()) {
            events += ReorderEvent.EmptyBlocked
            return ReorderState.EmptyFloorRejected
        }

        if (floors.size > MAX_FLOOR_COUNT) {
            events += ReorderEvent.OverLimitBlocked(floors.size, MAX_FLOOR_COUNT)
            return OverLimitRejected(
                count = floors.size,
                limit = MAX_FLOOR_COUNT,
                reason = "一批 ${floors.size} 条楼层超过上限 $MAX_FLOOR_COUNT，整批拒绝，交由上层分页收敛",
            )
        }

        val blankAuthor = floors.filter { it.authorKey.isBlank() }.sortedBy { it.originalFloor }
        if (blankAuthor.isNotEmpty()) {
            events += ReorderEvent.AuthorKeyEmptyBlocked(blankAuthor.map { it.originalFloor })
            return AuthorKeyEmptyRejected(
                offendingFloors = blankAuthor.map { it.originalFloor },
                reason = "楼层 ${blankAuthor.joinToString("、") { it.originalFloor.toString() }} 的作者键为空白，无法指认发言者",
            )
        }

        val reversed = floors.filter { it.start > it.end }.sortedBy { it.originalFloor }
        if (reversed.isNotEmpty()) {
            events += ReorderEvent.ReversedOffsetBlocked(reversed.map { it.originalFloor })
            return ReversedOffsetRejected(
                violations = reversed.map { OffsetViolation(it.originalFloor, it.start, it.end) },
                reason = "楼层 ${reversed.joinToString("、") { it.originalFloor.toString() }} 区间倒置：起点 > 止点",
            )
        }

        val outOfRange = floors
            .filter { it.start < 0 || it.end < 0 || it.start > MAX_COORDINATE || it.end > MAX_COORDINATE }
            .sortedBy { it.originalFloor }
        if (outOfRange.isNotEmpty()) {
            events += ReorderEvent.OffsetOutOfRangeBlocked(outOfRange.map { it.originalFloor })
            return OffsetOutOfRangeRejected(
                violations = outOfRange.map { OffsetViolation(it.originalFloor, it.start, it.end) },
                limit = MAX_COORDINATE,
                reason = "楼层 ${outOfRange.joinToString("、") { it.originalFloor.toString() }} 偏移越界：坐标为负或超过上界 $MAX_COORDINATE",
            )
        }

        val duplicates = findDuplicateAnchors(floors)
        if (duplicates.isNotEmpty()) {
            events += ReorderEvent.DuplicateAnchorBlocked(duplicates)
            return DuplicateAnchorRejected(
                duplicates = duplicates,
                reason = "锚点区间 ${duplicates.joinToString("、") { "[${it.start}, ${it.end})" }} 重复，无法按位置区分两条回复",
            )
        }

        val ordered = floors.sortedWith(compareBy({ it.start }, { it.originalFloor }))
        events += floors.map { ReorderEvent.FloorAccepted(it.originalFloor) }

        val entries = ordered.mapIndexed { index, floor ->
            val newFloor = index + 1
            ReorderedFloor(
                newFloor = newFloor,
                originalFloor = floor.originalFloor,
                start = floor.start,
                end = floor.end,
                span = floor.end - floor.start,
                authorKey = floor.authorKey,
                shift = newFloor - floor.originalFloor,
            )
        }
        val movedCount = entries.count { it.shift != 0 }
        events += ReorderEvent.Resolved(entries.size, movedCount)

        return ReorderState.Reordered(entries = entries, movedCount = movedCount, events = events)
    }

    /**
     * 锚点重复归集：同 `(start, end)` 出现 ≥2 次即重复；重复楼层号升序，输出按起点、止点升序，
     * 不依赖 hash 序。
     */
    private fun findDuplicateAnchors(floors: List<ReorderFloor>): List<DuplicateAnchor> {
        val byAnchor = LinkedHashMap<Pair<Int, Int>, MutableList<Int>>()
        for (floor in floors) {
            val key = floor.start to floor.end
            byAnchor.getOrPut(key) { mutableListOf() } += floor.originalFloor
        }
        return byAnchor.entries
            .filter { it.value.size > 1 }
            .map { (key, floorList) -> DuplicateAnchor(key.first, key.second, floorList.sorted()) }
            .sortedWith(compareBy({ it.start }, { it.end }))
    }
}
