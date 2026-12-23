package io.legado.app.ui.skin.spec

/**
 * 装帧规格展览 · 纯 JVM 视图模型数据（不持 Android / Compose 类型，可直接单测）。
 *
 * 口径边界：面板只做只读展览，参数值全部回读 core Host 快照；本包不重复实现 core 的
 * 尺寸 / 比率 / 角度 / 间距 / 顶点数度量规则，也不替换既有皮肤渲染口径。
 */

/** 规格族：把 core 装饰几何 Host 按装帧工艺分组。 */
enum class SpecFamily(
    /** 族稳定 id，供搜索 / 分组 / 对账。 */
    val id: String,
    /** 族中文名。 */
    val label: String,
) {
    /** 回纹边饰：边宽 / 单元边长 / 线宽 / 单元间隙。 */
    MEANDER("meander", "回纹边饰"),

    /** 烫银边线：版心宽 / 线距 / 转折点 / 排线条数。 */
    SILVER("silver", "烫银边线"),

    /** 装订针缝：帖厚 / 张力 / 缝隙 / 针距 / 针孔数。 */
    BIND("bind", "装订针缝"),

    /** 拱架构造：拱顶石数 / 嵌紧度 / 滑轮绳数 / 轮径。 */
    CONSTRUCTION("construction", "拱架构造"),

    /** 托架倾角：进深 / 书高 / 倾角 / 倾倒判定。 */
    BRACKET("bracket", "托架倾角"),
}

/** 单个规格展示行：参数名 + 取值（取值来自 core 快照，不在面板侧二次折算）。 */
data class SpecRow(
    /** 参数名，如「线宽」「针距」「顶点数」。 */
    val label: String,
    /** 取值（字符串口径，整数 / 布尔 / 比率归一后上屏）。 */
    val value: String,
)

/**
 * 单个 core Host 的装帧规格快照条目。
 *
 * @property key 条目稳定 id，搜索与对账用。
 * @property label 条目中文名。
 * @property familyId 归属 [SpecFamily.id]。
 * @property hostName 对应 core Host 类名，供空态 / 日志对账。
 * @property rows 规格参数行。
 * @property stage core 显式状态名（就绪 / 降级 / 空态 / 失败）。
 * @property reason 空态 / 失败携带的可读原因；常规态为 null。
 * @property probes 本桥已被调用次数（断言桥确实经 bridge 调到 core）。
 */
data class SpecEntry(
    val key: String,
    val label: String,
    val familyId: String,
    val hostName: String,
    val rows: List<SpecRow>,
    val stage: String,
    val reason: String?,
    val probes: Int,
)
