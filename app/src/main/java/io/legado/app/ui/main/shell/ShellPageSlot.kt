package io.legado.app.ui.main.shell

import android.content.Intent
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import io.legado.app.R
import io.legado.app.ui.book.manage.BookshelfManageActivity
import io.legado.app.ui.book.read.ink.InkReadActivity
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.config.b3.B3SettingScreen
import io.legado.app.ui.main.bookshelf.InkShelfFragment
import io.legado.app.ui.main.bookshelf.ShelfSearchRouter
import io.legado.app.ui.main.explore.ExploreNavigation
import io.legado.app.ui.main.explore.InkExploreScreen
import io.legado.app.ui.main.explore.rememberExploreLoadState
import io.legado.app.utils.startActivity

/**
 * B2 壳内页面挂载槽：三槽各自的页面编排归后续批次，未接线槽只给空态兜底占位，
 * 不留空白页、不崩（C3）；数据接入前统一走 [ComponentVisualState.EMPTY] 契约档。
 *
 * 挂载位：
 *  - [ShellTab.BOOKSHELF] → 书架批次：[InkShelfFragment] 宿主接回 Compose 槽位
 *    （FragmentContainerView + 事务内嵌；书籍流 / 检索 VM / 视差桥 / 投递口在 Fragment 侧接线）；
 *  - [ShellTab.EXPLORE]   → 发现批次：[InkExploreScreen] 数据流接线（书架 / 分组 / 书源只读流）；
 *  - [ShellTab.SETTINGS]  → B3 设置批次：[B3SettingScreen] 已接线（偏好 / 分组 / 搜索 / 备份）。
 *
 * 编号漂移回写（N7）：缺口盘点曾称 B5、旧注释曾称 B6，以最新派单口径 B3 为准。
 *
 * @param reduceMotion 系统减少动画档，透传给已接线页面；占位槽不消费。
 */
@Composable
fun ShellPageSlot(
    tab: ShellTab,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
) {
    when (tab) {
        // B3：设置页本体；行视觉收口到 [SettingRowCard] 实例卡，壳状态 / 底栏 / 导航不动。
        ShellTab.SETTINGS -> B3SettingScreen(modifier = modifier, reduceMotion = reduceMotion)

        ShellTab.BOOKSHELF -> ShelfFragmentHost(modifier = modifier)

        // 发现页：真实书架 / 分组 / 书源流装配；点击链路由 ExploreNavigation 解析到既有页面。
        ShellTab.EXPLORE -> ExploreSlot(modifier = modifier)
    }
}

/**
 * 发现页宿主：订阅 [rememberExploreLoadState] 只读流，回调按既有页面契约跳转。
 *
 * - 继续阅读 / 分组内单本 → [InkReadActivity]，extra `bookUrl`（与书架 openBook 同口径）；
 * - 分组落点 → [BookshelfManageActivity]（书架管理既有宿主，无 extra）；
 * - 检索 → [ShelfSearchRouter] 书架检索投递口；
 * - 内容库 → [ExploreNavigation] 解析目标 Activity；置灰条目不拉起。
 */
@Composable
private fun ExploreSlot(modifier: Modifier) {
    val context = LocalContext.current
    var retryTick by remember { mutableStateOf(0) }
    val state = rememberExploreLoadState(retryKey = retryTick)

    InkExploreScreen(
        state = state,
        modifier = modifier,
        onOpenBook = { bookUrl ->
            val intent = Intent(context, InkReadActivity::class.java)
            intent.putExtra("bookUrl", bookUrl)
            context.startActivity(intent)
        },
        onOpenGroup = { context.startActivity<BookshelfManageActivity>() },
        onSearch = { ShelfSearchRouter.openShelfSearch(context) },
        onOpenLibrary = { entry -> ExploreNavigation.open(context, entry) },
        onRetry = { retryTick++ },
    )
}

/**
 * 书架宿主：壳槽内嵌 [InkShelfFragment]。
 *
 * 书籍流订阅 / 检索 ViewModel / 陀螺仪视差桥 / 跨页检索投递口全部在 Fragment 侧接线，
 * 壳层只负责把 Fragment 挂进槽位容器、离槽时摘牌，不在壳层另下沉第二份状态。
 * 宿主非 [FragmentActivity]（极端测试 / 预览环境）回落空态兜底，不留白屏。
 */
@Composable
private fun ShelfFragmentHost(modifier: Modifier) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    if (activity == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(ComponentTokens.bgPage),
            contentAlignment = Alignment.Center,
        ) {
            InkEmptyState(
                message = stringResource(R.string.bookshelf),
                state = ComponentVisualState.EMPTY,
                compact = true,
            )
        }
        return
    }

    val fragmentManager = activity.supportFragmentManager
    val containerId = remember { View.generateViewId() }

    LaunchedEffect(containerId) {
        if (fragmentManager.findFragmentByTag(SHELF_FRAGMENT_TAG) == null) {
            fragmentManager.beginTransaction()
                .add(containerId, InkShelfFragment(), SHELF_FRAGMENT_TAG)
                .commitAllowingStateLoss()
        }
    }

    DisposableEffect(containerId) {
        onDispose {
            val shelf = fragmentManager.findFragmentByTag(SHELF_FRAGMENT_TAG)
            if (shelf != null && !fragmentManager.isStateSaved) {
                fragmentManager.beginTransaction()
                    .remove(shelf)
                    .commitAllowingStateLoss()
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            FragmentContainerView(ctx).apply { id = containerId }
        },
    )
}

/** 书架 Fragment 在主壳 FragmentManager 中的持牌标签。 */
private const val SHELF_FRAGMENT_TAG = "shell_shelf_fragment"
