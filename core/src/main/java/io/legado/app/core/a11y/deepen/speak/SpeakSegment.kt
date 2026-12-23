package io.legado.app.core.a11y.deepen.speak

/** 朗读段位：标题 / 正文 / 状态；三段按此固定顺序拼装，缺项整段跳过。 */
enum class SpeakSection { TITLE, BODY, STATUS }

/**
 * 待拼装段位（不可变）。
 *
 * 为什么段位独立成件：标题、正文、状态各自有不同的截断与气口口径；
 * 拼装层按段位角色分流，不把三段揉成一串无标记的纯文本。
 *
 * @param section 段位角色，决定拼装顺序与缺项跳过口径。
 * @param text 段位原文；纯空白视为缺项，整段跳过且不留空字。
 */
data class SpeakSegment(
    val section: SpeakSection,
    val text: String,
)
