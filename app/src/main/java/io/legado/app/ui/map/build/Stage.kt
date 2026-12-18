package io.legado.app.ui.map.build

/**
 * 生成流水线五阶段，顺序固定不可乱序。
 *
 * 顺序对应规格 MAP-BUILD-01：地形 → 群系 → 特征与结构 → 天空光照 → 标记与交互物。
 * 后一阶段读前一阶段产物，阶段错位会导致群系无根、结构悬空，故顺序由枚举 ORDER 唯一固定。
 */
enum class Stage(val id: String, val label: String) {
    TERRAIN("terrain", "地形"),
    BIOME("biome", "群系"),
    FEATURES_STRUCTURES("features_structures", "特征与结构"),
    SKY_LIGHT("sky_light", "天空光照"),
    MARKERS_INTERACTABLES("markers_interactables", "标记与交互物");

    companion object {
        /** 固定阶段序列；管线与断言都从这里取序，禁止另排。 */
        val ORDER: List<Stage> = values().toList()

        /** 按 id 反查；未知 id 返回 null（坏数据兜底，不抛穿透）。 */
        fun byId(id: String): Stage? = ORDER.firstOrNull { it.id == id }
    }
}
