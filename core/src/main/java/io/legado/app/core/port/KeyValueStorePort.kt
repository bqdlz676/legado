package io.legado.app.core.port

/**
 * 持久化键值端口（副作用端口，实现可换）。
 *
 * 为什么需要它：偏好、阅读进度、书架标记等需要跨会话留存的数据，功能逻辑一旦直调
 * `SharedPreferences` 或平台文件 API，就无法在纯 JVM 测试里装配（平台句柄不存在）。
 * 本端口只约定「字符串键 → 字符串值」的最小存取面：生产实现落平台持久化，测试实现落
 * 内存表。
 *
 * 谁消费它：core 内需要记忆用户选择 / 进度的策略与 reducer；消费方不感知底层是
 * SharedPreferences、DataStore 还是内存表。
 *
 * 边界：值类型只支持字符串（结构化值由上层序列化成字符串再写入）；不提供批量事务、
 * 不提供观察者订阅；读不到返回 `null`，不抛异常。零平台包依赖（不引用任何平台 / ui 包）。
 */
interface KeyValueStorePort {

    /** 按键读字符串；不存在或已删除返回 `null`。 */
    fun getString(key: String): String?

    /** 写入 / 覆盖一个字符串值；键为空串时由实现层忽略，不抛异常。 */
    fun putString(key: String, value: String)

    /** 删除一个键；键不存在时为静默空操作。 */
    fun remove(key: String)

    /** 列出当前全部键的快照；无键返回空集合。 */
    fun keys(): Set<String>
}

/**
 * 内存假实现：线程安全的内存哈希表，供别的器官写单测时注入。
 *
 * 为什么用 `synchronizedMap`：并发用例下多个测试线程同时读写时，表内部不出现撕裂；
 * 它不落盘，测试结束即随实例回收。生产装配由接线层提供持久化实现。
 */
class FakeKeyValueStorePort : KeyValueStorePort {

    private val delegate: MutableMap<String, String> =
        java.util.Collections.synchronizedMap(LinkedHashMap())

    override fun getString(key: String): String? = delegate[key]

    override fun putString(key: String, value: String) {
        if (key.isEmpty()) return
        delegate[key] = value
    }

    override fun remove(key: String) {
        delegate.remove(key)
    }

    override fun keys(): Set<String> = synchronized(delegate) {
        return@synchronized delegate.keys.toSet()
    }
}
