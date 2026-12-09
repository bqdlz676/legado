package io.legado.app.ui.book.manga.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 漫画壳兜底画面分支，与验收三边界一一对应；[NONE] 为正常阅读态。
 *  - [EMPTY]：章节加载完成但无任何图片页（章节为空）。
 *  - [ERROR]：图片 / 章节加载失败，可重试或不可重试由 [MangaUiState.fallbackRetryable] 标注。
 *  - [OFFLINE]：设备断网且本地无缓存，画面提示离线兜底，不白屏。
 */
enum class MangaFallbackKind { NONE, EMPTY, ERROR, OFFLINE }

/**
 * 目录面板里的一个可开关 / 可跳转行。
 * [checked] 非空表示开关型设置（行内画暖金勾选态）；null 表示纯跳转动作（换源 / 目录等）。
 * [key] 是回传宿主的语义标识，壳不解析取值，由宿主映射到既有 AppConfig / ViewModel 通道。
 */
data class MangaOptionRow(
    val key: String,
    val label: String,
    val checked: Boolean? = null,
)

/**
 * 批量离线缓存面板的一行章节。
 * [cached] 为 true 表示该章图片已落本地缓存（探针走既有 BookHelp 图片缓存口径），行内标「已缓存」。
 */
data class MangaChapterOption(
    val index: Int,
    val title: String,
    val cached: Boolean,
)

/**
 * 漫画 Compose 壳可读状态持有者（纯状态层：不持 Activity / View / Context）。
 *
 * 为什么单设一层：宿主 Activity 仍持有 ReadManga 模型、Adapter、RecyclerView 这套既有阅读链路；
 * 模型真值（书名 / 章名 / 页码 / 进度 / 兜底态）由 Activity 单向搬运到这里，Compose 只观察本层，
 * 不反向读模型、不复制第二份阅读进度，避免壳与模型双写漂移。
 */
class MangaUiState {

    /** 顶部浮层书名；来自 ReadManga.book?.name。 */
    var bookName by mutableStateOf("")

    /** 顶部浮层当前章节名；空串时不占副行。 */
    var chapterTitle by mutableStateOf("")

    /** 底部页码 / 章节 / 总进度拼接文案；口径沿用旧 InfoBar 的 MangaFooterConfig 取舍。 */
    var infoLabel by mutableStateOf("")

    /** 总进度 0f~1f，驱动底部 1.5dp 金线已读段；越界在绘制侧夹取。 */
    var progress by mutableStateOf(0f)

    /** 浮层（顶栏 / 底栏 / 目录面板）是否展开；收起步只剩一条金线。 */
    var overlayVisible by mutableStateOf(false)

    /** 首屏章节加载遮罩；true 时画布上压一层绢帛等待面。 */
    var loading by mutableStateOf(false)

    /** 当前兜底分支；非 [MangaFallbackKind.NONE] 时盖兜底画面，而不是白屏。 */
    var fallback by mutableStateOf(MangaFallbackKind.NONE)

    /** 兜底画面补充文案（模型回传的失败原因 / 离线提示）。 */
    var fallbackMessage by mutableStateOf("")

    /** 兜底画面是否提供「重新加载」动作；不可重试时只给提示文案。 */
    var fallbackRetryable by mutableStateOf(true)

    /** 目录面板开关行快照；宿主在设置变更后整体重算灌入，壳不维护勾选态副本。 */
    var options by mutableStateOf(emptyList<MangaOptionRow>())

    /** 批量离线缓存面板是否展开；与目录面板互斥，分别由宿主开合。 */
    var downloadPanelVisible by mutableStateOf(false)

    /** 批量缓存面板章节快照；宿主打开面板时从章节库灌入，含每章已缓存标记。 */
    var downloadChapters by mutableStateOf(emptyList<MangaChapterOption>())

    /**
     * 本书是否有手动批量缓存在途（排队中或在途章节）。
     * 真值由宿主按本书 CacheBookModel 的 manual 工作态回填；为 true 时壳层才露「取消下载」入口，
     * 避免恒显示一个无效按钮。纯阅读预取（借阅票）不计入本态。
     */
    var downloadRunning by mutableStateOf(false)
}

/**
 * 壳 ↔ 宿主动作桥接接口。
 *
 * 壳只回传语义事件（点目录 / 上一章 / 翻页到比例 / 开关某设置），取数、落库、导航、
 * 进度写回全部在宿主 Activity 收口；本接口不暴露 ReadManga / Adapter 等引擎类型，
 * 保证壳可独立组合、可离线预览。
 */
interface MangaShellActions {

    /** 开合浮层；[open] 为 true 表示展开顶栏 / 底栏 / 目录面板。 */
    fun onToggleMenu(open: Boolean)

    /** 打开章节目录（既有 TocActivity 通道）。 */
    fun onOpenCatalog()

    /** 上一章；已在第一章由宿主兜底不动作。 */
    fun onPrevChapter()

    /** 下一章；已在末章由宿主兜底不动作。 */
    fun onNextChapter()

    /** 切换书源（既有 ChangeBookSourceDialog 通道）。 */
    fun onChangeSource()

    /** 打开当前书籍详情页（BookInfoActivity 通道）。 */
    fun onOpenBookInfo()

    /** 刷新当前章节。 */
    fun onRefresh()

    /** 打开章节多选批量离线缓存面板。 */
    fun onDownload()

    /** 批量面板确认下载：把选中章节（0 基索引）交宿主走既有缓存下载链路。 */
    fun onDownloadChapters(indexes: List<Int>)

    /** 取消本书在途批量缓存：停止排队与在途章节，已落盘章节保留；仅在 [MangaUiState.downloadRunning] 时可触发。 */
    fun onCancelDownload()

    /** 仅缓存当前章节；与批量面板并存，互不替代。 */
    fun onDownloadCurrentChapter()

    /** 打开彩滤（亮度 / 反色）设置对话框。 */
    fun onOpenColorFilter()

    /** 打开页脚信息显示配置对话框。 */
    fun onOpenFooterConfig()

    /** 打开电纸阈值（墨屏阈值滑块）对话框。 */
    fun onOpenEpaperThreshold()

    /** 兜底画面的重新加载动作。 */
    fun onRetry()

    /** 按总进度比例跳转章节 / 页；比例 0f~1f。 */
    fun onSeek(fraction: Float)

    /** 目录面板开关行被点按；[key] 对应 [MangaOptionRow.key]，宿主映射到既有设置通道。 */
    fun onOption(key: String)

    /** 点遮罩 / 返回键关闭目录面板。 */
    fun onDismissPanel()

    /** 关闭批量离线缓存面板（不连带收起目录面板）。 */
    fun onDismissDownloadPanel()
}
