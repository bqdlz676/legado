package io.legado.app.core.host.giltblank

/**
 * 刷金空态诊断输入（纯 JVM 整数，不持有平台类型）。
 *
 * 为什么三种空态一起判：书厚为 0、遍数为 0、压力非法要分别给不同文案与建议，
 * 混在一个提示里会让用户不知道该补板、补遍数还是换压力。时间戳由入参带入，
 * 宿主不取系统时钟；本包与其他 host 子目录互不 import。
 *
 * @property thickness 书厚（厚度单位，非负整数）。
 * @property passes 刷金遍数（非负整数）。
 * @property pressure 打磨压力，合法区间 [0, 1000]。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不另取时钟。
 */
data class BlankInput(
    val thickness: Int,
    val passes: Int,
    val pressure: Int,
    val nowMs: Long,
)

/**
 * 空态诊断结果四态，禁 null。
 *
 * - Ready：装配正常，给出正常文案键；壳层只做文案翻译，不自行判断。
 * - Degraded：书厚或遍数超出上限，建议减量复核。
 * - Empty：书厚为 0 或遍数为 0，分别给空态文案与引导建议。
 * - Failed：压力非法（越界或负值），携带错误码、文案键与建议。
 *
 * 每态都带 reasonKey 与 suggestionKey，空态与失败态必须有可执行建议。
 */
sealed class BlankResult {

    /** 装配正常：标题键 / 正文键 / 无动作建议。 */
    data class Ready(
        val titleKey: String,
        val bodyKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : BlankResult()

    /** 降级：输入超上限，建议减量复核。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : BlankResult()

    /** 空态：书厚为 0 或遍数为 0。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : BlankResult()

    /** 失败：压力非法，携带错误码。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : BlankResult()
}
