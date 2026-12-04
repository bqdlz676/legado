package io.legado.app.core.a2.err2

/**
 * 错误统计只读快照：六类各自计数，外加兜底次数与平均消息长度。
 * 计数口径与缓存、网络快照一致：不可变一帧，上报时不读到半更新的数字。
 */
data class ErrStats(
    val network: Long,
    val parse: Long,
    val encoding: Long,
    val permission: Long,
    val storage: Long,
    val unknown: Long,
    val fallback: Long,
    val total: Long,
    val avgMessageLength: Double,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: ErrStats = ErrStats(0, 0, 0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：每个已分类错误在决策点就地递增，[snapshot] 冻结一帧对账。
 * 平均消息长度在快照时由长度总和除以条数得出；空样本返 0.0，不做除零。
 */
class ErrStatsRecorder {

    private var network = 0L
    private var parse = 0L
    private var encoding = 0L
    private var permission = 0L
    private var storage = 0L
    private var unknown = 0L
    private var fallback = 0L
    private var lengthSum = 0L
    private var recorded = 0L

    /** 记录一条已分类错误；UNKNOWN 同时计入 unknown 与 fallback（文案走兜底原文）。 */
    fun record(error: ClassifiedError) {
        when (error.category) {
            ErrorCategory.NETWORK -> network++
            ErrorCategory.PARSE -> parse++
            ErrorCategory.ENCODING -> encoding++
            ErrorCategory.PERMISSION -> permission++
            ErrorCategory.STORAGE -> storage++
            ErrorCategory.UNKNOWN -> {
                unknown++
                fallback++
            }
        }
        lengthSum += error.message.length
        recorded++
    }

    /** 取当前计数只读快照；平均长度按字符数计，空样本为 0.0。 */
    fun snapshot(): ErrStats {
        val average = if (recorded == 0L) 0.0 else lengthSum.toDouble() / recorded
        return ErrStats(
            network = network,
            parse = parse,
            encoding = encoding,
            permission = permission,
            storage = storage,
            unknown = unknown,
            fallback = fallback,
            total = recorded,
            avgMessageLength = average,
        )
    }
}
