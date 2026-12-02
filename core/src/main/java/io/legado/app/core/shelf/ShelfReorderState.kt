package io.legado.app.core.shelf

/**
 * 书架分组内条目重排定位快照：稳定标识 + 所属组键 + 组内下标。
 *
 * 与 [ShelfBookEntry] 的分工：本件只服务「用户手动拖拽重排」裁决，不携带书名 / 进度等
 * 展示字段；id 口径同 [ShelfBookEntry.id]（bookUrl 优先），组键口径同 [ShelfOrderPolicy.group]
 * 产出的分组名。条目不可变，重排后由机器返回新副本，不在本对象上就地改下标。
 *
 * @param id 条目稳定标识；全书架内唯一，重复 id 在机器入口即拒收
 * @param groupKey 条目当前所属分组键；无分组平铺时取 [ShelfOrderPolicy.GROUP_NONE]
 * @param groupIndex 条目在所属组内的下标；组内顺序变化后由机器重算回填
 */
data class ShelfReorderItem(
    val id: String,
    val groupKey: String,
    val groupIndex: Int,
)

/**
 * 拖拽重排拒绝原因码封闭集合：合法边界输入被挡回，记忆仍可信；细节文案进 [ShelfReorderState.Rejected.detail]。
 *
 * 为什么用枚举码而不是自由文案：拒绝分支要被接入层逐字对账 / 埋点 / 单测断言，文案可改，
 * 原因码必须稳定；码本身不散落魔法字符串。
 */
enum class ShelfReorderRejectReason {

    /** 拖拽条目不在当前分组书目内；显式拒收，不静默忽略也不新建条目占位。 */
    UNKNOWN_ITEM,

    /** 输入书目含重复 id；同一份书目无法唯一定位条目，整批拒收待上层归一。 */
    DUPLICATE_ID,

    /** 条目原组与目标组不一致且未授权跨组移动；机器只裁决显式授权后的跨组。 */
    CROSS_GROUP_UNAUTHORIZED,

    /** 跨组移动未显式携带目标组键；组键空白 / 缺失拒收，不许回退猜目标组。 */
    MISSING_TARGET_GROUP_KEY,
}

/**
 * 拖拽重排事件封闭集合；机器只认本集合，视觉 / 接入层不得就地改顺序。
 *
 * 事件命名对齐既有 [ShelfAction] 体例（`core/.../shelf/ShelfReducer.kt:9-39`）：事件携带必要
 * 参数，不持有平台类型；组键为可空字符串，组内拖拽传 null，跨组拖拽必须显式带目标组键。
 */
sealed interface ShelfReorderEvent {

    /**
     * 拖拽一条目到目标下标（可附目标组键）。
     *
     * @param itemId 被拖拽条目稳定标识；空白 / 未知由机器落 [ShelfReorderState.Rejected]
     * @param targetGroupKey 目标分组键；null 表示留在原组，非空且与原组不同为跨组移动
     * @param targetIndex 拟落位的组内下标；越界由机器钳制到 [0, size-1] 并回报，不静默交换
     */
    data class DragItem(
        val itemId: String,
        val targetGroupKey: String?,
        val targetIndex: Int,
    ) : ShelfReorderEvent
}

/**
 * 拖拽重排裁决结果封闭集合（不可变快照）；一切迁移只走 [ShelfReorderMachine.reorder]。
 *
 * 〔分工〕本件只管「分组内条目拖拽到目标下标的重排裁决、原位与目标越界钳制、跨组移动鉴权」；
 * 策略排序归 [ShelfOrderPolicy.sort]（按时间 / 书名 / 作者等键自动排序），分组折叠归
 * [ShelfGroupFoldState]，批量改组分归 [ShelfBatchMachine]，互不引用私有符号。
 *
 * 〔边界口径〕条目不存在、重复 id、跨组未授权、缺目标组键均显式成态并带原因；不返回 null、
 * 不造空白壳、不静默降级。越界钳制必须同时回报请求下标与钳制后下标，禁静默交换。
 */
sealed interface ShelfReorderState {

    /**
     * 已重排：条目落入目标下标，携带重排后目标组的新序列。
     *
     * 新序列内其余条目相对输入保持原相对顺序；下标已按新序列重算。输入列表本身不被改写。
     *
     * @param sequence 重排后目标组条目快照（含被移动条目，下标已回填）
     */
    data class Reordered(val sequence: List<ShelfReorderItem>) : ShelfReorderState

    /**
     * 原位：拖拽目标下标即条目当前下标，组内顺序不变。
     *
     * @param index 条目当前组内下标（不变）
     */
    data class KeptInPlace(val index: Int) : ShelfReorderState

    /**
     * 越界钳制：请求下标超出 [0, size-1]，钳制后落位；同时回报请求下标与钳制后下标。
     *
     * 为什么钳制态独立成分支：越界手势必须被接入层 / 埋点感知，不能压成普通 [Reordered]
     * 静默交换；序列仍为钳制落位后的新序列，供视觉层直接回放。
     *
     * @param requestedIndex 手势原始请求下标（未钳制）
     * @param clampedIndex 钳制后实际落位下标，必在 [0, size-1] 内
     * @param sequence 钳制落位后目标组条目快照
     */
    data class Clamped(
        val requestedIndex: Int,
        val clampedIndex: Int,
        val sequence: List<ShelfReorderItem>,
    ) : ShelfReorderState

    /**
     * 显式拒绝：条目不存在 / 重复 id / 跨组未授权 / 缺目标组键；不静默忽略、不回退默认态。
     *
     * @param reason 拒绝原因码
     * @param detail 人类可读的拒收细节，点名条目 id / 组键 / 下标，供提示与单测逐字断言
     */
    data class Rejected(
        val reason: ShelfReorderRejectReason,
        val detail: String,
    ) : ShelfReorderState
}

/**
 * 重排裁决阈值与哨兵集中定义；禁在机器体内散落魔法数。
 *
 * 〔W21 兜底〕规格 `docs/落文-规格切片/切片-10-书架页.md`（22 行）全文为竖排卡片排布与
 * 已读 / 未读进度口径，未给拖拽重排阈值；`docs/落文-规格切片/切片-25-卡片设计规格.md` 与
 * `docs/落文-规矩总纲.md` 亦无拖拽下标 / 手势阈值条目。钳制区间 [0, size-1] 是列表结构
 * 边界（非可调阈值），由组内条目数直接派生；下列哨兵值为定位失败的统一标记。规格补
 * 拖拽阈值口径后以规格为准并回填本件锚行。
 */
object ShelfReorderThreshold {

    /** 未命中下标哨兵：条目查找失败统一取此值，禁散落裸 -1。 */
    const val INDEX_NOT_FOUND: Int = -1
}
