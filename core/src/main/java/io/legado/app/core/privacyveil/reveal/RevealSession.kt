package io.legado.app.core.privacyveil.reveal

/**
 * 临时揭示会话快照（不可变纯数据）：阅览时短暂显露原文的时间窗口状态。
 *
 * 为什么用不可变快照：续期 / 关闭都产出新会话对象，旧快照不被改写；判定全部由无状态
 * [RevealManager] 基于快照与入参时刻完成，本层不读系统钟、不持可变状态，便于离线重放。
 *
 * @param openedAtMs 会话首次开启时刻（毫秒，由上层入参传入）
 * @param expiresAtMs 当前截止时刻（毫秒，续期后顺延；主动关闭时对齐到关闭时刻）
 * @param totalGrantedMs 累计授予时长（毫秒，跨多次续期累加，便于核对总揭示时长）
 * @param renewCount 已续期次数
 * @param closed 是否被主动关闭；关闭后不再接受续期
 */
data class RevealSession(
    val openedAtMs: Long,
    val expiresAtMs: Long,
    val totalGrantedMs: Long,
    val renewCount: Int,
    val closed: Boolean,
)
