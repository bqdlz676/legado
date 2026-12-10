package io.legado.app.port

import io.legado.app.core.port.FoldHostPort
import io.legado.app.core.port.FoldHostState

/**
 * [FoldHostPort] 的 app 侧桥接实现：把掀角快照接到既有 PeelSpring 视图通道。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/ui/book/read/ink/VerticalPageView.kt:100`
 *   `peelSpring = PeelSpring(stiffness, dampingRatio)` 弹簧装配；
 * - `VerticalPageView.kt:389` `val corner = w * InkTokens.PEEL_CORNER_FRACTION` 角点；
 * - `VerticalPageView.kt:391` `val peel = corner * progress` 折起量；
 * - `VerticalPageView.kt:470` `peelProgress = peelSpring.update(dtSec)` 帧推进；
 * - `app/src/main/java/io/legado/app/ui/book/read/ink/PeelSpring.kt:31`
 *   `class PeelSpring` 二阶弹簧积分器本体（对照件，不改其签名）。
 *
 * 〔接线口径〕本 Adapter 委托端口灌入角点 / 幅度并透出快照；掀角与翻页共用同一手势流，
 * flowId 由 Host 端同一触摸序列给出。弹簧物理参数归既有 PeelSpring / InkTokens，
 * 本件不自造刚度 / 阻尼比；既有调用行不改。
 *
 * 〔未命中显式失败〕既有视图未暴露「角点切换」独立入口：非右下角角点暂只经 [corner]
 * 透出，视觉挂接留 TODO(R3)；不在 Adapter 内自造角点几何。
 */
class FoldHostPortAdapter(
    private val delegate: FoldHostPort,
) : FoldHostPort by delegate {

    /** 当前掀角快照透出给视觉层；幅度口径与端口一致（[0,1]）。 */
    fun currentState(): FoldHostState = delegate.snapshot()

    /** 共享手势流标识透出；与 FU-213 翻页快照取同一 flowId 比对一致性。 */
    fun sharedFlowId(): String = delegate.snapshot().flowId
}
