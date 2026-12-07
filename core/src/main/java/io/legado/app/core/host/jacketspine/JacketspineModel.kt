package io.legado.app.core.host.jacketspine

/**
 * 书脊压脊诊断输入。
 * spineW 书脊宽；paperT 单张纸厚（整数口径，零与负值另判，作除数先判零）；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么两项放一起：脊宽余量与脊线偏移，由脊宽对折纸预留铰条后算出，
 * 单看脊宽判不出要不要压线。
 */
data class JacketspineInput(
    val spineW: Int,
    val paperT: Int,
    val nowMs: Long
)

/**
 * 书脊诊断结果四态，禁 null 兜底。
 * Ready 脊宽余量充足；Degraded 余量偏紧需压脊线；
 * Empty 脊宽为零；Failed 脊宽为负或纸厚为零/为负。
 * 每态都带文案键与建议键，壳层只做文案翻译，不自行判断。
 */
sealed class JacketspineResult {

    /** 余量充足：折算张数、余量与脊线偏移随结果回传。 */
    data class Ready(
        val sheets: Int,
        val spare: Int,
        val lineOffset: Int,
        val titleKey: String,
        val bodyKey: String,
        val nowMs: Long
    ) : JacketspineResult()

    /** 余量偏紧：建议沿偏移量压脊线。 */
    data class Degraded(
        val sheets: Int,
        val spare: Int,
        val lineOffset: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : JacketspineResult()

    /** 空态：脊宽为零，无可压脊线的基准。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : JacketspineResult()

    /** 非法态：脊宽为负或纸厚非法，宿主不做折算。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : JacketspineResult()
}
