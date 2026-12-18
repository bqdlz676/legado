package io.legado.app.core.importing

/**
 * 深链注册表端口：命中返回目标，未命中返回 null；真实路由表由上层注入。
 */
interface DeepLinkRegistry {

    /** 解析一条深链；无对应目标返回 null。 */
    fun resolve(link: String): DeepLinkTarget?
}

/**
 * 内存注册表：纯 JVM 测试与默认实现。
 *
 * 归一规则：去尾斜杠、小写后比对；上层传入的链接与表项按同一口径归一，
 * 避免尾斜杠/大小写造成假未命中。
 */
class InMemoryDeepLinkRegistry(entries: Map<String, DeepLinkTarget>) : DeepLinkRegistry {

    private val normalized: Map<String, DeepLinkTarget> = entries.mapKeys { normalize(it.key) }

    override fun resolve(link: String): DeepLinkTarget? = normalized[normalize(link)]

    private fun normalize(link: String): String =
        link.trim().removeSuffix("/").lowercase()
}
