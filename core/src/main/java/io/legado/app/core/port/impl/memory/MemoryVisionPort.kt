package io.legado.app.core.port.impl.memory

import io.legado.app.core.port.GeoPoint
import io.legado.app.core.port.VisionOutcome
import io.legado.app.core.port.VisionPort
import io.legado.app.core.port.VisionQuery

/**
 * 通视查询端口的内存实现（memory 档）：按目标点登记 canned 通视结论，带容量上限与最旧淘汰。
 *
 * 与端口文件内既有 [io.legado.app.core.port.FakeVisionPort] 的分工：既有件是不可变静态查表，
 * 无容量、不可清空；本件是可增可清的登记表，受 [MemoryCapacity] 收口上限、FIFO 淘汰最旧。
 * 坐标合法性校验归 guard 档，本件把目标点原样当键。
 *
 * 边界口径：纯内存 [HashMap]，不算地形剖面、不碰文件 IO / 系统时钟；未登记目标点落
 * [VisionOutcome.Unknown]，不返回 `null`、不抛异常。键为 [GeoPoint] 数据类，equals / hashCode
 * 按经纬度与高程取值。
 *
 * @param capacity 登记目标点上限；<1 由 [MemoryCapacity] 钳为 1。
 */
class MemoryVisionPort(
    private val capacity: Int = DEFAULT_CAPACITY,
) : VisionPort {

    /** 目标点 → 预置通视结论。 */
    private val outcomeByTarget = HashMap<GeoPoint, VisionOutcome>()

    /** 容量闸：登记次序与淘汰裁决。 */
    private val tracker = MemoryCapacity<GeoPoint>(capacity)

    /**
     * 发起一次通视查询：按目标点查表；命中回预置分型，未登记落数据未知分型。
     */
    override fun lineOfSight(query: VisionQuery): VisionOutcome =
        outcomeByTarget[query.target] ?: VisionOutcome.Unknown(
            reason = "memory: 无目标点（${query.target.lat}, ${query.target.lng}）的预置通视结论",
        )

    /**
     * 登记一条目标点 → 通视结论；重复登记刷新为最新。
     *
     * 越过容量上限时淘汰最旧目标点及其结论。
     *
     * @return 本次被淘汰的目标点；未淘汰返回 `null`。
     */
    fun register(target: GeoPoint, outcome: VisionOutcome): GeoPoint? {
        outcomeByTarget[target] = outcome
        val evicted = tracker.insert(target)
        if (evicted != null && evicted != target) {
            outcomeByTarget.remove(evicted)
        }
        return evicted
    }

    /** 当前登记目标点数。 */
    fun size(): Int = outcomeByTarget.size

    /** 清空登记表与容量次序；清空后所有查询落数据未知分型。 */
    fun clear() {
        outcomeByTarget.clear()
        tracker.clear()
    }

    private companion object {
        /** 默认登记上限：内存档占位用，超出由调用方显式传容量。 */
        const val DEFAULT_CAPACITY: Int = 16
    }
}
