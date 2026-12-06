package io.legado.app.core.host.bookdetail.model

/**
 * 书籍详情·元信息快照（不可变，外部只读）。
 *
 * 为什么这样做：把来源、分类、连载状态、更新时间与简介原文从概要里拆出，
 * 缺失字段一律记 null，避免在数据层塞占位串，占位口径统一留给组装层。
 * 适用条件：纯 JVM；[updatedAtMs] 为 epoch 毫秒，本件不读系统钟。
 *
 * @property source 来源（书源名）；null 或纯空白视为缺失。
 * @property category 分类（多个分类由上游拼成串）；null 或纯空白视为缺失。
 * @property status 连载状态原始串（如「连载中」「已完结」）；null 或纯空白视为缺失。
 * @property updatedAtMs 最近更新时间戳（epoch ms）；null 视为缺失，<0 也按缺失口径处理。
 * @property intro 简介原文；null 或纯空白视为缺失。
 */
data class BookMeta(
    val source: String?,
    val category: String?,
    val status: String?,
    val updatedAtMs: Long?,
    val intro: String?,
)
