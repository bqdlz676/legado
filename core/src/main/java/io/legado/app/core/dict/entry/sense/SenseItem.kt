package io.legado.app.core.dict.entry.sense

/**
 * 义项排序包的原始义项输入（纯 JVM 不可变值）。
 *
 * 〔分工边界〕本件只承载单条义项的原始字段；词性归并、常用度 / 来源优先级排序、
 * 归一去重都在 [SenseOrderer] 内完成，本类不做加工。
 *
 * @param originalIndex 在原始义项序列中的下标；空白剔除 / 重复去重留痕都凭它回源，重排后不许丢
 * @param text 义项正文；`null` 或全空白按空白条目剔除并留痕
 * @param posTag 词性原始标记（如 `n` / `v` / `名词` / `动词`）；`null` 或未识别归 [SensePos.OTHER] 末档
 * @param frequency 常用度；数字大者排前；负值在排序前钳为 0，避免脏数据把常用义压到末位
 * @param sourceRank 来源优先级码：数字小者排前；负值钳为 `Int.MAX_VALUE`，视同最低优先级
 */
data class SenseItem(
    val originalIndex: Int,
    val text: String?,
    val posTag: String?,
    val frequency: Int,
    val sourceRank: Int,
)

/**
 * 词性档位四档；[rank] 即排序优先级，数字小者排前。枚举集中一处，词性增减只改本件。
 *
 * 〔口径〕名词 → 动词 → 形容词 → 副词 → 其他 / 未知；未知词性不猜意图，落 [OTHER] 末档。
 */
enum class SensePos(val rank: Int) {

    /** 名词：档 0，最优先展示。 */
    NOUN(0),

    /** 动词：档 1。 */
    VERB(1),

    /** 形容词：档 2。 */
    ADJECTIVE(2),

    /** 副词：档 3。 */
    ADVERB(3),

    /** 其他 / 未识别词性：档 4，排在最后；不隐藏、不降级。 */
    OTHER(4);

    public companion object {

        /**
         * 词性标记 → 枚举。识别中英常见写法；`null`、空白、未识别一律返 [OTHER]，
         * 由排序件按末档处理，不抛异常、不猜成名词。
         */
        fun fromTag(tag: String?): SensePos {
            if (tag == null) return OTHER
            return when (tag.trim().lowercase()) {
                "n", "名词", "名" -> NOUN
                "v", "动词", "动" -> VERB
                "a", "adj", "形容词", "形" -> ADJECTIVE
                "d", "adv", "副词", "副" -> ADVERB
                else -> OTHER
            }
        }
    }
}
