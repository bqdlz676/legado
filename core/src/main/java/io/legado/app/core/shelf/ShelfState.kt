package io.legado.app.core.shelf

/**
 * 书架生命周期态（七态，对齐老书架 `ShelfState` 枚举）。
 *
 * 回源 `app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfBookUi.kt:27-48`：
 * CONTENT / INIT_LOADING / REFRESHING / EMPTY / ERROR / DISABLED / OFFLINE。
 *
 * 为什么 core 独立枚举、不反向 import ui 包：core 纯度闸禁 `io.legado.app.ui.*` 依赖
 * （`data_scripts/check-core-purity.py:31`）；枚举名与老件逐一对齐，接入层做一次映射即可。
 */
enum class ShelfLifecycle {
    /** 书架有内容。 */
    CONTENT,

    /** 首帧加载中（骨架槽位归视觉层，内核只记态）。 */
    INIT_LOADING,

    /** 下拉 / 后台刷新中（保留已有内容）。 */
    REFRESHING,

    /** 书架为空；必须带引导入口，不许空白态。 */
    EMPTY,

    /** 读取失败，可重试。 */
    ERROR,

    /** 被禁用 / 权限缺失等不可用态。 */
    DISABLED,

    /** 离线：仅展示本地缓存。 */
    OFFLINE,
}

/**
 * 滚动锚点：首项索引 + 该项内偏移。
 *
 * 偏移量是抽象数值（视觉层负责 dp / px 换算）；内核只做索引越界裁剪与按 id 重映射，
 * 不持有任何滚动组件状态。回源老书架回顶信号 `InkShelfFragment.kt:73-74`、
 * 列表状态 `BookshelfScreen.kt:210`。
 */
data class ShelfAnchor(
    val index: Int,
    val offset: Int,
)

/**
 * 空态 / 降级引导入口键：空书架不许空白屏，必须挂一条可回动作的引导。
 *
 * 回源 `BookshelfScreen.kt:685-732`（空书架「案上无书 + 导入入口」）与
 * `InkShelfFragment.kt:181`（空列表落 EMPTY 态）；内核只记引导类型，引导文案与按钮归视觉层。
 */
enum class ShelfGuidance {
    /** 无引导（常态内容 / 加载态）。 */
    NONE,

    /** 引导导入本地书卷（txt / epub）。 */
    IMPORT_LOCAL,

    /** 引导去书源发现新书。 */
    DISCOVER_SOURCE,
}

/**
 * 书架状态快照（不可变）：当前分组、排序键、滚动锚点、选中集合、有效书籍列表。
 *
 * 口径（对齐 `core/src/main/java/io/legado/app/core/host/ReadingHost.kt:20-27`）：
 * 视觉侧只读本快照来呈现，不得就地改状态；一切迁移只走 [ShelfReducer] 纯函数。
 *
 * @param lifecycle 生命周期态；空列表必为 [ShelfLifecycle.EMPTY]，由迁移器保证，不允许 null 空白态
 * @param orderKey 当前排序键
 * @param groupMode 当前分组模式
 * @param anchor 滚动锚点；空书架 / 首帧为 null，非空集合下迁移器负责夹界
 * @param selectedIds 多选选中集合（单击打开不进此集合）
 * @param books 有效书籍列表（已按 [orderKey] 排好序）
 * @param guidance 空态 / 降级引导入口键；非空态为 [ShelfGuidance.NONE]
 */
data class ShelfState(
    val lifecycle: ShelfLifecycle,
    val orderKey: ShelfOrderKey,
    val groupMode: ShelfGroupMode,
    val anchor: ShelfAnchor?,
    val selectedIds: Set<String>,
    val books: List<ShelfBookEntry>,
    val guidance: ShelfGuidance,
) {
    companion object {

        /** 首帧加载态：无书、无锚点、无选中；引导位随数据回流再定。 */
        fun initial(): ShelfState = ShelfState(
            lifecycle = ShelfLifecycle.INIT_LOADING,
            orderKey = ShelfOrderKey.LAST_READ,
            groupMode = ShelfGroupMode.NONE,
            anchor = null,
            selectedIds = emptySet(),
            books = emptyList(),
            guidance = ShelfGuidance.NONE,
        )

        /**
         * 空书架降级：带导入引导，绝不返回 null / 空白态。
         *
         * 为什么保留既有排序 / 分组偏好：用户切过的排序与分组在空态下不丢，补书后
         * [ShelfReducer] 回流时沿用，不复位成默认值。
         */
        fun emptyGuided(
            orderKey: ShelfOrderKey,
            groupMode: ShelfGroupMode,
        ): ShelfState = ShelfState(
            lifecycle = ShelfLifecycle.EMPTY,
            orderKey = orderKey,
            groupMode = groupMode,
            anchor = null,
            selectedIds = emptySet(),
            books = emptyList(),
            guidance = ShelfGuidance.IMPORT_LOCAL,
        )
    }
}
