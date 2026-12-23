package io.legado.app.ui.book.source.manage

import io.legado.app.data.entities.BookSourceCheckState
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.ui.components.ToastMessage

/**
 * 落文 · 书源管理域纯状态模型（Compose 状态提升到 ViewModel，UI 只渲染）。
 *
 * 口径：本文件不引任何 View / XML / Adapter；排序、筛选、分组、多选全部是纯数据，
 * 便于 JVM 单测直接构造断言。旧 [BookSourceSort] 枚举收口到这里，字段语义与旧管理页一一对应。
 */

/** 排序维度，与旧管理页菜单逐项对齐（手动 / 权重 / 名称 / 地址 / 更新时间 / 响应 / 启用态）。 */
enum class BookSourceSort {
    Default, Name, Url, Weight, Update, Enable, Respond
}

/** 顶部预设筛选（旧页搜索框快捷词 + 分组菜单）。token 为空表示不按预设过滤。 */
enum class SourcePreset(val token: String?) {
    ALL(null),
    ENABLED("enabled"),
    DISABLED("disabled"),
    LOGIN("need_login"),
    NO_GROUP("no_group"),
    EXPLORE_ENABLED("enabled_explore"),
    EXPLORE_DISABLED("disabled_explore"),
    /** 自定义分组：query 形如 `group:分组名`，token 存分组名。 */
    GROUP(null),
}

/** 校验状态筛选项：下标与旧页下拉框顺序一致，0 = 全部。 */
val checkStatusFilters: List<String> = listOf(
    "",
    BookSourceCheckState.NEEDS_CHECK,
    BookSourceCheckState.PASSED,
    BookSourceCheckState.FAILED,
    BookSourceCheckState.UNCHECKABLE,
)

/** 半屏 Sheet 目标：旧页的弹窗 / 下拉菜单全部收口成 Compose Sheet，避免再建 XML Dialog。 */
sealed interface ManageSheet {
    data object None : ManageSheet
    data object MainOptions : ManageSheet
    data object SortOptions : ManageSheet
    data object GroupFilters : ManageSheet
    data object GroupManage : ManageSheet
    data object ImportMenu : ManageSheet
    data object OnlineImport : ManageSheet
    data object CheckSource : ManageSheet
    data class ItemActions(val sourceUrl: String) : ManageSheet
    data class SelectionActions(val selection: List<BookSourcePart>) : ManageSheet
    data class AddToGroup(val selection: List<BookSourcePart>) : ManageSheet
    data class RemoveFromGroup(val selection: List<BookSourcePart>) : ManageSheet
    data class ExportResult(
        val fileName: String,
        val uriText: String,
        val isRemote: Boolean,
        val summary: String = "",
    ) : ManageSheet
}

/**
 * 书源管理空态档位（纯数据，可 JVM 直接断言）。
 *
 * 优先级高 → 低：错误 > 离线 > 检索无果 > 空库。
 * 〔为什么错误压离线〕数据没读到时谈离线 / 空库都是误导；离线只在无错误但断网时兜底缓存。
 */
enum class SourceManageEmptySlot {
    /** 加载 / 刷新失败：展示错误文案 + 重试入口。 */
    ERROR,

    /** 网络不可用：走 [io.legado.app.ui.components.InkEmptyState] 既有 offline 档兜底。 */
    OFFLINE,

    /** 有检索词但无命中：展示无果文案。 */
    QUERY_EMPTY,

    /** 空库：引导添加书源。 */
    ALL_EMPTY,
}

/**
 * 离线轻提示条四态纯判定（JVM 单测直调；不碰网络 / View / Compose）。
 *
 * 输入：
 *  - isOffline: 网络不可用（由 [SourceManageUiState.offline] 单源下发）
 *  - listNonEmpty: 本地库是否已有书源条目（无数据档）
 *  - filteredEmpty: 预设 / 检索词 / 校验状态筛选后可见列表被清空
 *
 * 四态口径（与空态档位互斥：列表为空时横幅一律让位整页空态）：
 *  - 有网 + 非空 → 不显示；
 *  - 离线 + 非空 → 显示（本地缓存可浏览，仅提示不阻断条目手势）；
 *  - 离线 + 筛选后为空 → 空态优先，横幅让位；
 *  - 无数据 → 空态，不出横幅。
 */
fun shouldShowOfflineBanner(isOffline: Boolean, listNonEmpty: Boolean, filteredEmpty: Boolean): Boolean =
    isOffline && listNonEmpty && !filteredEmpty

/**
 * 管理页整页状态。
 *
 * @param query 搜索框原文（保留 `group:` 前缀等旧语义）
 * @param preset 由 query 解析出的预设筛选
 * @param groupName 预设为分组时的分组名
 * @param sort 当前排序维度
 * @param ascending 升降序
 * @param groupByDomain 是否按域名归组（旧 menu_group_sources_by_domain）
 * @param showCheckStatus 是否显示校验状态（偏好持久化）
 * @param showBookshelfCount 是否显示书架引用数（偏好持久化）
 * @param blockSourceNavigation 是否拦截书源跳转（偏好持久化；默认 false 与 AppConfig 偏好默认值对齐）
 * @param checkStatusFilter 校验状态筛选项下标（[checkStatusFilters]）
 * @param items 当前可见书源（已过滤 + 已排序）
 * @param groups 全部分组（分组菜单 / 分组管理用）
 * @param bookshelfCounts 书架引用数 Map（书源 url → 册数）
 * @param selected 多选集合（按 url 去重，与旧 adapter.selected 语义一致）
 * @param loading 首屏 / 刷新加载中
 * @param offline 网络不可用兜底标记（列表仍展示本地库数据）
 * @param error 最近一次失败文案；null = 无错误
 * @param toasts 轻提示队列
 * @param sheet 当前打开的半屏 Sheet
 * @param checking 是否有批量校验会话在跑（旧 Debug.isChecking 镜像）
 * @param checkMessage 校验进行中的进度文案（旧 Snackbar 文案）
 * @param checkCancelable 当前校验会话是否可取消
 */
data class SourceManageUiState(
    val query: String = "",
    val preset: SourcePreset = SourcePreset.ALL,
    val groupName: String? = null,
    val sort: BookSourceSort = BookSourceSort.Default,
    val ascending: Boolean = true,
    val groupByDomain: Boolean = false,
    val showCheckStatus: Boolean = false,
    val showBookshelfCount: Boolean = false,
    // 偏好开关镜像：VM init 从 AppConfig 读入，Compose 只渲染 state，不在组合期碰 AppConfig。
    val blockSourceNavigation: Boolean = false,
    val checkStatusFilter: Int = 0,
    val items: List<BookSourcePart> = emptyList(),
    val groups: List<String> = emptyList(),
    val bookshelfCounts: Map<String, Int> = emptyMap(),
    val selected: Set<String> = emptySet(),
    val loading: Boolean = true,
    val offline: Boolean = false,
    val error: String? = null,
    val toasts: List<ToastMessage> = emptyList(),
    val sheet: ManageSheet = ManageSheet.None,
    val checking: Boolean = false,
    val checkMessage: String? = null,
    val checkCancelable: Boolean = false,
) {
    val selection: List<BookSourcePart>
        get() = items.filter { it.bookSourceUrl in selected }

    val inSelectionMode: Boolean
        get() = selected.isNotEmpty()

    /** 列表是否允许拖拽排序：仅手动排序且未按域名归组（旧 adapter 同款约束）。 */
    val canDrag: Boolean
        get() = sort == BookSourceSort.Default && !groupByDomain

    /**
     * 空态档位纯推导（优先级：错误 > 离线 > 检索无果 > 空库）。
     * 判定只读本状态既有字段，不碰网络 / View，便于 JVM 单测逐档断言。
     */
    val emptySlot: SourceManageEmptySlot
        get() = when {
            error != null -> SourceManageEmptySlot.ERROR
            offline -> SourceManageEmptySlot.OFFLINE
            query.isNotBlank() -> SourceManageEmptySlot.QUERY_EMPTY
            else -> SourceManageEmptySlot.ALL_EMPTY
        }

    /**
     * 列表非空时的离线轻提示条可见性：离线 + 已有缓存条目才出。
     * 〔为什么独立于 emptySlot〕离线空库仍走整页 [SourceManageEmptySlot.OFFLINE] 兜底；
     * 本条目只覆盖「列表可浏览、仅提示不阻断」的非空档，避免空态页与横幅重复出现。
     * 判定收口到纯函数 [shouldShowOfflineBanner]，只读既有字段，不碰网络 / View，便于 JVM 单测逐档断言。
     */
    val showOfflineBanner: Boolean
        get() = shouldShowOfflineBanner(
            isOffline = offline,
            listNonEmpty = items.isNotEmpty(),
            filteredEmpty = items.isEmpty() && isFilterActive,
        )

    /** 当前是否挂着筛选条件（检索词 / 预设分组 / 校验状态）；空列表据此区分「筛选无果」与「空库」。 */
    private val isFilterActive: Boolean
        get() = query.isNotBlank() || preset != SourcePreset.ALL || checkStatusFilter != 0 || groupName != null
}
