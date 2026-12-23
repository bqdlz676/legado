package io.legado.app.core.port.impl.noop

import io.legado.app.core.port.VisionOutcome
import io.legado.app.core.port.VisionPort
import io.legado.app.core.port.VisionQuery

/**
 * 通视查询端口的空实现（noop 档）。
 *
 * 为什么需要它：地形剖面 / DEM 采样尚未接入时，侧翼判定需要一个占位件；本件不读地形数据、
 * 不算距离、不造障碍点，结论收口为数据未知分型，绝不返回 `null`、绝不抛 `NotImplementedError`。
 *
 * 边界口径：恒返回 [VisionOutcome.Unknown]；上层必须把本态解释为「待补数据 / 绕路分支」，
 * 不得当作可见或被遮蔽。纯 JVM，不碰 IO / 时钟 / 随机。
 */
class NoopVisionPort : VisionPort {

    /**
     * 通视收口为数据未知分型；查询原文不改写、不抛异常。
     * 返回值永不为 `null`，reason 为非空说明串。
     */
    override fun lineOfSight(query: VisionQuery): VisionOutcome =
        VisionOutcome.Unknown(
            reason = "noop: 通视端口未接实现，地形数据未知",
        )
}
