package io.legado.app.core.host.shelfdivider

/**
 * 书架隔板纯数据模型：书架分组之间的木质隔板，按组数与跨度算厚度与倒角。
 * 为什么这样做：归一状态与事件收口在本包，Host 只做纯函数迁移，不持有 UI / 平台类型；
 * 适用条件：三包互不 import，本包独立声明事件、角色标记与阶段枚举，不引用其他 host 包。
 */

/**
 * 隔板规格（不可变快照，外部只读）。
 *
 * @property afterIndex 隔板所在分组的 0 基索引；合法区间 [0, 组数-1]。
 * @property thicknessDp 隔板厚度（dp），已钳到 [2, 12]；折叠态展示厚度乘 0.5。
 */
data class DividerSpec(
    val afterIndex: Int,
    val thicknessDp: Float,
)

/**
 * 隔板状态快照。
 *
 * @property specs 当前隔板列表；折叠态厚度已按 0.5 折算。
 * @property collapsed 是否折叠；折叠态隔板减薄，让出书架纵向空间。
 */
data class DividerState(
    val specs: List<DividerSpec>,
    val collapsed: Boolean,
)

/** 事件封闭集合：书架侧发动作，迁移规则收口在 [ShelfdividerHost]。 */
sealed interface ShelfdividerEvent {
    /** 数据就绪：分组隔板提案列表；≤1 组不放隔板（判据①）。 */
    data class DataReady(val groups: List<DividerSpec>) : ShelfdividerEvent

    /** 切换折叠态；折叠态隔板厚度乘 0.5（判据④）。 */
    data class SetCollapsed(val flag: Boolean) : ShelfdividerEvent

    /** 复位到无分组空态。 */
    data object Reset : ShelfdividerEvent
}

/** 本包内收口标记：常规接受 / 越界丢弃 / 越界钳制 / 折叠减薄 / 重复去重 / 输入被拒。 */
enum class ShelfdividerRole {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** afterIndex 越界被丢弃。 */
    DROPPED,

    /** 厚度越界被钳回。 */
    CLAMPED,

    /** 折叠态隔板减薄。 */
    THINNED,

    /** 同 afterIndex 重复，保留先到者。 */
    DEDUPED,

    /** 非法输入被挡回（groups ≤ 1 / Failed 挡回）。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 dropped / clamped / thinned / deduped）/ Empty（无分组）/ Failed（携带 reason）。 */
enum class ShelfdividerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
