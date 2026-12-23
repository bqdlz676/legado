// 落文 · 书情页整页装配壳。
// 本文件承接 Activity 折算后的页面状态（加载骨架 / 失败重试 / 本地无此书 / 离线 / 内容），
// 内容档下沉既有渲染层 [BookInfoInkScreen]；取色一律走 [ComponentTokens]，不裸写 hex、不引 Material 固定色。
package io.legado.app.ui.book.info

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState

/**
 * 书情页整页状态机。
 *
 * 〔四档画面口径〕
 * - [Loading]：屏内骨架占位，不弹 waitDialog 挡屏（上一轮审计点名缺陷）；
 * - [Error]：上一次加载失败，给可点重试入口；
 * - [Missing]：本地 / 源上都查不到此书，走 [BookInfoInkScreen] 既有缺失空态；
 * - [Offline]：网络离线，沿用 [InkEmptyState] 既有离线回落串与重试闸；
 * - [Content]：书已就位，正常渲染主列。
 */
enum class BookInfoStage {
    Loading,
    Error,
    Missing,
    Offline,
    Content,
}

/**
 * 整页状态纯函数：Activity 把 LiveData 真值折算成布尔量后传入，Screen 不直接碰 LiveData / 网络态。
 *
 * 档位优先级：加载骨架 > 失败重试 > 离线兜底 > 本地无此书 > 内容。
 * @param bookPresent 书数据是否已就位（bookData 非空）。
 * @param loading 是否处于网络 / 目录加载中。
 * @param offline 当前网络不可用。
 * @param failed 上一次显式加载失败（书已就位前的错误档）。
 */
internal fun resolveBookInfoStage(
    bookPresent: Boolean,
    loading: Boolean,
    offline: Boolean,
    failed: Boolean,
): BookInfoStage = when {
    loading -> BookInfoStage.Loading
    failed && !offline -> BookInfoStage.Error
    offline && !bookPresent -> BookInfoStage.Offline
    !bookPresent -> BookInfoStage.Missing
    else -> BookInfoStage.Content
}

/**
 * 内容档全部回调收口：Activity 只在此处挂一次业务动作，装配壳与渲染层都不另立按钮事件。
 * 字段命名与 [BookInfoInkScreen] 入参一一对应，透传不改实现。
 */
data class BookInfoActions(
    val onBack: () -> Unit = {},
    val onCoverClick: () -> Unit = {},
    val onCoverLongClick: () -> Unit = {},
    val onNameClick: () -> Unit = {},
    val onNameLongClick: () -> Unit = {},
    val onAuthorClick: () -> Unit = {},
    val onAuthorLongClick: () -> Unit = {},
    val onOriginClick: () -> Unit = {},
    val onChangeSource: () -> Unit = {},
    val onViewToc: () -> Unit = {},
    val onViewPersons: () -> Unit = {},
    val onChangeGroup: () -> Unit = {},
    val onKindClick: (String) -> Unit = {},
    val onToggleIntro: () -> Unit = {},
    val onRead: () -> Unit = {},
    val onToggleShelf: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onMenuCustomBtn: () -> Unit = {},
    val onMenuEdit: () -> Unit = {},
    val onMenuShare: () -> Unit = {},
    val onMenuUpload: () -> Unit = {},
    val onMenuUpdateTask: () -> Unit = {},
    val onMenuLogin: () -> Unit = {},
    val onMenuTop: () -> Unit = {},
    val onMenuSourceVariable: () -> Unit = {},
    val onMenuBookVariable: () -> Unit = {},
    val onMenuCopyBookUrl: () -> Unit = {},
    val onMenuCopyTocUrl: () -> Unit = {},
    val onMenuCanUpdate: () -> Unit = {},
    val onMenuSplitLongChapter: () -> Unit = {},
    val onMenuDeleteAlert: () -> Unit = {},
    val onMenuClearCache: () -> Unit = {},
    val onMenuLog: () -> Unit = {},
)

/**
 * 书情页装配壳。
 *
 * @param stage 整页状态；[BookInfoStage.Loading] 出骨架，[BookInfoStage.Error] / [BookInfoStage.Offline]
 *   出兜底空态，[BookInfoStage.Missing] / [BookInfoStage.Content] 交渲染层自绘。
 * @param ui 渲染层快照；缺失态由 [BookInfoInkUi.bookMissing] 驱动。
 * @param labels 文案快照；Activity 用 getString 取既有资源串后传入。
 * @param introHost 富文本简介宿主（旧 ScrollTextView / 池化 WebView 插槽），由 Activity 侧承载。
 * @param errorMessage 失败档说明文案；空串由 [InkEmptyState] 既有回落串兜底。
 * @param onRetry 失败 / 离线档重试回调。
 */
@Composable
fun BookInfoComposeScreen(
    stage: BookInfoStage,
    ui: BookInfoInkUi,
    labels: BookInfoInkLabels,
    introHost: @Composable () -> Unit,
    errorMessage: String,
    actions: BookInfoActions,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage),
    ) {
        when (stage) {
            BookInfoStage.Loading -> BookInfoSkeleton()

            BookInfoStage.Error -> InkEmptyState(
                message = errorMessage,
                state = ComponentVisualState.EMPTY,
                actionLabel = labels.retry,
                onAction = onRetry,
                modifier = Modifier.fillMaxSize(),
            )

            BookInfoStage.Offline -> InkEmptyState(
                message = errorMessage,
                state = ComponentVisualState.OFFLINE,
                actionLabel = labels.retry,
                onAction = onRetry,
                modifier = Modifier.fillMaxSize(),
            )

            BookInfoStage.Missing,
            BookInfoStage.Content -> BookInfoInkScreen(
                ui = ui,
                labels = labels,
                introHost = introHost,
                onBack = actions.onBack,
                onCoverClick = actions.onCoverClick,
                onCoverLongClick = actions.onCoverLongClick,
                onNameClick = actions.onNameClick,
                onNameLongClick = actions.onNameLongClick,
                onAuthorClick = actions.onAuthorClick,
                onAuthorLongClick = actions.onAuthorLongClick,
                onOriginClick = actions.onOriginClick,
                onChangeSource = actions.onChangeSource,
                onViewToc = actions.onViewToc,
                onViewPersons = actions.onViewPersons,
                onChangeGroup = actions.onChangeGroup,
                onKindClick = actions.onKindClick,
                onToggleIntro = actions.onToggleIntro,
                onRead = actions.onRead,
                onToggleShelf = actions.onToggleShelf,
                onRefresh = actions.onRefresh,
                onMenuCustomBtn = actions.onMenuCustomBtn,
                onMenuEdit = actions.onMenuEdit,
                onMenuShare = actions.onMenuShare,
                onMenuUpload = actions.onMenuUpload,
                onMenuUpdateTask = actions.onMenuUpdateTask,
                onMenuLogin = actions.onMenuLogin,
                onMenuTop = actions.onMenuTop,
                onMenuSourceVariable = actions.onMenuSourceVariable,
                onMenuBookVariable = actions.onMenuBookVariable,
                onMenuCopyBookUrl = actions.onMenuCopyBookUrl,
                onMenuCopyTocUrl = actions.onMenuCopyTocUrl,
                onMenuCanUpdate = actions.onMenuCanUpdate,
                onMenuSplitLongChapter = actions.onMenuSplitLongChapter,
                onMenuDeleteAlert = actions.onMenuDeleteAlert,
                onMenuClearCache = actions.onMenuClearCache,
                onMenuLog = actions.onMenuLog,
            )
        }
    }
}

/** 屏内骨架：顶栏 / 封面 / 元信息行 / 简介块 / 底部操作条全部以素绢灰条占位，不弹加载对话框。 */
@Composable
private fun BookInfoSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 顶栏占位：标题条 + 右侧菜单位。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SkeletonBar(width = 96.dp, height = 18.dp)
            SkeletonBar(width = 24.dp, height = 18.dp)
        }
        // 封面区：居中竖幅素绢占位。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 110.dp, height = 160.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ComponentTokens.bgSurface),
            )
        }
        // 元信息行：书名 / 作者 / 来源 / 最新章节依次占位。
        SkeletonBar(width = 180.dp, height = 20.dp)
        SkeletonBar(width = 120.dp, height = 14.dp)
        SkeletonBar(width = 140.dp, height = 14.dp)
        SkeletonBar(width = 100.dp, height = 14.dp)
        // 简介块占位：两段灰条。
        SkeletonBar(width = 260.dp, height = 14.dp)
        SkeletonBar(width = 220.dp, height = 14.dp)
        // 底部操作条占位：左右双按钮。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ComponentTokens.colorDivider),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ComponentTokens.colorDivider),
            )
        }
    }
}

/** 单条骨架灰条。 */
@Composable
private fun SkeletonBar(
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
) {
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(6.dp))
            .background(ComponentTokens.colorDivider),
    )
}
