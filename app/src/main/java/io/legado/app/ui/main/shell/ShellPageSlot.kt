package io.legado.app.ui.main.shell

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import io.legado.app.ui.main.bookshelf.ShelfSearchHandoff
import io.legado.app.ui.main.bookshelf.ShelfSearchRouter
import io.legado.app.ui.main.explore.ExploreNavigation
import io.legado.app.ui.main.explore.ExploreScreenHost
import io.legado.app.ui.main.my.MyProfileScreen

/**
 * B2 壳内页面挂载槽：三槽各自的页面编排归后续批次，未接线槽只给空态兜底占位，
 * 不留空白页、不崩（C3）；数据接入前统一走 [ComponentVisualState.EMPTY] 契约档。
 *
 * 挂载位：
 *  - [ShellTab.BOOKSHELF] → 书架批次：[InkShelfFragment] 常驻容器由壳层
 *    [ShelfFragmentPermanentHost] 挂载（J-8 保活：hide/show 复用，不随槽位组合销毁）；
 *    书籍流 / 检索 VM / 视差桥 / 投递口在 Fragment 侧接线；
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
 * @param shelfTopSignal 书架回顶信号（J-3）；自增时常驻宿主调 [InkShelfFragment.gotoTop]。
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

        // 书架槽：Fragment 视图挂在壳层常驻容器（[ShelfFragmentPermanentHost]，见 MainShell 外层 Box），
        // 本槽位只留透明占位；容器随主壳存活、不随 AnimatedContent 槽位转场组合销毁，
        // 离槽 hide、回槽 show 复用实例与视图（滚动位置 / 分组选中 / 检索态保留，J-8）。
        ShellTab.BOOKSHELF -> Box(modifier = modifier.fillMaxSize())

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
 * 书架 Fragment 壳层常驻宿主（J-8 保活）。
 *
 * 为什么常驻：旧实现把 [InkShelfFragment] 挂进槽位内新建的 [FragmentContainerView]，离开槽位
 * 组合即摘牌（remove），容器视图随组合销毁；返回槽位重新 add 重建，滚动位置 / 分组选中 /
 * 检索态全部丢失。本宿主把容器提到壳层（[MainShell] 外层 Box，不随 AnimatedContent 槽位转场
 * 销毁），Fragment 实例在主壳 FragmentManager 常驻：
 *  - 首帧 add（持牌标签 [SHELF_FRAGMENT_TAG]），已存在则不重复 add；
 *  - 离槽只 [hide]（视图保留、[InkShelfFragment.onHiddenChanged] 回收视差桥），不 remove 摘牌；
 *  - 回槽 [show] 复用既有视图与实例字段（滚动 / 分组 / 检索态随实例保留）；保活实例不再走
 *    创建期的 [ShelfSearchHandoff.consume]，show 分支补消费排队检索请求并投递到实例；
 *  - 容器用固定 id（[R.id.shell_shelf_container]）：配置变更后 FragmentManager 恢复实例时
 *    能重新挂到新容器上；hide/show 状态由 FragmentManager 随实例状态保存恢复。
 *
 * 极端测试 / 预览环境宿主非 [FragmentActivity]：无 FragmentManager，回落空态兜底，不留白屏。
 *
 * 事务口径：show/hide/add 均走 [FragmentActivity.supportFragmentManager] 事务的
 * commitAllowingStateLoss，stateSaved 后不抛 IllegalStateException；重复 show/hide 由
 * [androidx.fragment.app.Fragment.isHidden] 守卫幂等。
 *
 * J-3 回顶：[shelfTopSignal] 自增时按持牌标签找回 Fragment 调 [InkShelfFragment.gotoTop]；
 * Fragment 尚未挂载（冷启动首帧）时信号静默丢弃，不抛异常。
 */
@Composable
internal fun ShelfFragmentPermanentHost(
    visible: Boolean,
    shelfTopSignal: Int,
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    if (activity == null) {
        Box(
            modifier = Modifier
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

    // 首帧挂载：Fragment 实例在壳 FM 常驻；后续切槽只 hide/show，不再摘牌重建。
    LaunchedEffect(Unit) {
        if (fragmentManager.findFragmentByTag(SHELF_FRAGMENT_TAG) == null) {
            fragmentManager.beginTransaction()
                .add(R.id.shell_shelf_container, InkShelfFragment(), SHELF_FRAGMENT_TAG)
                .commitAllowingStateLoss()
        }
    }

    // 可见性：离槽 hide（视图保留、onHiddenChanged 回收桥），回槽 show；事务均走
    // commitAllowingStateLoss，stateSaved 后不抛异常；isHidden 守卫避免重复事务。
    LaunchedEffect(visible) {
        val shelf = fragmentManager.findFragmentByTag(SHELF_FRAGMENT_TAG) ?: return@LaunchedEffect
        if (visible) {
            if (shelf.isHidden) {
                fragmentManager.beginTransaction()
                    .show(shelf)
                    .commitAllowingStateLoss()
                // 保活实例回槽：创建期的 handoff 消费已跑过，这里补消费排队检索请求
                // （跨页检索改道：发现页检索入口经 ShelfSearchRouter 排队，回槽后打开浮层）。
                ShelfSearchHandoff.consume()?.let { request ->
                    (shelf as? InkShelfFragment)?.openSearchRequest(request)
                }
            }
        } else if (!shelf.isHidden) {
            fragmentManager.beginTransaction()
                .hide(shelf)
                .commitAllowingStateLoss()
        }
    }

    // J-3 双击回顶信号：信号自增时找回持牌 Fragment 滚回首项；首帧信号 0 不触发。
    LaunchedEffect(shelfTopSignal) {
        if (shelfTopSignal > 0) {
            (fragmentManager.findFragmentByTag(SHELF_FRAGMENT_TAG) as? InkShelfFragment)?.gotoTop()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            FragmentContainerView(ctx).apply { id = R.id.shell_shelf_container }
        },
        update = { view ->
            view.visibility = if (visible) View.VISIBLE else View.GONE
        },
    )
}

/** 书架 Fragment 在主壳 FragmentManager 中的持牌标签。 */
private const val SHELF_FRAGMENT_TAG = "shell_shelf_fragment"
