package io.legado.app.ui.config.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.sfx.SfxPlaybackEntry
import io.legado.app.ui.book.read.NoteDialogExitGate
import io.legado.app.ui.components.ComponentPalette
import kotlinx.coroutines.delay

/**
 * B29 设置域弹层两段式离场控制器（Compose 层接线；阶段机复用 B26 [NoteDialogExitGate]）。
 *
 * 〔复用口径〕
 * 阶段枚举 `ReaderSheetExitPhase`（OPEN / EXITING / REMOVED）、迁移规则与
 * `visible` / `isComposed` / `canOpen` 派生口径复用 B30 纯 JVM 基类
 * [io.legado.app.ui.book.read.ink.SheetExitPhaseGate]；本控制器包装 B26
 * 批注弹窗守卫 [NoteDialogExitGate]（该守卫同继承 B30 基类），不另造枚举、不另写迁移规则、
 * 不另写派生判断。设置域弹层无会话请求需要缓存，与 B26 无负载守卫同形态。
 *
 * 〔两段式关闭〕
 * 第一段：[beginExit] 交守卫进入 EXITING 段，派生 [visible] 翻 false，弹层子树保留组合，
 * 播 [io.legado.app.ui.components.InkBottomSheet] 内部遮罩回亮 / 下降离场动画；
 * 第二段：[SheetExitHost] 按组件离场时长等效延时收束，[finishExit] 后回调宿主清空槽位
 * 状态、摘除子树。摘除时机有明确依据，不写「立即摘」。
 *
 * 〔离场拒收〕
 * [canOpen] 在 EXITING 段为 false；宿主打开槽位前先过此闸，离场动画播放中不叠新弹层。
 * 在场段重复触发的判重仍归宿主既有槽位状态，本控制器不替代。
 */
class SheetExitController internal constructor(
    private val gate: NoteDialogExitGate,
    private val exitingState: MutableState<Boolean>,
) {

    /** 传给 InkBottomSheet / 各 Sheet 的可见性：仅在场段为 true；离场段 false 播离场动画。 */
    val visible: Boolean
        get() = gate.visible

    /** 覆盖层是否仍需组合子树：在场 / 离场段保留，摘除段返回 false。 */
    val isComposed: Boolean
        get() = gate.isComposed

    /** 是否接受新打开：离场段拒收（动画播放中不叠新弹层）。 */
    val canOpen: Boolean
        get() = gate.canOpen

    /** 是否处于离场段（供收束 [LaunchedEffect] 键与断言使用）。 */
    val isExiting: Boolean
        get() = exitingState.value

    /** 新开会话：回到在场段。仅用于宿主已用 [canOpen] 预检过的点击路径；程序化打开点走 [openIfAllowed]。 */
    fun open() {
        gate.open()
        // 状态层唯一一次发：弹层开放音效收口在状态迁移方法，视图层不再直连音效池重复播。
        SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_SHEET_OPEN)
    }

    /**
     * 程序化打开唯一过闸入口：先问闸、再开。
     *
     * 〔为什么需要这个薄封装〕
     * 放行口径由 B30 纯 JVM 基类 [io.legado.app.ui.book.read.ink.SheetExitPhaseGate]
     * 的 `tryOpen()` 作为唯一事实源：仅 [io.legado.app.ui.book.read.ink.ReaderSheetExitPhase.REMOVED]
     * 段放行并进入在场段；OPEN（节点已在场）与 EXITING（离场动画播放中）一律拒收，阶段与负载
     * 均不改动。本封装只把该口径接到 Compose 接线层，供 `LaunchedEffect` 等程序化打开点一次性
     * 完成「先问闸、再 open」；打开点不在本层手写阶段判断、不另造第二份状态机。
     *
     * 〔与 [open] / [canOpen] 的口径差异〕
     * - [open] 直入在场段，调用前提是宿主已自行预检；无宿主槽位预检的程序化打开必须走本入口；
     * - [canOpen] 仅按 EXITING 拒收，OPEN 段重复请求的判重仍归宿主槽位；本封装连 OPEN 段
     *   重复请求一并拒收（基类 `tryOpen()` 口径），不替代宿主槽位判重。
     *
     * @return true = 放行并已回到在场段；false = 拒收，阶段与负载均未改动。
     */
    fun openIfAllowed(): Boolean {
        val allowed = gate.tryOpen()
        // 仅放行时才发开放音效；拒收时阶段与负载未改动，不触发空响。
        if (allowed) SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_SHEET_OPEN)
        return allowed
    }

    /** 第一段：进离场段；子树保留、visible=false 播组件内离场动画。 */
    fun beginExit() {
        gate.beginExit()
        exitingState.value = true
        // 状态层唯一一次发：关闭音效收口在离场迁移方法，与 ReaderSheetState.dismiss 同口径。
        SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_SHEET_CLOSE)
    }

    /** 第二段：收束回调，离开离场段；随后宿主清空槽位摘子树。 */
    fun finishExit() {
        gate.finishExit()
        exitingState.value = false
    }
}

/**
 * 记住一个设置域弹层离场控制器；每个槽位（待决目标）各持一份，互不串阶段。
 */
@Composable
fun rememberSheetExitController(): SheetExitController {
    val gate = remember { NoteDialogExitGate() }
    val exitingState = remember { mutableStateOf(false) }
    return remember(gate, exitingState) { SheetExitController(gate, exitingState) }
}

/**
 * 离场收束宿主：离场段按 [ComponentPalette.DURATION_MASK]（InkBottomSheet 离场 tween 时长）
 * 等效延时后收束守卫，并回调 [onFinished] 清空宿主槽位、摘除子树；非离场段不动作。
 *
 * 〔为何是等效延时而非完成回调〕
 * InkBottomSheet 契约未暴露动画结束回调，沿用 B21 / B26 同一口径：延时只引组件自有时长
 * 常数，本层不另造魔法数；日后组件补完成回调，可把 [delay] 替换为回调触发，守卫阶段口径不变。
 */
@Composable
fun SheetExitHost(
    controller: SheetExitController,
    onFinished: () -> Unit,
    content: @Composable () -> Unit,
) {
    androidx.compose.runtime.LaunchedEffect(controller.isExiting) {
        if (controller.isExiting) {
            delay(ComponentPalette.DURATION_MASK.toLong())
            controller.finishExit()
            onFinished()
        }
    }
    content()
}
