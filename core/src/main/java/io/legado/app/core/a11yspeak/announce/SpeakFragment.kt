package io.legado.app.core.a11yspeak.announce

/**
 * 待朗读片段角色：决定拼装时的前缀标签与档位顺序。
 *
 * 为什么独立枚举：朗读文案要让读屏先报「这是什么」再报内容；角色只做分类，
 * 不接平台无障碍语义，纯 JVM 可单测。
 */
enum class SpeakRole {
    /** 章节 / 页面标题，播报前缀「标题」。 */
    TITLE,

    /** 正文段，无前缀标签，按原文顺序紧随标题之后。 */
    BODY,

    /** 引文 / 对话，播报前缀「引用」。 */
    QUOTE,

    /** 夹批 / 注文，播报前缀「夹批」。 */
    NOTE,

    /** 页码 / 进度块，整体排在最后。 */
    PAGE,
}

/**
 * 待朗读片段（不可变）。
 *
 * @param role 片段角色，决定前缀标签与拼装档位。
 * @param rawText 原文切片，未做数字转写与标点口头化；空白片段在拼装层跳过。
 */
data class SpeakFragment(
    val role: SpeakRole,
    val rawText: String,
)

/**
 * 拼装留痕载体：跳过角色、转写与口头化计数、时刻入参，供回放对账。
 *
 * 为什么留痕而非只留成文：上层验收要能回查哪一段被跳过、数字与标点各处理了几处；
 * 时刻由入参 `nowMs` 带入，本层不读系统钟。
 */
data class AnnounceTrace(
    /** 被跳过的空白角色，按输入顺序记录。 */
    val skippedRoles: List<SpeakRole>,
    /** 数字转写处数（连续数字串计一处）。 */
    val digitsRead: Int,
    /** 标点口头化处数。 */
    val marksVerbalized: Int,
    /** 本次拼装时刻（毫秒，入参化，禁读系统钟）。 */
    val nowMs: Long,
    /** 判定分支一句话说明。 */
    val reason: String,
)
