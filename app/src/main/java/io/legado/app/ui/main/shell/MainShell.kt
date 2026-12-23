package io.legado.app.ui.main.shell

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.motion.contract.motionDurationMs
import io.legado.app.ui.motion.contract.springSpecFor

/**
 * B2 主壳：三槽导航 + 磨砂底栏 + 槽位转场动画。
 *
 * 〔接线口径〕
 *  - 槽位顺序 / 数量由 [ShellTab.defaultOrder] 定死；可见槽位可按偏好过滤，但不增第四槽；
 *  - 转场时长与弹簧参数回 [motionDurationMs] / [springSpecFor]（PANEL 档，350ms），
 *    壳内不自造 stiffness / damping / tween 时长；reduce-motion 下时长归零、弹簧拉满临界阻尼；
 *  - 转场方向按槽位序号差定左右：序号前进右入左出，后退左入右出（J-4）；
 *  - 返回决策走 [ShellNavigation]：非书架回书架，书架回调 [onExit]（双击退出在宿主 Activity 判定）；
 *  - 双击书架槽回顶：[state] 判中第二击后经 [onReselectShelf] 投递到书架常驻宿主（J-3）。
 *
 * 〔J-8 保活〕书架 Fragment 由壳层常驻容器 [ShelfFragmentPermanentHost] 挂载，挂在本外层 Box
 * （不在 [ShellPageTransition] 的 AnimatedContent 内容层），容器不随槽位转场组合销毁；
 * 离槽 GONE + hide，回槽 show 复用实例与视图，滚动 / 分组 / 检索态跨槽位保留。
 *
 * @param state 壳态持有（当前槽位 / 幂等切换 / 重选记账）
 * @param visibleTabs 可见槽位列表，默认三槽全显
 * @param badgeCount 未读角标落点计数（书架槽）
 * @param reduceMotion 系统 reduce-motion 开关
 * @param onExit 书架槽按返回时的退出回调（宿主做双击间隔判定）
 * @param onReselectShelf 双击书架槽（400ms 内第二击）回顶回调；由壳槽宿主桥接到列表滚动
 */
@Composable
fun MainShell(
    state: MainShellState,
    modifier: Modifier = Modifier,
    visibleTabs: List<ShellTab> = ShellTab.defaultOrder,
    badgeCount: Int = 0,
    reduceMotion: Boolean = false,
    onExit: () -> Unit,
    onReselectShelf: () -> Unit = {},
) {
    BackHandler {
        when (ShellNavigation.backDecision(state.selectedTab)) {
            ShellBackDecision.NAVIGATE_BOOKSHELF ->
                state.select(ShellTab.BOOKSHELF)
            ShellBackDecision.EXIT -> onExit()
        }
    }

    // 渲染层再钳一次：壳态持有槽若落在可见集外（偏好切换 / 恢复态残留），转场与底栏按可见槽呈现。
    val selected = ShellRestorePolicy.clampToVisible(state.selectedTab, visibleTabs)

    // J-3 回顶信号：双击书架槽判中后自增，壳槽宿主监听该信号调 Fragment.gotoTop()。
    var shelfTopSignal by remember { mutableStateOf(0) }

    // J-3 / J-13 点击收口：先判重选第二击，再交状态层记账与幂等切换；切槽音只在状态层发。
    val handleSelect: (ShellTab) -> Unit = { tab ->
        val now = SystemClock.uptimeMillis()
        val reselect = state.isReselectShelf(tab, now)
        state.select(tab, now)
        if (reselect) {
            shelfTopSignal++
            onReselectShelf()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage),
    ) {
        Box(modifier = Modifier.weight(1f).statusBarsPadding()) {
            // J-8 常驻书架容器：挂在转场层之下、外层 Box 内，不随 AnimatedContent 旧内容离场销毁；
            // 非书架槽时 GONE + hide，Fragment 实例与视图保留，回槽 show 复用。
            ShelfFragmentPermanentHost(
                visible = selected == ShellTab.BOOKSHELF,
                shelfTopSignal = shelfTopSignal,
            )
            ShellPageTransition(
                current = selected,
                reduceMotion = reduceMotion,
                shelfTopSignal = shelfTopSignal,
            )
        }
        ShellBottomBar(
            tabs = visibleTabs,
            selected = selected,
            onSelect = handleSelect,
            badgeCount = badgeCount,
            reduceMotion = reduceMotion,
        )
    }
}

/**
 * 槽位转场：淡入淡出 + 横向微滑；弹簧 / 时长回 MotionSpec 单源。
 * composition 内不做重活，仅目标槽位切换时触发动画。
 *
 * 方向口径（J-4）：按目标槽与当前槽序号差定左右——序号增大（前进）新页自右入、旧页向左出；
 * 序号减小（后退）反向。reduce-motion 下弹簧退化临界阻尼 / 满刚度，位移落终态无可见滑动。
 */
@Composable
private fun ShellPageTransition(
    current: ShellTab,
    reduceMotion: Boolean,
    shelfTopSignal: Int,
    modifier: Modifier = Modifier,
) {
    val duration = motionDurationMs("PANEL", reduceMotion)
    val spec = springSpecFor("PANEL", reduceMotion)
    val slideSpring = spring<IntOffset>(
        dampingRatio = spec.dampingRatio,
        stiffness = spec.stiffness,
    )
    // O8：fade 层 easing 回页面转场令牌（pageTurnEasing），不写裸曲线、不走 Compose 默认缓动。
    // 显式 tween<Float>：声明处无使用点可推 T，留空会让编译器报 Cannot infer type for type parameter T。
    val fadeSpec = tween<Float>(durationMillis = duration, easing = ComponentTokens.pageTurnEasing)
    AnimatedContent(
        targetState = current,
        transitionSpec = {
            val direction = targetState.ordinal - initialState.ordinal
            val forward = direction >= 0
            (fadeIn(fadeSpec) + slideInHorizontally(slideSpring) { fullWidth ->
                if (forward) fullWidth else -fullWidth
            }) togetherWith
                (fadeOut(fadeSpec) + slideOutHorizontally(slideSpring) { fullWidth ->
                    if (forward) -fullWidth else fullWidth
                })
        },
        label = "mainShellPage",
        modifier = modifier,
    ) { tab ->
        ShellPageSlot(
            tab = tab,
            reduceMotion = reduceMotion,
            shelfTopSignal = shelfTopSignal,
        )
    }
}
