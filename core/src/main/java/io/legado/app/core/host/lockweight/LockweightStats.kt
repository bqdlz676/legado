package io.legado.app.core.host.lockweight

/**
 * 压深测算结果。
 *
 * convexHeight：纸厚扣除压深后留存的凸高，压深超纸厚时夹到零；
 * punchedThrough：压深大于纸厚五分之三时判定为压穿；
 * suggestedDepth：安全压深上限，取纸厚五分之三（向下取整）；
 * safeMargin：建议压深与现压深之差，压穿时为负。
 */
data class LockweightStats(
    val convexHeight: Int,
    val punchedThrough: Boolean,
    val suggestedDepth: Int,
    val safeMargin: Int
)
