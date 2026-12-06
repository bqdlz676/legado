package io.legado.app.core.port.impl.guard

import io.legado.app.core.port.GeoPoint
import io.legado.app.core.port.VisionOutcome
import io.legado.app.core.port.VisionPort
import io.legado.app.core.port.VisionQuery
import kotlin.math.abs

/**
 * 通视查询端口的守卫包装（guard 档）：先做参数收敛校验，再委托下游；调用 / 失败双计数。
 *
 * 为什么需要它：经纬度越界、非有限浮点（NaN / 无穷）、地形快照已失效这类坏输入，若漏到下游
 * 剖面比对才暴露，容易算出假可见 / 假遮蔽；本件在入口统一收口为 [VisionOutcome.Unknown]
 * 封闭分型，不上地形栈、不抛异常。
 *
 * 边界口径：
 * - 校验只收敛不抛异常：坏参数换数据未知分型，绝不 `null` 穿透；
 * - 计数走注入的 [CallCounter]：每次查询计一次调用；参数被收敛、或下游回 Unknown 计一次失败，
 *   Visible / Occluded 计成功；
 * - 本件不改写查询组合、不补高程；纯 JVM，不碰 IO / 时钟 / 随机。
 */
class GuardedVisionPort(
    private val delegate: VisionPort,
    private val counter: CallCounter,
) : VisionPort {

    /**
     * 发起一次通视查询：先校验，非法落 [VisionOutcome.Unknown]；合法转发下游并按结果分型记
     * 成功 / 失败。
     */
    override fun lineOfSight(query: VisionQuery): VisionOutcome {
        counter.recordCall()
        val invalid = validate(query)
        if (invalid != null) {
            counter.recordFailure()
            return VisionOutcome.Unknown(invalid)
        }
        val outcome = delegate.lineOfSight(query)
        if (outcome is VisionOutcome.Unknown) {
            counter.recordFailure()
        }
        return outcome
    }

    /**
     * 参数收敛校验；返回非空说明串即非法。
     *
     * 校验项：观察点 / 目标点坐标非有限、纬度越界 ±90、经度越界 ±180、地形快照标志为不可用。
     * 高程缺失（`elevationM = null`）属端口允许口径，不在本件拒绝。
     */
    private fun validate(query: VisionQuery): String? {
        if (!validPoint(query.observer)) {
            return "守卫收敛：观察点坐标非法（lat ${query.observer.lat}, lng ${query.observer.lng}）"
        }
        if (!validPoint(query.target)) {
            return "守卫收敛：目标点坐标非法（lat ${query.target.lat}, lng ${query.target.lng}）"
        }
        if (!query.snapshot.available) {
            return "守卫收敛：地形快照不可用（缺失 / 过期未采），不得拿空障碍表冒充无遮蔽"
        }
        return null
    }

    /** 坐标有限且落在地球经纬度闭区间内。 */
    private fun validPoint(point: GeoPoint): Boolean =
        point.lat.isFinite() &&
            point.lng.isFinite() &&
            abs(point.lat) <= 90.0 &&
            abs(point.lng) <= 180.0
}
