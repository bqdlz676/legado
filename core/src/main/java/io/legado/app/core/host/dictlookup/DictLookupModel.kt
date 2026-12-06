package io.legado.app.core.host.dictlookup

/**
 * 词典查词与历史功能层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的条目、命中与匹配模式，不引用其他 host 包）。
 */

/**
 * 一条查词历史条目。
 *
 * @property word 查词词面；历史去重按大小写不敏感的词面归一键判定。
 * @property dictId 命中词典的标识；未命中时可传空串。
 * @property brief 词条摘要一句话；无摘要传空串。
 * @property seenAtMs 最近查词时刻（毫秒，由外部时钟注入）；本件不读系统时钟。
 */
data class LookupEntry(
    val word: String,
    val dictId: String,
    val brief: String,
    val seenAtMs: Long,
)

/**
 * 候选命中条目（来自词典池的一条待匹配结果）。
 *
 * @property word 词条词面。
 * @property fromDict 来源词典标识。
 * @property score 相关度评分；越高越靠前，由池侧给出。
 */
data class LookupHit(
    val word: String,
    val fromDict: String,
    val score: Int,
)

/**
 * 查词匹配模式：[Exact] 全等；[Prefix] 前缀；[Fuzzy] 包含（子串）。
 */
enum class LookupMode {
    Exact,
    Prefix,
    Fuzzy,
}
