package io.legado.app.core.data.progsync

import io.legado.app.core.port.ClockPort

/**
 * 阅读进度云同步 · 触发点封闭集合（纯 JVM 内核）。
 *
 * 〔口径回源〕规格《落文-原文-03-阅读进度云同步》第 17–20 行「同步时机」逐条：
 *  - 读完一章自动推一次；
 *  - App 切后台推一次；
 *  - 手动下拉书架页触发。
 *
 * [wireId] 为留痕 / 日志用稳定字符串，不用枚举序号。
 */
enum class ProgSyncTrigger(val wireId: String) {

    /** 读完一章：阅读页翻到末章 / 章末时触发。 */
    CHAPTER_FINISHED("chapter_finished"),

    /** App 切后台：生命周期退到后台时触发。 */
    APP_BACKGROUND("app_background"),

    /** 书架页手动下拉刷新：用户下拉书架时触发。 */
    SHELF_PULL_REFRESH("shelf_pull_refresh"),
}

/**
 * 一次钩子调用的留痕记录；单测据此断言某触发点确实被调过、带了哪些类别。
 *
 * @param trigger 触发点
 * @param kindWire 本次请求携带的载荷类别线协议标识（按文档顺序）
 * @param at 调用时刻（epoch 毫秒，取自注入时钟）
 */
data class HookInvocation(
    val trigger: ProgSyncTrigger,
    val kindWire: List<String>,
    val at: Long,
)

/**
 * 同步钩子注册表（只发「同步请求」，不直接做 IO）。
 *
 * 〔职责边界〕钩子被三个触发点调用后：记录一次调用留痕，把上游采集好的文档编码入离线队列。
 * 本注册表**不持有传输端口、不联网、不直接上传**；真正的网络推送由队列 [ProgSyncQueue] 在
 * 排空时经传输端口完成。这样触发点在纯 JVM 单测里可被断言调用，而不依赖平台生命周期 / 网络。
 *
 * 〔接线位置后置〕阅读页章末回调、宿主生命周期 onPause、书架下拉刷新这三处 app 侧事件到本
 * 注册表 [requestSync] 的翻译，归后置接线单；本件只提供可断言的钩子入口。
 */
class ProgSyncHookRegistry(
    private val queue: ProgSyncQueue,
    private val clock: ClockPort,
) {

    private val _invocations = mutableListOf<HookInvocation>()

    /** 历次钩子调用的只读快照（按调用顺序）。 */
    val invocations: List<HookInvocation> get() = _invocations.toList()

    /**
     * 发一次同步请求：记录触发点并把文档入队。
     *
     * @param trigger 触发点
     * @param documents 本次要同步的文档；空列表也记一次触发（表示触发了但无新数据）
     */
    fun requestSync(trigger: ProgSyncTrigger, documents: List<ProgSyncDocument>) {
        _invocations.add(
            HookInvocation(
                trigger = trigger,
                kindWire = documents.map { it.kind.wireId },
                at = clock.nowMillis(),
            ),
        )
        documents.forEach { document ->
            queue.enqueue(document.kind, ProgSyncCodec.encode(document))
        }
    }
}
