package io.legado.app.ui.main

/**
 * WB110 · 主界面底部导航「每 Tab 各自返回栈」纯 JVM 状态定义。
 *
 * 职责口径（任务书 WB110）：三 Tab 切换时各 Tab 页栈互不影响地保留；重复点当前 Tab
 * 回到该 Tab 栈底并回报回退层数；返回键先退当前 Tab 页栈，退到根页后再切相邻历史 Tab；
 * 超栈深 / 未知槽位 / 空栈回退一律显式拒绝。槽位集合复用同包 WB05 [NavTab]，不另造
 * 第二套三槽枚举（P-11：书架 · 发现 · 设置，docs/落文-规矩总纲.md:332）。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，可在普通 JVM
 * 单测内直接构造与断言；全部集合按 [NavTab.defaultOrder] 固定序排列，结果不依赖 hash 序。
 */

/**
 * 单个 Tab 的页栈快照。
 *
 * @property tab 槽位标识，与 [NavTab] 一一对应
 * @property pages 页标识序列；栈底（索引 0）恒为根页 [BottomNavState.ROOT_PAGE_ID]，
 *   其后为逐级压入的子页标识
 */
data class NavStack(
    val tab: NavTab,
    val pages: List<String>,
)

/**
 * 单个 Tab 的栈深快照，供结果态携带与断言。
 *
 * @property tab 槽位标识
 * @property depth 该 Tab 当前页栈长度（含根页）
 */
data class TabDepth(
    val tab: NavTab,
    val depth: Int,
)

/**
 * 拒绝原因：每条边界分支显式登记，禁静默吞事件、禁 null 兜底、禁空白态降级。
 */
enum class BottomNavRejectReason {

    /** 目标槽位键名无法解析到在册三槽之一（P-11 书架 / 发现 / 设置）。 */
    UNKNOWN_TAB,

    /** 当前 Tab 页栈已达 [BottomNavState.MAX_STACK_DEPTH]，再压子页拒绝。 */
    STACK_OVER_LIMIT,

    /** 当前 Tab 已在根页且无相邻历史 Tab 可回，壳级返回无可退对象。 */
    BACK_STACK_EMPTY,

    /** 子页标识为空白（空串 / 纯空白），不允许入栈。 */
    BLANK_PAGE_ID,
}

/**
 * 底部导航状态机快照：当前槽位 + 三槽各自页栈 + 跨槽返回历史。
 *
 * @property currentTab 当前可见槽位
 * @property stacks 三槽页栈，顺序固定为 [NavTab.defaultOrder]，不随访问序漂移
 * @property history 已离开槽位的跨槽返回历史（不含 [currentTab]），尾部为最近一次
 *   离开的槽位；逐级返回时从尾部弹出
 */
data class BottomNavState(
    val currentTab: NavTab,
    val stacks: List<NavStack>,
    val history: List<NavTab>,
) {

    companion object {

        /**
         * 每 Tab 页栈深度上限（含根页）。
         *
         * 兜底取值：规格（P-11 / 路线-D25）未给 per-Tab 子页栈深度条目；对齐同包 WB05
         * 壳级返回栈口径 `NavShellState.MAX_BACK_STACK_DEPTH = 5`
         * （app/src/main/java/io/legado/app/ui/main/NavShellState.kt:144），同壳级
         * 返回深度量级。口径差异：WB05 超限时淘汰最旧条目，本件超限直接拒绝，不做静默淘汰。
         */
        const val MAX_STACK_DEPTH: Int = 5

        /** 各 Tab 根页固定标识；重复点当前 Tab 回栈底后栈内只保留此条目。 */
        const val ROOT_PAGE_ID: String = "root"

        /** 初始态：书架槽、三槽各持根页、空历史（默认主页口径同 WB05 回落书架）。 */
        val Initial: BottomNavState = BottomNavState(
            currentTab = NavTab.BOOKSHELF,
            stacks = NavTab.defaultOrder.map { NavStack(it, listOf(ROOT_PAGE_ID)) },
            history = emptyList(),
        )
    }

    /** 取指定槽位的页栈；槽位在册必命中，缺失按编程错误处理（不静默造空栈）。 */
    fun stackOf(tab: NavTab): NavStack =
        stacks.first { it.tab == tab }

    /** 取指定槽位当前栈深（含根页）。 */
    fun depthOf(tab: NavTab): Int = stackOf(tab).pages.size

    /** 三槽栈深快照，按 [NavTab.defaultOrder] 固定序返回，供结果态携带与断言。 */
    fun depths(): List<TabDepth> = stacks.map { TabDepth(it.tab, it.pages.size) }
}

/**
 * 底部导航事件：状态机唯一入口。
 *
 * UI / 宿主只发事件、不直接改 [BottomNavState]；归约规则见 [BottomNavMachine]，
 * 纯函数，不碰平台 / 网络 / Compose，不取系统时钟。
 */
sealed interface BottomNavEvent {

    /**
     * 底栏点击切槽（枚举直传）。
     *
     * @param tab 目标槽位，须为在册三槽之一
     */
    data class SelectTab(val tab: NavTab) : BottomNavEvent

    /**
     * 底栏点击切槽（键名解析）：键名由归约器按 [NavTab.byKey] 解析；未知键名
     * 显式拒绝并落 [BottomNavRejectReason.UNKNOWN_TAB]，不静默回落槽位。
     *
     * @param tabKey 目标槽位键名（沿 WB05 byKey 口径）
     */
    data class SelectTabByKey(val tabKey: String?) : BottomNavEvent

    /**
     * 当前槽内打开子页：子页标识压入当前 Tab 页栈尾；栈满 / 空白标识显式拒绝。
     *
     * @param pageId 子页标识（宿主侧路由键，本件只登记不解析）
     */
    data class OpenPage(val pageId: String) : BottomNavEvent

    /** 壳级返回：先退当前 Tab 页栈一层；当前 Tab 在根页时切相邻历史 Tab；皆无可退则拒绝。 */
    object GoBack : BottomNavEvent
}

/**
 * 归约结果（sealed 三族）：接受分「已切换 / 已回栈底」两态，边界落 [Rejected]。
 *
 * 被拒绝的事件不写入快照；拒绝前状态随 [Rejected] 原样保留，便于改输入后直接重试。
 */
sealed class BottomNavResult {

    /**
     * 已切换：一次被接受的槽位 / 页栈导航落地。
     *
     * 覆盖跨槽点击切槽、槽内压子页、槽内退一层、跨槽历史回退四类接受路径；
     * 重复点当前 Tab 回栈底单独落 [ResetToRoot]，不走本态。
     *
     * @property state 归约后的新快照
     * @property currentTab 归约后可见槽位
     * @property depths 三槽栈深快照（固定序）
     */
    data class Navigated(
        val state: BottomNavState,
        val currentTab: NavTab,
        val depths: List<TabDepth>,
    ) : BottomNavResult()

    /**
     * 已回栈底：重复点当前 Tab，该 Tab 页栈被清回根页。
     *
     * @property state 归约后的新快照（其余两槽栈与历史原样保留）
     * @property tab 被回栈底的槽位
     * @property popped 本次回退层数（被弹出的非根页数量）；已在根页时为 0（幂等放行）
     */
    data class ResetToRoot(
        val state: BottomNavState,
        val tab: NavTab,
        val popped: Int,
    ) : BottomNavResult()

    /**
     * 拒绝：事件未通过校验，未写入导航快照。
     *
     * @property reason 拒绝原因码
     * @property stateBefore 拒绝前快照原样保留
     */
    data class Rejected(
        val reason: BottomNavRejectReason,
        val stateBefore: BottomNavState,
    ) : BottomNavResult()
}
