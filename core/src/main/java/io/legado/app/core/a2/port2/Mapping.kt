package io.legado.app.core.a2.port2

/**
 * 一次登记的回执。
 *
 * @param conflict 目标端口已被别的源端口占用；先登记的条目原样保留，不被后到的覆盖
 * @param accepted 本次登记是否真正写入；冲突或同对重复时为 false
 */
data class MapResult(
    val conflict: Boolean,
    val accepted: Boolean,
)

/**
 * 端口映射表：源端口可一对多指向多个目标端口，目标端口同一时刻只归一个源端口。
 *
 * 冲突只看目标侧占用：后到者挤不掉先登记者；同一条 (源, 目标) 重复登记不算冲突，
 * 只回执未写入，避免重复对在冲突账里冒领一笔。
 */
class Mapping {

    private val forward = mutableMapOf<Int, MutableList<Int>>()
    private val reverse = mutableMapOf<Int, Int>()

    /** 已写入的映射条数（一对多按目标条目数计）。 */
    val size: Int
        get() = forward.values.sumOf { it.size }

    /**
     * 登记一条 source → target 映射。
     *
     * 目标已被异源占用即标 conflict 并保留先登记；同对重复回执 accepted=false 不重复入账；
     * 其余写入前向表与反向占用表。
     */
    fun register(source: Int, target: Int): MapResult {
        val existing = forward[source]
        if (existing != null && target in existing) {
            return MapResult(conflict = false, accepted = false)
        }
        val claimedBy = reverse[target]
        if (claimedBy != null && claimedBy != source) {
            return MapResult(conflict = true, accepted = false)
        }
        forward.getOrPut(source) { mutableListOf() }.add(target)
        reverse[target] = source
        return MapResult(conflict = false, accepted = true)
    }

    /** 源端口名下的全部目标端口，按登记先后排序的快照；无登记返空表。 */
    fun targetsOf(source: Int): List<Int> = forward[source]?.toList() ?: emptyList()

    /** 目标端口当前归属的源端口；未占用返 null。 */
    fun sourceOf(target: Int): Int? = reverse[target]

    /** 名下至少有一条映射的源端口清单，供平均映射数摊算。 */
    fun sources(): List<Int> = forward.keys.toList()
}
