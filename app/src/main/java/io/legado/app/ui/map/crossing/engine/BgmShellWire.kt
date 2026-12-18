package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.EventEntry
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * P1-5 活栈壳 BGM 接线纯口径（crossing 壳层喂入 BgmController 前的纯判定）。
 *
 * 分层定位：阶段分流 / 胜败对照 / 降级告警 / 幂等收尾全部在 [BgmController] 与
 * [PaceClassifier] 既有口径内；本对象只收口壳层易测的纯布尔判定与边沿识别，
 * 不持运行态、不调控制器、不读 Compose 状态、不反推行军 / 交战 / 胜 / 败。
 *
 * 边界：
 * - 阵营 side 透传不做归一；未绑（null）原样上交，由控制器既有告警路径留痕，壳层不静默兜底。
 * - 终局只读 `status != ONGOING`；壳层不对照胜方，胜败分流走分类器既有口径。
 * - 后台 / 用户音乐只做边沿识别，不复制控制器的 OFF 闸门与在播闸判定。
 */
internal object BgmShellWire {

    /** 遭遇战事件前缀（与 [PaceClassifier] 同一字面量口径，不另造交战旗标）。 */
    private const val CLASH_EVENT_PREFIX = "遭遇战"

    /**
     * 阵营绑定口径：透传 `host.ownSideId`；相等比较在控制器侧用 `equals`，
     * 本层不做大小写归一、不做模糊匹配。null 原样返回，交给控制器未绑降级路径。
     */
    fun sideToBind(ownSideId: String?): String? = ownSideId

    /** 终局只读判定：快照为空或进行中均不算终局；不对照胜方判胜 / 败 / 平。 */
    fun isFinished(snapshot: TurnSnapshot?): Boolean =
        snapshot != null && snapshot.status != BattleStatus.ONGOING

    /** 终局边沿：只在「进行中 → 终局」那一帧触发一次 finale 通知；重复进入不重复通知。 */
    fun shouldFinishNow(wasFinished: Boolean, finished: Boolean): Boolean =
        !wasFinished && finished

    /** 快照事件流中遭遇战条目计数（事件日志为累计尾表，供新旧帧数差分触发 duck）。 */
    fun clashCount(events: List<EventEntry>): Int =
        events.count { it.text.startsWith(CLASH_EVENT_PREFIX) }

    /** 后台停轨后回前台：只有后台确实停过轨才补一次原位恢复，未停过不重复起播。 */
    fun shouldResumeAfterBackground(stopped: Boolean): Boolean = stopped

    /** 用户音乐上下沿：起播让位、停播接管；稳态不动作。 */
    enum class MusicEdge {
        /** 稳态：无沿，不动 BGM。 */
        STEADY,

        /** 起播沿：让位给用户音乐（停轨，不改三态偏好）。 */
        YIELD,

        /** 停播沿：用户音乐停，按原阶段原位接管。 */
        RESTORE,
    }

    /** 识别用户音乐播放布尔的上下沿；只记沿，不在本层缓存播放状态。 */
    fun musicEdge(userMusic: Boolean, wasUserMusic: Boolean): MusicEdge = when {
        !wasUserMusic && userMusic -> MusicEdge.YIELD
        wasUserMusic && !userMusic -> MusicEdge.RESTORE
        else -> MusicEdge.STEADY
    }

    /** 用户音乐在播时不叠播 BGM：壳层不主动起新轨；池侧在播闸另有一层兜底。 */
    fun canPlayBgm(userMusicPlaying: Boolean): Boolean = !userMusicPlaying
}
