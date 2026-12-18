package io.legado.app.core.importing

/**
 * 内存落库实现：供纯 JVM 单测断言记录写入与回滚。
 *
 * [failNextSave] 注入下一次写入失败，验证管道回滚不崩；不用于生产接线。
 */
class InMemoryImportStorage : ImportStoragePort {

    private val records = LinkedHashMap<String, IngestRecord>()
    private var nextId = 1L

    /** 置位后下一次 [save] 抛异常并自动复位，模拟落库端口故障。 */
    var failNextSave: Boolean = false

    override fun findByFingerprint(fingerprint: String): IngestRecord? =
        records.values.firstOrNull { it.fingerprint == fingerprint }

    override fun save(record: IngestRecord): String {
        if (failNextSave) {
            failNextSave = false
            throw IllegalStateException("storage write failed (injected)")
        }
        val id = record.id.ifBlank { "import-${nextId++}" }
        records[id] = record.copy(id = id)
        return id
    }

    override fun remove(entryId: String) {
        records.remove(entryId)
    }

    /** 当前落库快照，供测试断言条数与内容。 */
    fun snapshot(): List<IngestRecord> = records.values.toList()
}
