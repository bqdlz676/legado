package io.legado.app.help

import java.util.UUID

object IntentData {

    private val bigData: MutableMap<String, Any> = mutableMapOf()

    /**
     * 显式键存值；键由调用方控制。
     * 为什么 null 不写入：空值不覆盖既有条目，避免一次空传把已存数据清掉。
     */
    @Synchronized
    fun put(key: String, data: Any?): String {
        data?.let {
            bigData[key] = data
        }
        return key
    }

    /**
     * 自动键存值并返回键；键用 UUID 生成，快速传值互不撞键。
     * 为什么配一次性读取：取走即删，避免大数据在静态 Map 里长期滞留。
     */
    @Synchronized
    fun put(data: Any?): String {
        val key = UUID.randomUUID().toString()
        data?.let {
            bigData[key] = data
        }
        return key
    }

    /**
     * 取值后即删（一次性传递）；键为 null 或类型不符回 null。
     * 为什么取后即删：防止二次读取拿到旧数据；类型不符不抛异常，交调用方按空处理。
     */
    @Suppress("UNCHECKED_CAST")
    @Synchronized
    fun <T> get(key: String?): T? {
        if (key == null) return null
        val data = bigData[key]
        bigData.remove(key)
        return data as? T
    }
}
