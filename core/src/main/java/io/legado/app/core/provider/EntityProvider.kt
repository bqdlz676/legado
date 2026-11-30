package io.legado.app.core.provider

/**
 * Provider 类接口（输入→输出，可多实现、可留空）。
 *
 * 归属理由：名物/人物查询在开源场景下可能被整体替换，也可能整体留空——
 * 接口返回可空内容，配套 [NoopEntityProvider] 返回 null，视觉侧按「没有」渲染，
 * 不崩。符合规范 §1.2「可替换 + 可留空的基本单位」。
 */
interface EntityProvider {
    /** 按名称查询名物条目；查不到返回 null（留空态）。 */
    fun query(name: String): EntityContent?
}

/** 名物条目 DTO：纯数据，不携带任何平台类型。 */
data class EntityContent(val name: String, val summary: String)

/** Noop 实现：永远返回 null，供装配缺失时占位（规范 §4.2 缺失降级）。 */
class NoopEntityProvider : EntityProvider {
    override fun query(name: String): EntityContent? = null
}
