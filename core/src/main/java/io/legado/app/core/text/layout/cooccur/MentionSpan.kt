package io.legado.app.core.text.layout.cooccur

/**
 * 实体类别：人 / 地 / 典故 / 官职 / 其他。
 *
 * 为什么先分档再谈共现：人名随从、地名随战事、典故随语境，共现语义不同；
 * 上层取关系线时按 kind 分轨，识别不清的兜底 [OTHER]，不强行归类。
 */
enum class EntityKind { PERSON, PLACE, ALLUSION, OFFICE, OTHER }

/**
 * 一次实体提及：实体标识及其在文本中的章 / 段 / 句 / 字四级定位。
 *
 * @property entityId 实体唯一标识（归一化后的名字或别名键）。
 * @property kind 实体类别，见 [EntityKind]。
 * @property chapterIndex 章序号；负值由 [create] 钳到 0。
 * @property paragraphIndex 段序号；负值钳到 0。
 * @property sentenceIndex 句序号；负值钳到 0。
 * @property charOffset 段内字偏移；负值钳到 0。
 * @property clamped 是否曾有负值被钳制：留痕供统计层回查解析异常，索引层不静默丢弃提及。
 */
data class MentionSpan(
    val entityId: String,
    val kind: EntityKind,
    val chapterIndex: Int,
    val paragraphIndex: Int,
    val sentenceIndex: Int,
    val charOffset: Int,
    val clamped: Boolean = false,
) {
    companion object {
        /**
         * 构造入口：任何一级定位为负即钳到 0，并把 [clamped] 置真。
         *
         * 为什么钳而不是拒收：断句失败、缺章回退等边界下负值会带偏分桶与排序，
         * 钳到 0 保住索引结构可工作；异常痕迹靠 [clamped] 外抛，索引层不吞掉提及。
         */
        fun create(
            entityId: String,
            kind: EntityKind,
            chapterIndex: Int,
            paragraphIndex: Int,
            sentenceIndex: Int,
            charOffset: Int,
        ): MentionSpan {
            val raw = intArrayOf(chapterIndex, paragraphIndex, sentenceIndex, charOffset)
            val clamped = raw.any { it < 0 }
            val fixed = raw.map { if (it < 0) 0 else it }
            return MentionSpan(
                entityId = entityId,
                kind = kind,
                chapterIndex = fixed[0],
                paragraphIndex = fixed[1],
                sentenceIndex = fixed[2],
                charOffset = fixed[3],
                clamped = clamped,
            )
        }
    }
}
