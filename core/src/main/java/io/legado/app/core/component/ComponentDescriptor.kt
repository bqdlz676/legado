package io.legado.app.core.component

/**
 * 组件类型结构与能力契约（core 纯 JVM 内核 · 只描述结构与能力，不描述外观）。
 *
 * 〔为什么需要本文件〕切片-04 列了气泡 / 半屏 Sheet / 时间轴 / 墨触按钮等组件族，
 * 切片-25 列了 12 类卡片；本文件把每类组件「有哪些槽、覆盖哪些态、能发哪些事件」
 * 收成可机检的静态描述，供装配层 / 宿主校验某个组件类型声称的态与事件是否在契约内。
 *
 * 〔谁消费〕组件装配层在接线时按 [ComponentKind] 取 [ComponentDescriptor] 校验槽位与
 * 事件集合；测试穷举六类描述；视觉渲染层按槽位名取数据，槽位的配色 / 字号 / 贴图不在此登记。
 *
 * 〔边界〕这里只写槽位名、态集合、事件集合三类结构量；颜色、动效曲线、时长、圆角、间距
 * 一律不进本文件（用户已拍板皮肤整层后置，见 docs/拍板-2026-12-01-皮肤后置.md）。
 *
 * 〔组件类型对应口径〕
 * - [BUTTON]：墨触按钮族（切片-04:6 InkButton），所有可点元素的基类能力；
 * - [INPUT]：输入框 / 搜索框族；
 * - [LIST_ITEM]：列表条目族（书架行 / 名物条目行 / 设置行）；
 * - [SHEET_SECTION]：半屏 Sheet 分段族（人物五段 / 字词四段，切片-11）；
 * - [BUBBLE]：气泡族（字 / 词 / 人名 / 地名四变体，切片-04:3）；
 * - [CARD]：卡片族（切片-25 十二类共用基座能力）。
 */
enum class ComponentKind {
    /** 按钮族：标签 + 尾随图标槽。 */
    BUTTON,

    /** 输入族：当前值 + 占位 + 前导图标槽。 */
    INPUT,

    /** 列表条目族：标题 + 副标题 + 元信息 + 前导 + 尾随槽。 */
    LIST_ITEM,

    /** Sheet 分段族：段标题 + 行列表槽。 */
    SHEET_SECTION,

    /** 气泡族：变体标识 + 内容 + 出处槽。 */
    BUBBLE,

    /** 卡片族：标题 + 副标题 + 角标 + 封面引用 + 元信息行槽。 */
    CARD,
}

/**
 * 单类组件的结构与能力描述（纯数据，不可变）。
 *
 * @param kind 组件类型
 * @param slotNames 内容槽位名（顺序即渲染顺序）；只登记名字，不登记槽位外观
 * @param states 该类型可能落入的状态集合（取自 [ComponentState] 七态）
 * @param events 该类型允许发出的事件集合（取自 [ComponentEvent] 封闭集合）
 */
data class ComponentDescriptor(
    val kind: ComponentKind,
    val slotNames: List<String>,
    val states: Set<ComponentState>,
    val events: Set<ComponentEvent>,
) {
    /** 该类型是否声称某个状态（装配层 / 测试回查用）。 */
    fun supportsState(state: ComponentState): Boolean = state in states

    /** 该类型是否允许发出某个事件。 */
    fun supportsEvent(event: ComponentEvent): Boolean = event in events
}

/**
 * 六类组件的静态描述注册表（功能内核唯一来源）。
 *
 * 〔为什么集中在 object〕避免每类组件各自复制一份态 / 事件清单；新增组件类型必须在本对象
 * 补一条描述，装配层与测试都从这里取，不会出现两处口径漂移。
 */
object ComponentDescriptors {

    /** 按钮族：按压瞬时 + 禁用 + 加载三档；不承载空数据 / 离线态。 */
    private val Button = ComponentDescriptor(
        kind = ComponentKind.BUTTON,
        slotNames = listOf("label", "trailing-icon"),
        states = setOf(
            ComponentState.DEFAULT, ComponentState.HOVERED, ComponentState.PRESSED,
            ComponentState.DISABLED, ComponentState.LOADING,
        ),
        events = setOf(
            ComponentEvent.PressDown, ComponentEvent.PressRelease,
            ComponentEvent.Disable, ComponentEvent.Enable,
            ComponentEvent.StartLoading, ComponentEvent.LoadSucceeded,
        ),
    )

    /** 输入族：悬停 / 按压 / 禁用 / 加载 / 空值态；不承载离线态。 */
    private val Input = ComponentDescriptor(
        kind = ComponentKind.INPUT,
        slotNames = listOf("value", "placeholder", "leading-icon"),
        states = setOf(
            ComponentState.DEFAULT, ComponentState.HOVERED, ComponentState.PRESSED,
            ComponentState.DISABLED, ComponentState.LOADING, ComponentState.EMPTY,
        ),
        events = setOf(
            ComponentEvent.EnterHover, ComponentEvent.ExitHover,
            ComponentEvent.PressDown, ComponentEvent.PressRelease,
            ComponentEvent.Disable, ComponentEvent.Enable,
            ComponentEvent.StartLoading, ComponentEvent.LoadSucceeded,
            ComponentEvent.MarkEmpty,
        ),
    )

    /** 列表条目族：悬停 / 按压 / 禁用 / 空态；不承载加载 / 离线（列表级统一承载）。 */
    private val ListItem = ComponentDescriptor(
        kind = ComponentKind.LIST_ITEM,
        slotNames = listOf("title", "subtitle", "meta", "leading", "trailing"),
        states = setOf(
            ComponentState.DEFAULT, ComponentState.HOVERED, ComponentState.PRESSED,
            ComponentState.DISABLED, ComponentState.EMPTY,
        ),
        events = setOf(
            ComponentEvent.EnterHover, ComponentEvent.ExitHover,
            ComponentEvent.PressDown, ComponentEvent.PressRelease,
            ComponentEvent.Disable, ComponentEvent.Enable,
            ComponentEvent.MarkEmpty,
        ),
    )

    /** Sheet 分段族：只承载默认 / 加载 / 空三档；手势事件归宿主 Sheet 壳。 */
    private val SheetSection = ComponentDescriptor(
        kind = ComponentKind.SHEET_SECTION,
        slotNames = listOf("title", "rows"),
        states = setOf(ComponentState.DEFAULT, ComponentState.LOADING, ComponentState.EMPTY),
        events = setOf(
            ComponentEvent.StartLoading, ComponentEvent.LoadSucceeded, ComponentEvent.MarkEmpty,
        ),
    )

    /** 气泡族：默认 / 加载 / 空 / 离线四档；不承载禁用（气泡不可禁用）。 */
    private val Bubble = ComponentDescriptor(
        kind = ComponentKind.BUBBLE,
        slotNames = listOf("variant", "content", "source"),
        states = setOf(ComponentState.DEFAULT, ComponentState.LOADING, ComponentState.EMPTY, ComponentState.OFFLINE),
        events = setOf(
            ComponentEvent.StartLoading, ComponentEvent.LoadSucceeded,
            ComponentEvent.MarkEmpty, ComponentEvent.GoOffline, ComponentEvent.GoOnline,
        ),
    )

    /** 卡片族：七态全量；卡片宿主 reducer 另管选中 / 展开结论（见 CardHostContract）。 */
    private val Card = ComponentDescriptor(
        kind = ComponentKind.CARD,
        slotNames = listOf("title", "subtitle", "badge", "cover-ref", "meta-lines"),
        states = ComponentStateMachine.allStates().toSet(),
        events = setOf(
            ComponentEvent.EnterHover, ComponentEvent.ExitHover,
            ComponentEvent.PressDown, ComponentEvent.PressRelease,
            ComponentEvent.Disable, ComponentEvent.Enable,
            ComponentEvent.StartLoading, ComponentEvent.LoadSucceeded,
            ComponentEvent.MarkEmpty, ComponentEvent.GoOffline, ComponentEvent.GoOnline,
        ),
    )

    /** 六类描述全量列表（注册顺序即类型枚举序）。 */
    val all: List<ComponentDescriptor> = listOf(Button, Input, ListItem, SheetSection, Bubble, Card)

    /** 按类型取描述；未注册类型返回 null（封闭枚举下不会发生，留作防御出口）。 */
    fun forKind(kind: ComponentKind): ComponentDescriptor? =
        all.firstOrNull { it.kind == kind }
}
