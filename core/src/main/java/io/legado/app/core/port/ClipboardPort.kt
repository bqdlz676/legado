package io.legado.app.core.port

/**
 * 剪贴板端口（副作用端口，实现可换）。
 *
 * 为什么需要它：复制条文 / 人名 / 地名到剪贴板是阅读侧常见动作；功能逻辑一旦直调平台
 * `ClipboardManager`，纯 JVM 测试无法读取内容做断言。本端口把「读 / 写剪贴板文本」抽象
 * 出去：生产实现接平台剪贴板，测试实现落内存变量。
 *
 * 谁消费它：core 内提供复制动作的编排器官；消费方只传字符串，不感知剪贴板权限与平台
 * 标记（是否可被其他应用读取由生产实现层策略决定）。
 *
 * 边界：只承载纯文本，不承载富文本 / 图片 / 粘板项；读不到返回 `null`；写空串视为
 * 清空，不抛异常。零平台包依赖（不引用任何平台 / ui 包）。
 */
interface ClipboardPort {

    /** 读当前剪贴板文本；无内容 / 非文本内容返回 `null`。 */
    fun readText(): String?

    /** 写入文本；空串表示清空剪贴板。 */
    fun writeText(text: String)
}

/**
 * 内存假实现：单个内存槽位，供别的器官写单测时注入。
 *
 * 为什么单槽位而不是历史栈：平台剪贴板语义本身就是「当前一份内容」，假实现对齐该语义，
 * 不额外扩出剪贴板历史能力（历史归产品层，不进端口契约）。
 */
class FakeClipboardPort : ClipboardPort {

    private var slot: String? = null

    override fun readText(): String? = slot

    override fun writeText(text: String) {
        slot = text.ifEmpty { null }
    }
}
