package io.legado.app.core.host.giltedge

/**
 * 书口刷金输入（纯 JVM 整数，不持有平台类型）。
 *
 * 为什么这样做：刷金耗金只由「书厚 × 遍数」两个整数决定，时间戳由调用方带入，
 * Host 不取系统时钟，便于离线复算；本包与其他 host 子目录互不 import。
 *
 * @property thickness 书厚（厚度单位，非负整数）。
 * @property passes 刷金遍数（非负整数）。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不另取时钟。
 */
data class EdgeInput(
    val thickness: Int,
    val passes: Int,
    val nowMs: Long,
)

/**
 * 刷金测算快照（不可变，外部只读；全部为整数口径）。
 *
 * @property thickness 归一化之后的书厚。
 * @property passes 归一化之后的遍数。
 * @property perPassGold 每遍耗金量（整数金箔单位）。
 * @property totalGold 总耗金量 = 每遍耗金 × 遍数。
 * @property requiredPasses 覆盖当前书厚所需的最少遍数（向上取整）。
 * @property avgGoldPerMm 每厚度单位平均耗金 = 总耗 / 书厚；书厚为 0 时恒 0。
 * @property needTouchUp 遍数不足所需最少遍数时为 true，建议补刷。
 */
data class EdgeSnapshot(
    val thickness: Int,
    val passes: Int,
    val perPassGold: Int,
    val totalGold: Int,
    val requiredPasses: Int,
    val avgGoldPerMm: Int,
    val needTouchUp: Boolean,
)

/**
 * 刷金诊断四态封闭集合：Ready / Degraded / Empty / Failed，禁 null 兜底。
 *
 * - Ready：输入合法且遍数充足，快照可用。
 * - Degraded：输入越界被钳制，或遍数不足需要补刷；仍带快照与建议键。
 * - Empty：书厚为 0 或遍数为 0，没有可测算的对象。
 * - Failed：书厚或遍数为负，携带错误码与文案键。
 */
sealed class EdgeResult {

    /** 测算通过：遍数充足，快照完整。 */
    data class Ready(
        val snapshot: EdgeSnapshot,
        val nowMs: Long,
    ) : EdgeResult()

    /** 降级：越界钳制或建议补刷，壳层按建议键渲染动作。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val snapshot: EdgeSnapshot,
        val nowMs: Long,
    ) : EdgeResult()

    /** 空态：书厚为 0 或遍数为 0，只回文案与建议。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : EdgeResult()

    /** 失败：负值非法，携带错误码，不产出快照。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : EdgeResult()
}
