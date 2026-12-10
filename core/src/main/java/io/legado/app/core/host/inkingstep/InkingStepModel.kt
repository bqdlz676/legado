package io.legado.app.core.host.inkingstep

/**
 * 刷印阶段（step）数据模型。
 * 口径：把一次刷印操作切为上墨/覆纸/刷印/揭纸/晾干五阶；墨量与压力各分四档，
 * 落阶判定只依据纯数值，不依赖车间计时器或系统钟。
 */

/** 墨量四档：干墨、薄墨、匀墨、饱墨；档位边界在 Host 内写死，模型只承载枚举。 */
enum class InkTier(val label: String) {
    DRY("干墨"),
    THIN("薄墨"),
    EVEN("匀墨"),
    RICH("饱墨")
}

/** 压力四档：轻压、匀压、重压、极重压；与墨量档位交叉决定落阶。 */
enum class PressureTier(val label: String) {
    LIGHT("轻压"),
    MEDIUM("匀压"),
    HEAVY("重压"),
    EXTREME("极重压")
}

/** 刷印五阶，code 即工序顺序号，便于台账按工序排布人手与工位。 */
enum class PrintStage(val code: Int, val label: String) {
    INKING(1, "上墨"),
    COVERING(2, "覆纸"),
    BRUSHING(3, "刷印"),
    PEELING(4, "揭纸"),
    DRYING(5, "晾干")
}

/** 单次采样：ink 为墨量读数（0–100 口径），pressure 为压力读数（0–100 口径）。 */
data class InkingStepSample(
    val ink: Double,
    val pressure: Double
)

/**
 * 落阶结果。errorCode 非 0 时 stage 取兜底枚举而非 null，reason 写明命中规则或非法原因。
 */
data class InkingStepResult(
    val stage: PrintStage,
    val inkTier: InkTier,
    val pressureTier: PressureTier,
    val errorCode: Int,
    val reason: String
)

/** 工序衔接：相邻两次落阶是否相邻、是否按工序号递增，供排产序列检查跳阶与倒序。 */
data class StageTransition(
    val from: PrintStage,
    val to: PrintStage,
    val adjacent: Boolean,
    val ordered: Boolean
)

/** 阶段判定错误码：0 通过，1 墨量非法，2 压力非法；非法不抛异常，只落错误码。 */
object InkingStepCode {
    const val OK = 0
    const val BAD_INK = 1
    const val BAD_PRESSURE = 2
}
