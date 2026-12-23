package io.legado.app.core.settings.store

/**
 * 内存实现的 [SettingsStore]：不承诺线程安全（纯 JVM 单线程接线用）。
 *
 * read 返回不可变副本，外部拿到的 Map 改动不会回灌内部快照；写入时也拷一份，隔断调用方
 * 后续对入参 Map 的修改，保证内部状态只能经 [write] 整体替换。
 */
class InMemorySettingsStore(initial: Map<String, String> = emptyMap()) : SettingsStore {

    private var snapshot: Map<String, String> = initial.toMap()

    override fun read(): Map<String, String> =
        java.util.Collections.unmodifiableMap(snapshot.toMap())

    override fun write(values: Map<String, String>) {
        snapshot = values.toMap()
    }
}
