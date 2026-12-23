package io.legado.app.ui.map.replay

import io.legado.app.ui.map.pack.SceneReturnAnchor

/**
 * MAP-REPLAY-01 · 回放退出回原文与状态断言契约（纯 JVM）。
 *
 * 〔口径〕回放全流程可暂停 / 退出；退出必须带回原文锚点（章节 + 段落位置），由阅读侧回填进度；
 * 回放数据缺失时入口置灰不假点（[entryEnabled] = false）。
 *
 * 〔复用轨道〕镜头 / 天气 / 光照 / 标记 / 文字卡五类轨道的复用登记在此收口；
 * 未接入的轨道标 false，渲染层不得谎称已复用。
 */
data class ReplayTrackReuse(
    val camera: Boolean = false,
    val weather: Boolean = false,
    val light: Boolean = false,
    val marker: Boolean = true,
    val infoCard: Boolean = true,
)

/** 回放播放态。 */
enum class ReplayPlayState { IDLE, PLAYING, PAUSED, FINISHED }

class ReplayReturnContract(
    /** 回放数据是否齐备；缺失时入口置灰。 */
    val dataAvailable: Boolean,
) {
    private var anchor: SceneReturnAnchor? = null
    private var state: ReplayPlayState = ReplayPlayState.IDLE
    private var currentTurn: Double = 0.0

    /** 进入回放时登记回原文锚点。 */
    fun enter(anchor: SceneReturnAnchor) {
        this.anchor = anchor
        state = ReplayPlayState.PLAYING
    }

    /** 退出回放：返回原文锚点；未登记返回 null，宿主按回章节首兜底。 */
    fun exit(): SceneReturnAnchor? {
        val result = anchor
        state = ReplayPlayState.IDLE
        anchor = null
        return result
    }

    fun pause() {
        if (state == ReplayPlayState.PLAYING) state = ReplayPlayState.PAUSED
    }

    fun resume() {
        if (state == ReplayPlayState.PAUSED) state = ReplayPlayState.PLAYING
    }

    /** seek 到指定回合；记录当前回合供断言。 */
    fun seek(turn: Double) {
        currentTurn = turn.coerceAtLeast(0.0)
    }

    /** 当前播放态只读。 */
    fun playState(): ReplayPlayState = state

    /** 当前回合只读。 */
    fun currentTurn(): Double = currentTurn

    /** 入口是否可点：数据齐备才可进入；缺数据置灰，不假点。 */
    fun entryEnabled(): Boolean = dataAvailable

    /** 轨道复用登记；由渲染宿主回填实际复用情况。 */
    var tracks: ReplayTrackReuse = ReplayTrackReuse()
}
