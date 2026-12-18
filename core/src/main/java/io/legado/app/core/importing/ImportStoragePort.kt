package io.legado.app.core.importing

/**
 * 落库端口（纯 JVM 抽象）。
 *
 * 真实书架由上层实现；测试用内存实现断言记录写入、重复标记与回滚。
 * 端口只暴露判重、写入、回滚三个动作，不带走任何平台类型。
 */
interface ImportStoragePort {

    /** 按指纹查已有记录；无则返回 null。 */
    fun findByFingerprint(fingerprint: String): IngestRecord?

    /**
     * 写入记录，返回分配的条目 id。
     * 写入失败抛异常，由管道兜底回滚，不在端口内吞掉。
     */
    fun save(record: IngestRecord): String

    /** 回滚/删除：best-effort，条目不存在即静默。 */
    fun remove(entryId: String)
}
