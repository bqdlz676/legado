package io.legado.app.core.host.gridblank

/**
 * 方格空态诊断纯数据模型（为什么这样做：格边长为零、版心非法、压深为零
 * 三种空态必须分别给不同文案键与建议键，混在一条提示里会让用户不知道
 * 该补格、补版心还是补压深；适用条件：纯 JVM 调度层，不碰平台类型，
 * 本包与 core/host 其他子包互不 import）。
 */

/**
 * 空态诊断输入。
 *
 * @property side 格边长；0 计空态，负值计 Failed。
 * @property pageWidth 版心宽；0 计空态，负值计 Failed。
 * @property pageHeight 版心高；0 计空态，负值计 Failed。
 * @property depth 压深；0 计空态，负值计 Failed。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 */
data class GridblankInput(
    val side: Int,
    val pageWidth: Int,
    val pageHeight: Int,
    val depth: Int,
    val nowMs: Long
)

/**
 * 空态诊断结果四态，禁 null。
 * Ready 装配正常文案；Degraded 格大于版心建议收缩；
 * Empty 三种空态各带原因键与建议键；Failed 输入负值拒入。
 * 每态都带 reasonKey 与 suggestionKey，壳层只做文案翻译，不自行判断。
 */
sealed class GridblankResult {

    /** 正常装配：标题键、正文键、无动作建议。 */
    data class Ready(
        val titleKey: String,
        val bodyKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : GridblankResult()

    /** 可降级处置：格大于版心，建议收缩格边长或放大版心。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : GridblankResult()

    /** 空态：边长为零 / 版心非法 / 压深为零，各带原因与建议。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : GridblankResult()

    /** 拒入：输入负值，带错误码与兜底建议。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : GridblankResult()
}
