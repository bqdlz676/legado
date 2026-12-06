package io.legado.app.core.recommenddeepen.coldstart

/**
 * 冷启动兜底候选：标识 + 热度（可空）+ 入库时间戳 + 分类。纯 JVM 不可变。
 *
 * 为什么热度用可空 `Double?` 而不是 0 占位：0 是一个明确的「冷门」信号，
 * 与「热度缺失、无从判断」必须区分；缺失由评分件给中性分，不能当成真冷门压底。
 *
 * @param id 候选唯一标识；非空白，回执与留痕按此键回源。
 * @param heat 热度分，约定 [0,1]；null 表示热度缺失，评分件落中性分。
 * @param freshMs 入库 / 最近更新时间戳；由调用方注入，本包不读系统时钟。
 * @param category 分类标识；供上层分组复用，可空白。
 */
data class ColdItem(
    val id: String,
    val heat: Double?,
    val freshMs: Long,
    val category: String,
) {
    init {
        require(id.isNotBlank()) { "ColdItem.id 禁空白: [$id]" }
    }

    /** 热度是否缺失；评分件据此决定是否落中性分。 */
    fun heatMissing(): Boolean = heat == null
}
