package io.legado.app.port

import io.legado.app.core.port.Stage
import io.legado.app.core.port.TrackStagePort

/**
 * [TrackStagePort] 的 app 侧桥接实现：把切轨阶段快照接到既有音频播放通道。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/model/AudioPlay.kt:725`
 *   `fun skipTo(index: Int)` 跳章切轨入口；
 * - `AudioPlay.kt:745` `fun prev()` 上一轨入口；
 * - `AudioPlay.kt:765` `fun next()` 下一轨入口；
 * - `AudioPlay.kt:714` `fun adjustProgress(position: Int)` 轨内进度调整。
 *
 * 〔接线口径〕本 Adapter 委托端口产出阶段快照；播放通道停旧起新归既有 AudioPlay 件，
 * 本件不改既有调用行。
 *
 * 〔未命中显式失败〕既有通道切章经 `stopPlayAndGetGeneration()` 停旧轨起新轨，未暴露
 * 交叉淡入音量 / 画面过渡槽：淡入挂接留 TODO(R3)；无已核实淡入 API 前，失败态透出
 * [TrackFade.Unavailable]，不在 Adapter 内自造音量曲线或过渡动画。
 */
class TrackStagePortAdapter(
    private val delegate: TrackStagePort,
) : TrackStagePort by delegate {

    /** 当前阶段快照透出给播放层；进度 [0,1] 口径与端口一致。 */
    fun currentStage(progress: Float): Stage = delegate.stage(progress)
}
