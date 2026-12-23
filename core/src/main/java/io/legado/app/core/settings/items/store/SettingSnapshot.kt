package io.legado.app.core.settings.items.store

import io.legado.app.core.settings.items.model.SettingValue

/**
 * 全量不可变快照：版本号 + 时间戳 + 键值表（纯 JVM，零平台依赖）。
 *
 * 为什么快照要不可变：diff、迁移、回滚都以「某一时刻的全量状态」为输入；若表可被后续
 * 写入改动，两次 diff 会对不上。构造时拷贝入参 Map，对外只读不写。
 *
 * @param version 快照版本号；迁移升级时递增，不得为负。
 * @param timestampMs 生成时间戳（毫秒）；由调用方入参，本件不读系统时钟。
 * @param values 键值表；键为全限定名 `group.name`。构造即拷贝，后续改入参不影响本快照。
 */
data class SettingSnapshot(
    val version: Int,
    val timestampMs: Long,
    private val values: Map<String, SettingValue>,
) {
    init {
        require(version >= 0) { "快照版本号不得为负: $version" }
        require(timestampMs >= 0) { "时间戳不得为负: $timestampMs" }
    }

    /** 防御性拷贝：入参 Map 后续被改，本快照不受影响。 */
    private val safeValues: Map<String, SettingValue> = values.toMap()

    /** 不可变视图；对外暴露的表不持有可变引用。 */
    val entries: Map<String, SettingValue> = safeValues

    /** 取一键值；无命中返回 null，不抛异常。 */
    operator fun get(key: String): SettingValue? = safeValues[key]

    /** 全部键（快照序不保证稳定；需要排序由调用方处理）。 */
    fun keys(): Set<String> = safeValues.keys

    /** 键值条数。 */
    fun size(): Int = safeValues.size

    /** 是否含某键。 */
    fun contains(key: String): Boolean = safeValues.containsKey(key)
}
