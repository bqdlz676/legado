package io.legado.app.core.shelf.model

/**
 * 书架领域条目：书架领域层唯一对外的数据形态，纯 JVM Kotlin，不引用 android / androidx /
 * 协程 / IO / 日志 / 时间 / 随机 / 数据库任何类型。
 *
 * 〔纯函数边界〕
 * - 本类只是不可变数据载体；[normalized] 是无副作用的归一纯函数，同一输入两次调用逐位一致。
 * - 与 UI 的边界：本层不知道 View / Adapter / 手势的存在；UI 只消费本类字段做渲染，
 *   再把手势回译成 upsert / remove / query 调用，不把视图状态写进本类。
 * - 为什么不持协程：领域数据的读写由注入的 store 接口在同步方法里完成；异步编排
 *   （线程池、加载态、节流）属于外层接入层，内核不记忆调度状态。
 *
 * @param id 稳定条目标识；同书跨分组、跨刷新保持不变
 * @param title 书名原文；空白交由 [normalized] 兜底
 * @param author 作者原文
 * @param group 阅读状态分组；由 [ShelfGroup] 规则推导，不直接信任外部写入
 * @param progress 阅读进度，口径区间 [0,1]；越界由 [normalized] 夹回
 * @param unread 未读数；负值由 [normalized] 归 0
 * @param lastReadAt 最近阅读时间戳（毫秒，历元由外层定义）；本层不解释、不生成时间
 * @param sizeBytes 条目体积（字节）；用于按体积排序与统计
 * @param sourceId 来源标识；本层只透传，不解析来源结构
 */
data class ShelfBook(
    val id: String,
    val title: String,
    val author: String,
    val group: ShelfGroup,
    val progress: Float,
    val unread: Int,
    val lastReadAt: Long,
    val sizeBytes: Long,
    val sourceId: String,
) {

    /**
     * 归一：返回进度夹 [0,1]、未读负值归 0、空白标题兜底为「未命名」的新条目；其余字段原样保留。
     *
     * 为什么归一放在内核而不是写入侧：任何入口（导入、同步、UI 编辑）落库前都过这里，
     * 避免脏进度、负未读在多个调用方各写一遍口径。NaN 进度按不可信输入归 0f。
     */
    fun normalized(): ShelfBook {
        val safeProgress = when {
            progress.isNaN() -> 0f
            progress < 0f -> 0f
            progress > 1f -> 1f
            else -> progress
        }
        val safeUnread = if (unread < 0) 0 else unread
        val safeTitle = if (title.trim().isEmpty()) FALLBACK_TITLE else title
        return copy(progress = safeProgress, unread = safeUnread, title = safeTitle)
    }

    private companion object {
        /** 空白标题兜底文案；固定常量，供单测逐字断言。 */
        const val FALLBACK_TITLE: String = "未命名"
    }
}
