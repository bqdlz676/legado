package io.legado.app.port

import io.legado.app.core.port.TurnHostPort
import io.legado.app.core.port.TurnHostState

/**
 * [TurnHostPort] 的 app 侧桥接实现：把 Host 翻页快照接到既有翻页 / 门禁通道。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt:270`
 *   `override fun turnPage(direction: EdgeDirection)` 既有翻页通道；
 * - `InkReadController.kt:272` `if (pageView.isTurnAnimating()) return` 动画屏蔽；
 * - `app/src/main/java/io/legado/app/ui/book/read/ink/PageTurnGate.kt:75`
 *   `fun evaluate(direction: EdgeDirection): TurnDecision` 门禁裁决；
 * - `app/src/main/java/io/legado/app/ui/book/read/ink/VerticalPageView.kt:153`
 *   `fun startPageTurn(direction: EdgeDirection)` 掀角动画起手；
 * - `core/src/main/java/io/legado/app/core/render/PageTurnMotionContract.kt:80`
 *   `MotionFrame(phase, direction, progress, velocity)` 进度口径对照。
 *
 * 〔接线口径〕本 Adapter 委托端口灌入方向 / 进度与边界回弹裁决；视觉侧只消费快照
 * 进度，不在回调里比较锚点 / 速度阈值。翻页引擎调用归既有控制器通道，本件不改既有调用行。
 *
 * 〔未命中显式失败〕既有视图未暴露「回弹中段」独立回调槽：回弹态暂只经 [rebounded]
 * 透出，视觉挂接留 TODO(R3)；不在 Adapter 内自造动画参数。
 */
class TurnHostPortAdapter(
    private val delegate: TurnHostPort,
) : TurnHostPort by delegate {

    /** 当前快照透出给视觉层；单位口径与端口一致（进度 [0,1]）。 */
    fun currentState(): TurnHostState = delegate.snapshot()

    /** 回弹标志透出：`true` = 越界回弹回原页，视觉侧据此不收白页。 */
    fun isRebounded(): Boolean = delegate.snapshot().rebounded
}
