package io.legado.app.ui.main

/**
 * 落文 · 主壳导航状态机（WB05）：底部三 Tab + 书架下拉搜索浮层的纯 JVM 状态定义。
 *
 * 口径（P-11，docs/落文-规矩总纲.md「已定决策」第四节）：导航＝底部 3 Tab
 * （书架 · 发现 · 设置）；搜索只做书架页下拉浮层，禁独立搜索页。本文件只持有状态与
 * 集中常量，事件与归约规则见 [io.legado.app.ui.main.NavShellReducer]。
 *
 * 纯 Kotlin：不 import android.* / androidx.*，不引用 Compose 类型，可在普通 JVM
 * 单测内直接构造与断言。
 */

/**
 * 底部三槽位；顺序固定书架 → 发现 → 设置，不增第四槽（P-11）。
 *
 * 与既有 `shell.ShellTab` 槽位一一对应；本枚举是导航状态机自用的纯 JVM 镜像，
 * 不反向依赖 shell 包的资源绑定符号。
 */
enum class NavTab {

    /** 书架槽：书目列表 / 阅读跳转 / 书架下拉搜索浮层挂载位。 */
    BOOKSHELF,

    /** 发现槽：书源 / RSS / 推荐入口。 */
    EXPLORE,

    /** 设置槽：偏好 / 关于 / 归档。 */
    SETTINGS;

    companion object {

        /** 固定槽位顺序，与底栏菜单 / 图标三处一致（P-11）。 */
        val defaultOrder: List<NavTab> = values().toList()

        /**
         * 槽位键名 → 枚举。
         *
         * 偏好 / 深链键名沿旧壳口径：`explore` / `discovery` → 发现、`my` / `settings`
         * → 设置；未知 / 空白键名返回 null，由归约器走显式拒绝分支，不做静默兜底槽位。
         */
        fun byKey(key: String?): NavTab? = when (key?.trim()?.lowercase()) {
            "bookshelf", "shelf" -> BOOKSHELF
            "explore", "discovery", "discover" -> EXPLORE
            "settings", "setting", "my" -> SETTINGS
            else -> null
        }
    }
}

/** 当前槽位被选中的来源；恢复态与点击 / 深链分开记账，防止恢复回放产生压栈动作。 */
enum class TabSelectionSource {

    /** 底栏点击切换。 */
    CLICK,

    /** 外部深链 / Intent 改道跳转（跨页检索回书架等）。 */
    DEEP_LINK,

    /** 配置变更 / 进程重建后从保存态恢复，不产生新的压栈动作。 */
    RESTORED,
}

/** 书架下拉搜索浮层开合与焦点档；浮层只允许挂书架槽（P-11）。 */
enum class OverlayStage {

    /** 浮层关闭：不挂载浮层组合树。 */
    CLOSED,

    /** 浮层开启：面板可见，输入框尚未取得焦点。 */
    OPENED,

    /** 浮层开启且输入框聚焦：承接输入 / 历史点选 / 结果操作。 */
    FOCUSED,
}

/**
 * 浮层高度档（集中定义）。
 *
 * 状态机只登记档位，不持有 dp / px 数值；具体尺寸换算归画面层与书架令牌件，
 * 避免归约器散落魔法高度。
 */
enum class OverlayHeightTier {

    /** 收起档：仅露出搜索条，书架主体保持可见。 */
    COLLAPSED,

    /** 展开档：面板抬升覆盖书架上部，承载历史 / 热门 / 结果列表。 */
    EXPANDED,
}

/**
 * 深链目标；边界用 sealed 显式分态，非法目标携带原因，禁 null 兜底。
 */
sealed class NavDeepLink {

    /** 无待处理深链目标。 */
    object None : NavDeepLink()

    /**
     * 有效深链：目标槽位 + 可选初始关键词 / 检索范围。
     *
     * [searchKey] 为空时浮层落历史 / 热门空闲面板；[searchScope] 为空表示全部启用书源，
     * 口径同书架域 `ShelfSearchRequest`。
     */
    data class Target(
        val tab: NavTab,
        val searchKey: String?,
        val searchScope: String?,
    ) : NavDeepLink()

    /**
     * 非法深链：键名未知 / 槽位不可达。
     *
     * [reason] 记录拒绝原因（非空），供宿主落日志与回退展示；不允许用 null 表示失败。
     */
    data class Invalid(val reason: String) : NavDeepLink()
}

/**
 * 主壳导航快照：当前槽位 + 选中来源 + 返回栈 + 浮层档 + 深链目标。
 *
 * @property currentTab 当前可见槽位
 * @property currentSource 当前槽位的选中来源
 * @property backStack 已离开槽位的返回历史（不含 [currentTab]）；逐层返回时从尾部弹出
 * @property overlay 搜索浮层开合 / 焦点档
 * @property overlayHeight 浮层高度档（画面层只读，状态机不做高度换算）
 * @property deepLink 待处理 / 已落地的深链目标；非法落地记 [NavDeepLink.Invalid]
 * @property focusReturnedToHost 上次关闭浮层是否曾持有焦点（宿主还原书架焦点的依据）
 */
data class NavShellState(
    val currentTab: NavTab,
    val currentSource: TabSelectionSource,
    val backStack: List<NavTab>,
    val overlay: OverlayStage,
    val overlayHeight: OverlayHeightTier,
    val deepLink: NavDeepLink,
    val focusReturnedToHost: Boolean,
) {

    companion object {

        /** 返回栈深度上限：超出时压栈先淘汰最旧条目，防长会话栈无限增长。 */
        const val MAX_BACK_STACK_DEPTH: Int = 5

        /**
         * 初始态：书架槽、浮层关闭、空栈、无深链。
         *
         * 冷启默认槽口径同 shell 域 `ShellTab.initialTab` 回落书架；偏好默认槽的
         * 解析在宿主 / shell 策略件完成，本状态机不读偏好存储。
         */
        val Initial: NavShellState = NavShellState(
            currentTab = NavTab.BOOKSHELF,
            currentSource = TabSelectionSource.RESTORED,
            backStack = emptyList(),
            overlay = OverlayStage.CLOSED,
            overlayHeight = OverlayHeightTier.COLLAPSED,
            deepLink = NavDeepLink.None,
            focusReturnedToHost = false,
        )
    }

    /** 浮层是否处于开启（含聚焦）；切槽 / 返回闸口按此判定。 */
    val isOverlayOpen: Boolean get() = overlay != OverlayStage.CLOSED
}
