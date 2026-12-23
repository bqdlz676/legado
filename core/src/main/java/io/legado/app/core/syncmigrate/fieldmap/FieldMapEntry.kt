package io.legado.app.core.syncmigrate.fieldmap

/**
 * 旧字段 → 新字段映射条目；可挂同义旧字段作为取值候补（纯 JVM 不可变）。
 *
 * 为什么旧/新字段名都禁空白且不许相等：空白名无法回源定位；相等等于没迁，留在表里只会让
 * 映射与取值逻辑空跑一趟。构造期拦掉，坏清单流不到快照层。
 * 为什么同义词去重且不得与主字段重名：候补名单重复会让优先序出现并列项，取值来源说不清；
 * 与主字段重名则该候补永排第二，属无效配置，建表时一并拒绝。
 *
 * @param oldField 旧版本全限定字段名（主字段）。
 * @param newField 当前版本全限定字段名。
 * @param synonyms 同义旧字段候补清单，按声明顺序即取值优先序；可为空。
 */
data class FieldMapEntry(
    val oldField: String,
    val newField: String,
    val synonyms: List<String> = emptyList(),
) {
    init {
        require(oldField.isNotBlank()) { "FieldMapEntry.oldField 禁空白: [$oldField]" }
        require(newField.isNotBlank()) { "FieldMapEntry.newField 禁空白: [$newField]" }
        require(oldField != newField) { "旧新字段不得相同: $oldField" }
        require(synonyms.all { it.isNotBlank() }) { "同义词禁空白: $synonyms" }
        require(synonyms.distinct().size == synonyms.size) { "同义词重复: $synonyms" }
        require(oldField !in synonyms && newField !in synonyms) {
            "同义词不得与主字段重名: $synonyms"
        }
    }
}
