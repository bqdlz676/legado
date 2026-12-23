package io.legado.app.core.recoreason.why

/**
 * 推荐理由句式模板：带占位槽的静态句式。纯 JVM 不可变，零平台依赖。
 *
 * 为什么模板与填参分两件：句式文案由上层配置维护，填参是纯函数；模板缺参时的
 * 兜底口径集中在填参件收口，避免每条句式里各自写死兜底词。
 *
 * 占位槽语法：`{key}`，key 取英文 / 数字 / 下划线；未被参数表命中的槽位由
 * [WhyFiller] 填中性兜底词，不在最终文案里残留 `{}` 标记。
 *
 * @param templateId 模板唯一标识；非空白，回执与留痕按此键回源。
 * @param text 句式原文，槽位形如 `{tag}`；非空白。
 * @param slots 声明的槽位键集合；供上层校验必填槽位，渲染以 text 实际扫描为准。
 */
data class WhyTemplate(
    val templateId: String,
    val text: String,
    val slots: Set<String>,
) {
    init {
        // 空白 id 无法在回执中回源定位模板，构造期拒绝；与既有候选键同口径。
        require(templateId.isNotBlank()) { "WhyTemplate.templateId 禁空白: [$templateId]" }
        require(text.isNotBlank()) { "WhyTemplate.text 禁空白" }
    }

    /** 槽位键是否在模板声明内；仅供上层预检，不影响填参件渲染。 */
    fun hasSlot(key: String): Boolean = slots.contains(key)
}
