package io.legado.app.core.port

/**
 * 通视查询端口（副作用端口，实现可换）。
 *
 * 为什么需要它：侧翼包抄判定先要回答「我军观察点能不能看见敌方位置」，而视线是否被山脊、
 * 高地、城镇遮蔽要采地形高程剖面；高程采样依赖地图瓦片 / DEM 数据，不可纯。功能编排一旦直调
 * 地形查询栈，纯 JVM 单测无法模拟「地形数据缺失 / 被高地遮断」两类边界。本端口把「观察点 →
 * 目标点沿视线做一次通视判定」抽象出去：生产实现接地形剖面数据，测试实现落 canned 结果表。
 *
 * 谁消费它：core 内侧翼 / 伏击等需要通视结论的判定契约；消费方按 [VisionOutcome] 分型走
 * 可见 / 遮蔽 / 未知三态，不感知地形采样来源与平台地图 SDK。
 *
 * 边界：只做单次视线通视查询，不做路径规划、不做多方观察点合围视野叠加；缺数据以
 * [VisionOutcome.Unknown] 分型收口，不抛异常穿透、不返回 `null`。零平台包依赖
 * （不引用任何平台 / ui 包）。
 */
interface VisionPort {

    /**
     * 发起一次通视查询；返回 [VisionOutcome]，遮蔽原因 / 缺数据原因落在分型里。
     *
     * @param query 观察点、目标点与地形快照的不可变组合
     */
    fun lineOfSight(query: VisionQuery): VisionOutcome
}

/**
 * 地理坐标点（领域类型，不携带平台位置句柄）。
 *
 * @param lat 纬度（十进制度）
 * @param lng 经度（十进制度）
 * @param elevationM 高程（米，基准面由上层统一约定）；缺高程传 `null`，由端口落
 *   [VisionOutcome.Unknown]，不按零高程兜底
 */
data class GeoPoint(
    val lat: Double,
    val lng: Double,
    val elevationM: Double?,
)

/** 视线沿线可遮蔽目标的地形障碍点（山脊 / 高地 / 筑垒点等的纯数据描述）。 */
data class BarrierPoint(
    val lat: Double,
    val lng: Double,
    /** 障碍点高程（米）；供视线剖面比对回源核对。 */
    val elevationM: Double,
)

/**
 * 地形快照：不可变纯数据；查询实现只读它做剖面比对，不就地改字段。
 *
 * @param barriers 视线沿线已知可遮蔽目标的障碍点；空表 = 沿线无已知遮蔽体
 * @param available 快照是否有效；`false` = 地形数据缺失 / 过期未采，端口必须据此落
 *   [VisionOutcome.Unknown]，不得拿空障碍表冒充无遮蔽
 */
data class TerrainSnapshot(
    val barriers: List<BarrierPoint>,
    val available: Boolean,
)

/**
 * 一次通视查询的输入组合：观察点、目标点、地形快照三选一不可缺。
 *
 * @param observer 我军观察点位置
 * @param target 敌方目标位置
 * @param snapshot 查询所依据的地形快照
 */
data class VisionQuery(
    val observer: GeoPoint,
    val target: GeoPoint,
    val snapshot: TerrainSnapshot,
)

/** 通视结果封闭分型：可见 / 被遮蔽 / 数据未知三态，禁 `null` 兜底。 */
sealed interface VisionOutcome {

    /**
     * 可见：两点沿视线无高于基线的遮蔽体。
     *
     * @param distanceKm 观察点到目标点的平面距离（公里，近似口径）；回源核对用，不参与二次几何
     */
    data class Visible(val distanceKm: Double) : VisionOutcome

    /**
     * 被遮蔽：视线沿线存在遮蔽体，目标点不可见。
     *
     * @param reason 遮蔽理由（中文短句，可直接展示）
     * @param blocker 定位到的具体障碍点；实现层未能定位时为 `null`，理由仍落在 [reason]
     */
    data class Occluded(val reason: String, val blocker: BarrierPoint?) : VisionOutcome

    /**
     * 数据未知：高程缺失、地形快照失效或采样失败；上层必须走待补数据 / 绕路分支，
     * 不得把本态解释为「可见」或「被遮蔽」。
     */
    data class Unknown(val reason: String) : VisionOutcome
}

/**
 * 内存假实现：按目标点登记 canned 通视结果，未登记的目标落 [VisionOutcome.Unknown]。
 *
 * 为什么按目标点查表而不是挂 lambda 处理器：测试用例只需要「某目标给什么通视结论」，
 * 查表语义最直白，断言时一眼看出装配了哪条结果；动态剖面处理器留待接线层生产实现。
 */
class FakeVisionPort(
    private val canned: Map<GeoPoint, VisionOutcome> = emptyMap(),
) : VisionPort {

    override fun lineOfSight(query: VisionQuery): VisionOutcome =
        canned[query.target] ?: VisionOutcome.Unknown(
            reason = "fake: 无该目标点的 canned 通视结果",
        )
}
