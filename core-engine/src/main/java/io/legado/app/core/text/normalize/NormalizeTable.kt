package io.legado.app.core.text.normalize

/**
 * 注入式正字映射表：源字形 → 目标正字，附反向查询；表为空时退化为恒等，不抛异常。
 *
 * 为什么由调用方注入：字表来自 `dict/char_dict_cn.tsv` 等台账，数据侧灌表是后续单；
 * 本件只持查表 / 反查口径，不内置任何字表、不读资产文件，core 保持纯 JVM。
 *
 * 〔恒等退化〕[identity] 为 `true` 表示空表：归一器拿到空表直接原文直返，
 * 不猜默认正字、不静默映射；反查空表返回空列表。
 *
 * 〔分组口径〕[group] 标识本表归属哪一类规则（繁简 / 异体 / 避讳 / 标点），
 * 由 [NormalizeProfile] 决定该分组在当前档位是否参与归一；分组名常量归 profile。
 */
class NormalizeTable(
    entries: Map<CharSequence, CharSequence>,
    val group: String = GROUP_MAP,
) {

    /** 恒等标记：注入条目为空（或全部被空键 / 空目标滤除）时为 `true`，上层可走原文直返快路径。 */
    val identity: Boolean

    /** 有效条目数；空表为 0。 */
    val size: Int

    /** 正向查表：源键 → 目标正字；未登记返回 `null`，不回落猜测。 */
    private val forward: Map<CharSequence, CharSequence>

    /** 反向查询：目标正字 → 所有映射到它的源键（保序、可多个）；未命中返回空列表。 */
    private val reverse: Map<CharSequence, List<CharSequence>>

    /** 源键按长度降序排列：长键优先匹配，二字词不被单字键拆坏。 */
    val keysByLengthDesc: List<CharSequence>

    init {
        val fwd = LinkedHashMap<CharSequence, CharSequence>()
        for ((source, target) in entries) {
            // 空键无法定位位置；空目标属「删除字」，归剔零宽类规则管，映射表不做静默删除。
            if (source.isNotEmpty() && target.isNotEmpty()) fwd[source] = target
        }
        forward = fwd
        size = fwd.size
        identity = fwd.isEmpty()
        keysByLengthDesc = fwd.keys.sortedByDescending { it.length }.toList()

        val rev = LinkedHashMap<CharSequence, MutableList<CharSequence>>()
        for ((source, target) in fwd) {
            rev.getOrPut(target) { mutableListOf() }.add(source)
        }
        reverse = rev.mapValues { it.value.toList() }
    }

    /** 正向查表：命中返回目标正字，未命中返回 `null`（调用方保留原字）。 */
    fun lookup(source: CharSequence): CharSequence? = forward[source]

    /** 反向查询：返回所有映射到 [target] 的源键；空表 / 未命中均返回空列表。 */
    fun reverse(target: CharSequence): List<CharSequence> = reverse[target].orEmpty()

    companion object {
        /** 未分组映射的默认组名；显式分组（繁简 / 异体 / 避讳 / 标点）由 profile 常量覆盖。 */
        const val GROUP_MAP: String = "map"

        /** 空表工厂：恒等退化口径，归一器用它占位时不做任何改写。 */
        fun empty(): NormalizeTable = NormalizeTable(emptyMap())
    }
}
