package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.FeedbackCues
import io.legado.app.ui.map.crossing.engine.SfxCueMap
import io.legado.app.ui.map.crossing.engine.SfxCueMap.Cue
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * P2-12 推演 cue → 可播键 纯计划层（纯 JVM，不引 Compose / Android 类型）。
 *
 * 分层定位：壳层两处推进点（自动 / 手动下一步）拿到 next 快照后，本层把本回合反馈提示
 * 逐条归并到既有 [SfxCueMap] 语义，映射出可播键；null 键即刻意静音，不下发播放。
 * 播放触达、三态 / 铃声态 / 音量 / 连点去抖全部沿用既有链：`SfxPlaybackEntry.trigger`
 * → InkSoundPool.play，本层不另写闸门、不手写时间窗、不造第二套去抖。
 *
 * 边界：
 * - 只消费 [FeedbackCues.FeedbackCue.kind] 与终局 [TurnSnapshot.status]；不读 UI 状态、
 *   不持时钟、不调控制器、不改入参。
 * - 贴不上的语义返回 null（投降 / 归建 / 平局），不为贴不上硬配键；映射层不发明新键名。
 * - 界面点击音（tap / sheet / tab）不进推演 cue 链路；既有键的复用取舍以 [SfxCueMap]
 *   注释为准。
 */
internal object CuePlaybackPlan {

    /** 单条计划：cue 来源与映射后的键；[key] 为 null 表示该条刻意静音，不触发。 */
    internal data class PlannedCue(
        val cue: FeedbackCues.FeedbackCue,
        val key: String?,
    )

    /**
     * 反馈提示列表 → 逐条映射计划；null 键保留在序列中便于回源核对，播放侧按 null 跳过。
     * 输出顺序与入参 cues 一致，不排序、不去重。
     */
    fun plan(cues: List<FeedbackCues.FeedbackCue>): List<PlannedCue> =
        cues.map { PlannedCue(it, resolveKey(it)) }

    /**
     * 可直接下发播放的非空键序列（cue 顺序，null 键已剔除）；壳层逐键走既有播放链。
     */
    fun keys(cues: List<FeedbackCues.FeedbackCue>): List<String> =
        plan(cues).mapNotNull { it.key }

    /**
     * 终局快照 → 终局胜 / 负语义键；进行中、平局或快照为空返回 null。
     * 重复进入终局的边沿闸门由壳层按 prev/next 状态收口，本函数只做静态映射。
     */
    fun terminalKey(snapshot: TurnSnapshot?): String? =
        SfxCueMap.keyFor(terminalCue(snapshot)) ?: snapshot?.status?.let { SfxCueMap.keyForLabel(it.name) }

    /**
     * FeedbackCue.kind → [SfxCueMap.Cue]；贴不上归并的返回 null（静音）。
     * 取舍理由（对齐 SfxCueMap 注释口径）：
     * - [FeedbackCues.CueKind.STRENGTH_LOSS] / [FeedbackCues.CueKind.ROUTED] /
     *   [FeedbackCues.CueKind.CORPS_LOST_IN_ORDER] → [Cue.HEAVY_LOSS]：三者同属兵力折损 /
     *   出局事实，共用墨爆闷响（损兵爆墨视觉同步）；ROUTED 标签 `rout` 在映射表即归此档。
     * - [FeedbackCues.CueKind.MORALE_DROP] → [Cue.MORALE_DROP]：映射层刻意静音（渐变弱反馈，
     *   无低烈度氛围键），保留档位归属便于后续专用键入库后追加。
     * - [FeedbackCues.CueKind.CONTACT_EXPOSED] → [Cue.ENGAGE]：姿态转入暴露即接敌口径，
     *   标签 `contact` 在映射表归 ENGAGE。
     * - [FeedbackCues.CueKind.SURRENDERED]：投降与交战 / 损兵语义不同，12 键内无对应音，留空。
     * - [FeedbackCues.CueKind.CORPS_APPEARED]：归建 / 新投入不是行军推进，不挂渡口水波键，留空。
     */
    private fun cueOf(kind: FeedbackCues.CueKind): Cue? = when (kind) {
        FeedbackCues.CueKind.STRENGTH_LOSS -> Cue.HEAVY_LOSS
        FeedbackCues.CueKind.MORALE_DROP -> Cue.MORALE_DROP
        FeedbackCues.CueKind.ROUTED -> Cue.HEAVY_LOSS
        FeedbackCues.CueKind.CORPS_LOST_IN_ORDER -> Cue.HEAVY_LOSS
        FeedbackCues.CueKind.CONTACT_EXPOSED -> Cue.ENGAGE
        FeedbackCues.CueKind.SURRENDERED -> null
        FeedbackCues.CueKind.CORPS_APPEARED -> null
    }

    private fun resolveKey(cue: FeedbackCues.FeedbackCue): String? {
        val mapped = cueOf(cue.kind)
        // 枚举入口优先；回落标签串入口（kind.name 经 trim / lowercase 再匹配）；两路皆 null 即静音。
        return SfxCueMap.keyFor(mapped) ?: SfxCueMap.keyForLabel(cue.kind.name)
    }

    private fun terminalCue(snapshot: TurnSnapshot?): Cue? = when (snapshot?.status) {
        BattleStatus.VICTORY -> Cue.VICTORY
        BattleStatus.DEFEAT -> Cue.DEFEAT
        else -> null
    }
}
