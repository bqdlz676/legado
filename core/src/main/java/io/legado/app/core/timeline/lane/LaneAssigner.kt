package io.legado.app.core.timeline.lane

/**
 * 泳道贪心分道器（纯计算对象，纯 JVM，可纯 JVM 单测）。
 *
 * 为什么归 core：把一批时间区间按重叠关系分到最少道上，是给定区间表后的封闭图着色问题；
 * 不接线视图、不读时钟、不做动画。区间图按起点升序贪心着色即可得到最优色数（= 同时刻最大
 * 并发重叠数），不需要回溯搜索。
 *
 * 〔确定性口径〕
 * - 排序三级 tie-break：起点 → 终点 → id 字典序（见 [LaneConflict.laneComparator]），
 *   同输入两次调用结果逐字一致。
 * - 选道时同道候选里取「最晚结束仍不冲突」的一道（best-fit，道内空隙最紧）；并列取道号
 *   小者，避免道数相同情况下道归属随入参顺序漂移。
 * - 闭区间相接（前道 end == 本事件 start）不冲突，可落同道。
 */
object LaneAssigner {

    /**
     * 主入口：事件表 → 封闭分配结果。
     *
     * 校验顺序（先结构后内容，命中即返回互斥态）：
     * 1. 空表 → [LaneAssignResult.Empty]；
     * 2. 空 id / 重复 id → [LaneAssignResult.Invalid]，坏 id 去重升序留痕；
     * 3. 通过校验 → 排序、贪心着色、出 [LaneAssignResult.Success]。
     *
     * @param events 事件表；入参不被修改，排序在副本上进行
     */
    fun assign(events: List<LaneEvent>): LaneAssignResult {
        if (events.isEmpty()) {
            return LaneAssignResult.Empty("入参事件表为空，出空道而非崩溃")
        }

        val badIds = collectBadIds(events)
        if (badIds.isNotEmpty()) {
            return LaneAssignResult.Invalid(
                reason = "存在空 id 或重复 id，无法确定性回查，未进入分道",
                badIds = badIds,
            )
        }

        val ordered = events.sortedWith(LaneConflict.laneComparator())

        // 每道记录：道内事件 id 序列 + 该道当前最后事件的归一终点。
        val laneMembers = mutableListOf<MutableList<String>>()
        val laneLastEnd = mutableListOf<Long>()
        val assignment = mutableListOf<LaneSlot>()

        for (event in ordered) {
            val start = event.normalizedStart
            val end = event.normalizedEnd
            val lane = pickLane(laneLastEnd, start)
            if (lane == -1) {
                laneMembers.add(mutableListOf(event.id))
                laneLastEnd.add(end)
                assignment.add(LaneSlot(eventId = event.id, lane = laneMembers.size - 1, startMs = start, endMs = end))
            } else {
                laneMembers[lane].add(event.id)
                laneLastEnd[lane] = end
                assignment.add(LaneSlot(eventId = event.id, lane = lane, startMs = start, endMs = end))
            }
        }

        return LaneAssignResult.Success(
            laneCount = laneMembers.size,
            lanes = laneMembers.map { it.toList() },
            assignment = assignment.toList(),
        )
    }

    /**
     * 挑道：在空闲道（最后终点 ≤ 本事件起点，相接不冲突）里取最晚结束者；并列取道号小者。
     *
     * 为什么 best-fit：优先占用结尾最接近本事件起点的道，把空隙均匀留给后续事件，避免早开
     * 新道；区间图贪心着色下界就是最大并发数，此选法不会多出道。无空闲道返回 -1，由调用方
     * 新开一道。
     */
    private fun pickLane(lastEnds: List<Long>, start: Long): Int {
        var best = -1
        var bestEnd = Long.MIN_VALUE
        for (index in lastEnds.indices) {
            val free = lastEnds[index] <= start
            if (!free) continue
            if (lastEnds[index] > bestEnd || (lastEnds[index] == bestEnd && index < best)) {
                best = index
                bestEnd = lastEnds[index]
            }
        }
        return best
    }

    /**
     * 收集坏 id：空串（去空白后）与重复出现的 id；结果去重、字典序升序。
     *
     * 为什么独立：坏数据清单要可回源展示，集中在一处收集避免校验与出参口径不一致。
     */
    private fun collectBadIds(events: List<LaneEvent>): List<String> {
        val seen = mutableMapOf<String, Int>()
        val bad = mutableSetOf<String>()
        for (event in events) {
            val key = event.id
            if (key.isBlank()) {
                bad.add("<空id>")
                continue
            }
            val count = seen[key] ?: 0
            seen[key] = count + 1
            if (count == 1) bad.add(key)
        }
        return bad.sorted()
    }
}
