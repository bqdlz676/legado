package io.legado.app.core.metaclean.report

/**
 * 清洗配额闸门：达到配额即停止继续处理，防止坏数据拖垮整批任务。
 * quota<=0 视为不限额，避免把“未配置配额”误判成“配额为 0 一条都不做”。
 */
object CleanQuota {

    /** 已处理 processed 条；quota 为正数时 processed>=quota 停止，非正数恒不停止。 */
    fun shouldStop(processed: Int, quota: Int): Boolean = quota > 0 && processed >= quota
}
