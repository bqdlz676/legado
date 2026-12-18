package io.legado.app.core.world

/**
 * 知识卡只读内容：标题 + 要点列表（MAP-STATE-01 消费者之一）。
 *
 * 不可变：产出后字段全 `val`；装配层不得回写要点列表。
 */
data class KnowledgeCard(
    /** 卡片标题：选中对象名优先，未选中回落「季·天气」口径。 */
    val title: String,
    /** 卡片要点；缺数据时仍有季节 / 天气 / 时刻保底条目，不留空卡。 */
    val points: List<String>,
)

/**
 * 知识卡侧只读查询：按当前季节 / 天气 / 时刻 / 选中对象从同一份快照派生卡片内容。
 *
 * 为什么不直连人物志 / 地点志：KNOW-TRIO-01 的条目装配由内容包层负责；本查询只做
 * 「快照状态 → 卡片标题与要点口径」的纯派生，对象条目缺位时回落到季节天气保底，不抛穿透。
 */
class KnowledgeCardQuery(
    private val snapshot: WorldSnapshot,
) {
    /** 产出当前快照对应的知识卡；要点至少含季节 / 天气 / 时刻三条保底。 */
    fun card(): KnowledgeCard {
        val selected = snapshot.selectedObjectId?.takeIf { it.isNotBlank() }
        val title = selected ?: "${snapshot.season.label}季·${snapshot.weather.label}"

        val points = buildList {
            add("季节：${snapshot.season.label}")
            add("天气：${snapshot.weather.label}")
            add("时刻：${timeBandLabel(snapshot.timeOfDay)}")
            val flora = snapshot.preset.floraTokens.map { it.label }
            if (flora.isNotEmpty()) add("物象：${flora.joinToString("、")}")
            if (selected != null) add("选中：$selected")
        }
        return KnowledgeCard(title = title, points = points)
    }

    /** 时刻分段直显名：晨 / 昼 / 暮 / 夜；纯派生，不读系统时钟。 */
    private fun timeBandLabel(timeOfDay: Double): String = when (timeOfDay) {
        in 5.0..9.0 -> "晨"
        in 9.0..17.0 -> "昼"
        in 17.0..20.0 -> "暮"
        else -> "夜"
    }
}
