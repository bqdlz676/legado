package io.legado.app.ui.map.build

/**
 * 存档 DataVersion 常量。
 *
 * 递增口径：存档结构发生不兼容变化时 [CURRENT] 加一；迁移入口负责把旧版升到当前版。
 * 读取端遇到高于当前的版本必须拒绝或显式降级，不得静默吞掉新字段。
 */
object DataVersion {

    /** 当前存档结构版本。 */
    const val CURRENT: Int = 1

    /** 旧版 v0：区块以坐标列表存储，无摘要字段。 */
    const val LEGACY_V0: Int = 0
}
