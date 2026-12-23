package io.legado.app.core.dictgroup.grouping

/**
 * 分组输入模型：单条字典语料，纯 JVM 不可变值；本包不做释义加工，只透传归类所需字段。
 *
 * @param originalIndex 原始序列下标；空白剔除 / 未归类留痕凭它回源，重排后不许丢
 * @param word 词面（字 / 词）；null 或纯半角 / 全角空白在分组时剔入留痕、不占位
 * @param radical 部首；BY_RADICAL 策略归类键；空白则该策略判本条不可归类
 * @param sourceId 来源字典标识；BY_SOURCE 策略归类键；空白判不可归类
 * @param sourceRank 来源优先级码（数字小者优先）；本包只透传，组内排序由 order 包负责
 */
data class GroupRecord(
    val originalIndex: Int,
    val word: String?,
    val radical: String?,
    val sourceId: String,
    val sourceRank: Int,
)

/**
 * 单策略枚举：三选一归类口径；混合策略见 [MixedStrategy]。
 * 为什么用枚举而非布尔开关：策略口径互斥，后续只增分支不改既有，枚举穷尽便于 `when` 全覆盖。
 */
enum class GroupStrategy {
    /** 按词面首字符分组：拉丁字母归一大写，其余字符取首字符原样。 */
    BY_FIRST_CHAR,

    /** 按部首分组；部首折叠后为空的条目本策略判不可归类，交兜底桶。 */
    BY_RADICAL,

    /** 按来源字典标识分组；标识折叠后为空判不可归类，交兜底桶。 */
    BY_SOURCE,
}

/**
 * 混合策略优先级链：条目依次尝试链上策略，首个给出非空归类键的策略定桶；
 * 全链不可归类的条目进兜底桶 [DictGrouper.FALLBACK_KEY]，不丢条目、不抛异常。
 *
 * @param ordered 策略优先级序列，靠前先判；空序列等价于全链不可归类
 */
data class MixedStrategy(val ordered: List<GroupStrategy>)
