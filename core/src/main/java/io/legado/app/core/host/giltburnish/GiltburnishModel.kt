package io.legado.app.core.host.giltburnish

/**
 * 刷金打磨输入（纯 JVM 整数，不持有平台类型）。
 *
 * 为什么这样做：反射强度只由「打磨压力 × 当前光泽度」两个整数决定，
 * 时间戳由调用方带入，Host 不取系统时钟；本包与其他 host 子目录互不 import。
 *
 * @property pressure 打磨压力，合法区间 [0, 1000]。
 * @property gloss 当前光泽度，合法区间 [0, 1000]。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不另取时钟。
 */
data class BurnishInput(
    val pressure: Int,
    val gloss: Int,
    val nowMs: Long,
)

/**
 * 打磨测算快照（不可变，外部只读；全部为整数口径）。
 *
 * @property pressure 归一化之后的压力。
 * @property gloss 归一化之后的光泽度。
 * @property reflect 反射强度 = 压力 × 光泽度 / 1000（整数除法）。
 * @property met 反射强度达到达标阈值 700 时为 true。
 * @property suggestedPressure 达标沿用当前压力；未达标给出补足压力，封顶 1000。
 * @property avgPerUnit 单位压力反射贡献 = 反射强度 / 压力；压力为 0 时恒 0。
 */
data class BurnishSnapshot(
    val pressure: Int,
    val gloss: Int,
    val reflect: Int,
    val met: Boolean,
    val suggestedPressure: Int,
    val avgPerUnit: Int,
)

/**
 * 打磨诊断四态封闭集合：Ready / Degraded / Empty / Failed，禁 null 兜底。
 *
 * - Ready：压力合法且反射达标。
 * - Degraded：输入越界被钳制，或反射未达标但给出建议压力。
 * - Empty：压力为 0，尚未开工，没有可测算的打磨对象。
 * - Failed：压力或光泽度为负，携带错误码与文案键。
 */
sealed class BurnishResult {

    /** 测算通过：反射达标，快照完整。 */
    data class Ready(
        val snapshot: BurnishSnapshot,
        val nowMs: Long,
    ) : BurnishResult()

    /** 降级：越界钳制或未达标，壳层按建议键渲染动作。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val snapshot: BurnishSnapshot,
        val nowMs: Long,
    ) : BurnishResult()

    /** 空态：压力为 0，只回文案与建议。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : BurnishResult()

    /** 失败：负值非法，携带错误码，不产出快照。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : BurnishResult()
}
