package io.legado.app.core.audiobridge.cue

/**
 * 音效触发类别（纯 JVM 枚举）。
 *
 * 为什么存在：翻页、章节切换、达标三类音效各自有独立触发条件与冷却档位；枚举封闭
 * 取值，规则表按类别索引，避免用字符串裸传导致拼写漂移。
 */
enum class CueKind {

    /** 翻页音效：阅读翻到下一页时触发。 */
    PAGE_FLIP,

    /** 章节切换音效：朗读 / 阅读跨章时触发。 */
    CHAPTER_CHANGE,

    /** 达标音效：阅读目标达成时触发。 */
    GOAL_MET,
}
