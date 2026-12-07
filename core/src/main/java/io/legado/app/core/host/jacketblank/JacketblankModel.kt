package io.legado.app.core.host.jacketblank

/**
 * 护封空态诊断输入。
 * coverW 封宽；bookThick 书厚；bookH 书高（整数口径，零与负值另判）；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么三项放一起：空态必须按封宽为零、书厚非法、书高为零分列兜底文案，
 * 三项齐备后才进入正常对位判定。
 */
data class JacketblankInput(
    val coverW: Int,
    val bookThick: Int,
    val bookH: Int,
    val nowMs: Long
)

/**
 * 护封空态诊断结果四态，禁 null 兜底。
 * Ready 三项齐备可套合；Degraded 预留态（本包不产出，供接线侧扩展）；
 * Empty 封宽为零或书高为零；Failed 书厚非法或书高为负。
 * 每态都带文案键与建议键，壳层只做文案翻译，不自行判断。
 */
sealed class JacketblankResult {

    /** 三项齐备：回传原始三项与正常态文案键。 */
    data class Ready(
        val coverW: Int,
        val bookThick: Int,
        val bookH: Int,
        val titleKey: String,
        val bodyKey: String,
        val nowMs: Long
    ) : JacketblankResult()

    /** 预留降级态：本包不产出，保留封闭集合完整性。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : JacketblankResult()

    /** 空态：封宽为零或书高为零，附稳定文案键与建议键。 */
    data class Empty(
        val caseKey: String,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : JacketblankResult()

    /** 非法态：书厚非法或书高为负，附案例标记与建议键。 */
    data class Failed(
        val code: Int,
        val caseKey: String,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : JacketblankResult()
}
