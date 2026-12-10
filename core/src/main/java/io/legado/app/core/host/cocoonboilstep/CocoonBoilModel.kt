package io.legado.app.core.host.cocoonboilstep

/**
 * 单个温度采样记录。
 *
 * @param timeLabel 采样时点标注，如 "浸渍后"；仅作追溯，不参与落阶计算。
 * @param temperature 汤温，单位摄氏度。
 */
data class CocoonBoilSample(
    val timeLabel: String,
    val temperature: Double
)

/**
 * 煮茧分阶输入模型：一批茧在五个工序节点上的汤温采样序列。
 *
 * 五阶按工艺顺序排列：选茧 → 煮茧 → 索绪 → 缫丝 → 络丝。本包只做温度落阶
 * 判定与批次汇总，不接煮茧设备控制，也不回写织机参数。
 *
 * @param batchId 批次编号，仅作追溯标注，不参与计算。
 * @param samples 各采样点记录；兼容旧的纯温度列表入口。
 */
data class CocoonBoilModel(
    val batchId: String,
    val samples: List<CocoonBoilSample>
) {

    /** 批量取出温度序列，供汇总逐点判定。 */
    val temperatures: List<Double>
        get() = samples.map { it.temperature }

    companion object {
        /**
         * 由纯温度列表构造模型，时间标注留空。
         *
         * 为什么是工厂而不是第二构造器：`(String, List<CocoonBoilSample>)` 与 `(String, List<Double>)`
         * 擦除后同为 `<init>(String, List)`，Kotlin 会报 Platform declaration clash（CI 实证）。
         * 适用：凡两种元素类型的同形集合入参，一律在主构造器保留强类型版本，弱类型入口走命名工厂。
         */
        fun fromTemperatures(batchId: String, temperatures: List<Double>): CocoonBoilModel =
            CocoonBoilModel(
                batchId,
                temperatures.mapIndexed { index, temp -> CocoonBoilSample("P${index + 1}", temp) }
            )
        /** 一阶（选茧）上界：低于 25.0°C 停留在选茧段。 */
        const val EDGE_SELECT = 25.0

        /** 二阶（煮茧）上界：达到 25.0 进入煮茧，低于 70.0 留在煮茧。 */
        const val EDGE_BOIL = 70.0

        /** 三阶（索绪）上界：达到 70.0 进入索绪，低于 90.0 留在索绪。 */
        const val EDGE_GROPE = 90.0

        /** 四阶（缫丝）上界：达到 90.0 进入缫丝，低于 100.0 留在缫丝。 */
        const val EDGE_REEL = 100.0

        /** 五阶（络丝）起始温度：达到 100.0 进入络丝段。 */
        const val EDGE_WIND = 100.0

        /** 五个阶名，下标与判定结果一一对应，界面直接取用。 */
        val STAGE_NAMES = listOf("选茧", "煮茧", "索绪", "缫丝", "络丝")

        /** 每阶工艺提示，与阶名同序；供界面在落阶后附加工说明。 */
        val STAGE_ADVICE = listOf(
            "常温分拣，剔除瘪茧与薄皮茧",
            "汤温膨润茧层，控制煮沸程度",
            "温水索找丝头，理出绪丝",
            "定温缫丝，保持绪丝连续",
            "出锅络丝，整理丝束"
        )

        /** 阶数固定为五，越界下标按未知阶处理。 */
        const val STAGE_COUNT = 5

        /** 四档边界温度，与五阶一一对应；边界值统一归高阶。 */
        val EDGES = listOf(EDGE_SELECT, EDGE_BOIL, EDGE_GROPE, EDGE_REEL)
    }

    /** 样本是否为空；空批次由 Host 退回空错误码。 */
    fun isEmpty(): Boolean = samples.isEmpty()

    /** 样本条数；无效样本也计入总条数，供无效占比分母使用。 */
    fun sampleCount(): Int = samples.size

    /** 取出带时点标注的温度序列，供追溯展示。 */
    fun labeledTemperatures(): List<Pair<String, Double>> =
        samples.map { it.timeLabel to it.temperature }

    /** 时点标注清单；空标注保留空串，不补造标签。 */
    fun sampleLabels(): List<String> = samples.map { it.timeLabel }

    /** 批次是否带编号标注；无编号时日志用空串占位。 */
    fun hasBatchId(): Boolean = batchId.isNotBlank()
}
