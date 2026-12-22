package io.legado.app.ui.main.shell

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import io.legado.app.R
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.main.bookshelf.InkShelfFragment
import io.legado.app.ui.main.bookshelf.ShelfSearchRouter
import io.legado.app.ui.main.explore.ExploreNavigation
import io.legado.app.ui.main.explore.ExploreScreenHost
import io.legado.app.ui.main.my.MyProfileScreen

/**
 * B2 壳内页面挂载槽：三槽各自的页面编排归后续批次，未接线槽只给空态兜底占位，
 * 不留空白页、不崩（C3）；数据接入前统一走 [ComponentVisualState.EMPTY] 契约档。
 *
 * 挂载位：
 *  - [ShellTab.BOOKSHELF] → 书架批次：[InkShelfFragment] 宿主接回 Compose 槽位
 *    （FragmentContainerView + 事务内嵌；书籍流 / 检索 VM / 视差桥 / 投递口在 Fragment 侧接线）；
 *  - [ShellTab.EXPLORE]   → 发现批次：[ExploreScreenHost] 整壳组合挂载，行级跳转经 ExploreNavigation 收口；
 *  - [ShellTab.SETTINGS]  → 我的批次：[MyProfileScreen] 最小 Compose 壳（账户区 + 阅读统计 /
 *    设置 / 关于 / 数据管理入口）；设置面板 [io.legado.app.ui.config.b3.B3SettingScreen] 作为
 *    壳内二级覆盖层复用；旧 MyFragment / MyInkFragment 旧壳已随 TR2 批次退役。
 *
 * 编号漂移回写（N7）：缺口盘点曾称 B5、旧注释曾称 B6，以最新派单口径 B3 为准。
 *
 * 壳层边界：槽位只负责挂载页面；发现页行级跳转全部交 [ExploreNavigation] 收口，
 * 本槽不构造 Intent、不拉起 Activity、不向返回栈压入页面（D25 返回栈一致口径）。
 *
 * @param reduceMotion 系统减少动画档，透传给已接线页面；占位槽不消费。
 * @param shelfTopSignal 书架回顶信号（J-3）；自增时书架宿主调 [InkShelfFragment.gotoTop]。
 */
@Composable
fun ShellPageSlot(
    tab: ShellTab,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    shelfTopSignal: Int = 0,
) {
    when (tab) {
        // 我的：账户区 + 四类入口；设置面板走壳内二级覆盖层，壳状态 / 底栏 / 导航不动。
        ShellTab.SETTINGS -> MyProfileScreen(modifier = modifier, reduceMotion = reduceMotion)

        ShellTab.BOOKSHELF -> ShelfFragmentHost(modifier = modifier, shelfTopSignal = shelfTopSignal)

        // 发现页：真实书架 / 分组 / 书源流装配；点击链路由 ExploreNavigation 解析到既有页面。
        ShellTab.EXPLORE -> ExploreSlot(modifier = modifier, reduceMotion = reduceMotion)
    }
}

/**
 * 发现页宿主：整壳 [ExploreScreenHost] 由本槽组合挂载；行级跳转统一经 [ExploreNavigation]
 * 收口，壳槽不持有 Intent / 不拉起 Activity。
 *
 * - 继续阅读 / 分组内单本 → [ExploreNavigation.openBook]，extra `bookUrl`（与书架 openBook 同口径）；
 * - 分组落点 → [ExploreNavigation.openGroup]（书架管理既有宿主，无 extra）；
 * - 检索 → [ShelfSearchRouter] 书架检索投递口；
 * - 内容库 → [ExploreNavigation.open] 解析目标 Activity；置灰条目不拉起。
 */
@Composable
private fun ExploreSlot(
    modifier: Modifier,
    reduceMotion: Boolean,
) {
    val context = LocalContext.current
    ExploreScreenHost(
        modifier = modifier,
        reduceMotion = reduceMotion,
        onOpenBook = { bookUrl -> ExploreNavigation.openBook(context, bookUrl) },
        onOpenGroup = { ExploreNavigation.openGroup(context) },
        onSearch = { ShelfSearchRouter.openShelfSearch(context) },
        onOpenLibrary = { entry -> ExploreNavigation.open(context, entry) },
    )
}

/**
 * 书架宿主：壳槽内嵌 [InkShelfFragment]。
 *
 * 书籍流订阅 / 检索 ViewModel / 陀螺仪视差桥 / 跨页检索投递口全部在 Fragment 侧接线，
 * 壳层只负责把 Fragment 挂进槽位容器、离槽时摘牌，不在壳层另下沉第二份状态。
 * 宿主非 [FragmentActivity]（极端测试 / 预览环境）回落空态兜底，不留白屏。
 *
 * J-3 回顶：[shelfTopSignal] 自增时按持牌标签找回 Fragment，调 [InkShelfFragment.gotoTop]；
 * Fragment 尚未挂载（冷启动首帧）时信号静默丢弃，不抛异常。
 *
 * J-8 保活：当前离槽仍摘牌重建，滚动位置 / 分组状态保留属导航层改造项，见审计报告 J-8 跟踪。
 */
@Composable
private fun ShelfFragmentHost(
    modifier: Modifier,
    shelfTopSignal: Int,
) {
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

    // J-3 双击回顶信号：信号自增时找回持牌 Fragment 滚回首项；首帧信号 0 不触发。
    LaunchedEffect(shelfTopSignal) {
        if (shelfTopSignal > 0) {
            (fragmentManager.findFragmentByTag(SHELF_FRAGMENT_TAG) as? InkShelfFragment)?.gotoTop()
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
