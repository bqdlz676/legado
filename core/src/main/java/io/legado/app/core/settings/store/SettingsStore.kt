package io.legado.app.core.settings.store

/**
 * 偏好持久化抽象：只负责字符串键值对的读与写，不含序列化、不含同步、不含业务校验。
 *
 * 为什么值类型统一用 String：落库与跨设备传输的最稳形态是字符串，类型解释（Float / Boolean /
 * Int）归编解码层 [SettingsCodec]；换存储后端（内存 / 文件 / 云端）时本接口不动。
 */
interface SettingsStore {

    /** 读取当前全部键值；返回内容不被后续写入影响（实现方给副本）。 */
    fun read(): Map<String, String>

    /** 整体覆盖写入；调用方传入的 Map 不应被本接口后续修改。 */
    fun write(values: Map<String, String>)
}
