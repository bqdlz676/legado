package io.legado.app.core.host.abrasivestep

/**
 * 玉作—琢磨阶—分阶模型。
 * 为什么单独建模：五阶工序按磨料粒径落档，入参粒径与落阶结果各自成数据类，
 * 边界常量集中在一处，便于测试逐档核对等值归属。
 * 适用条件：粒径单位微米（µm），纯 JVM 层，不引入平台类型。
 */

/** 错误码常量：非法粒径返回带码确定对象，不抛异常。 */
object AbrasivestepError {
    const val OK = 0               // 落档成功
    const val INPUT_NAN = 201      // 粒径为 NaN，无法比较
    const val NEGATIVE = 202      // 粒径为负，物理上不成立
    const val OUT_OF_RANGE = 203   // 粒径超出合法上限，按异常料兜底
}

/** 四道磨料粒度边界（µm）：相邻两阶的分界值，归属规则在 Host 注释中写死。 */
object AbrasivestepBoundaries {
    // 开料 / 粗琢分界：大于等于此值归入开料
    const val B1 = 1000.0
    // 粗琢 / 细琢分界
    const val B2 = 250.0
    // 细琢 / 抛光分界
    const val B3 = 63.0
    // 抛光 / 上蜡分界
    const val B4 = 10.0
    // 粒径合法上限：超过视为异常粗料，避免天文数字落进开料档
    const val MAX_GRIT = 50000.0

    // 工序固定五阶：与枚举一一对应，供校验档位结构是否完整
    const val STAGE_COUNT = 5
}

/** 五阶工序枚举：index 从 1 起，label 为工序中文名。 */
enum class Abrasivestage(val index: Int, val label: String, val purpose: String) {
    // 开料：锯切分割坯料，去除大部分多余体积
    ROUGH_CUT(1, "开料", "锯切分割坯料，去大块余料"),

    // 粗琢：打掉荒形，定出器形轮廓
    COARSE_GRIND(2, "粗琢", "打荒定形，琢出器形轮廓"),

    // 细琢：修顺线条，细化表面起伏
    FINE_GRIND(3, "细琢", "修顺线条，细化表面起伏"),

    // 抛光：磨去细痕，提光明亮
    POLISH(4, "抛光", "磨去细痕，提亮表面光泽"),

    // 上蜡：封护表面，补足温润感
    WAX(5, "上蜡", "封护表面，补足温润光泽");

    companion object {
        /** 按阶序序号取枚举；越界返回 null，由 Host 兜底。 */
        fun byIndex(index: Int): Abrasivestage? = entries.firstOrNull { it.index == index }
    }
}

/** 工序相邻关系表：记录每阶的典型粒径区间文本，供描述与测试对照。 */
object AbrasivestepStageGuide {
    // 区间文本与阶序一一对应，数值边界以 Boundaries 为准，此处只作说明
    private val rangeText: Map<Int, String> = mapOf(
        1 to "≥1000 µm",
        2 to "250–1000 µm",
        3 to "63–250 µm",
        4 to "10–63 µm",
        5 to "<10 µm"
    )

    /** 取某阶的粒径区间描述；未知阶序返回空串。 */
    fun rangeOf(stageIndex: Int): String = rangeText[stageIndex] ?: ""
}

/** 错误码文案表：码值到中文说明的固定映射，Host 兜底消息可复用。 */
object AbrasivestepErrorGuide {
    private val message: Map<Int, String> = mapOf(
        AbrasivestepError.OK to "落档成功",
        AbrasivestepError.INPUT_NAN to "粒径为 NaN",
        AbrasivestepError.NEGATIVE to "粒径为负",
        AbrasivestepError.OUT_OF_RANGE to "粒径超出合法上限"
    )

    /** 按错误码取文案；未知码返回通用提示，不抛异常。 */
    fun messageOf(code: Int): String = message[code] ?: "未知落档错误"
}

/** 落阶结果：字段非空，失败时阶序记 0、标签记兜底文案。 */
data class AbrasivestepResult(
    val ok: Boolean,
    val errorCode: Int,
    val stageIndex: Int,
    val stageLabel: String,
    val gritMicrometers: Double,
    val hitBoundary: Double
)
