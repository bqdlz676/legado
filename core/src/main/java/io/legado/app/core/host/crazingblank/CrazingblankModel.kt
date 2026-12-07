package io.legado.app.core.host.crazingblank

/**
 * 瓷枕六种兜底输入模块的数据模型。
 * 口径：空枕体、零枕宽、负枕高、参数全 NaN、极巨超上限、极微低于下限，
 * 六类输入各返回确定对象；禁止 null、禁止抛异常。
 */

/** 枕长上限（厘米）：与形制模块同一量纲，超出判极巨。 */
const val BLANK_LENGTH_MAX = 120.0

/** 枕宽上限（厘米）。 */
const val BLANK_WIDTH_MAX = 80.0

/** 枕高上限（厘米）。 */
const val BLANK_HEIGHT_MAX = 40.0

/** 有效尺寸下限（厘米）：大于 0 但低于此值判极微，避免微米级伪尺寸进入计算。 */
const val BLANK_MIN_DIM = 0.01

/** 兜底常用枕长（厘米）：零宽、负高等缺省情形补估时取用。 */
const val BLANK_DEFAULT_LENGTH = 20.0

/** 兜底常用枕宽（厘米）。 */
const val BLANK_DEFAULT_WIDTH = 10.0

/** 兜底常用枕高（厘米）。 */
const val BLANK_DEFAULT_HEIGHT = 10.0

/** 严重度等级：0 有效，1 轻微，2 中等，3 严重；按情形映射，供排序与告警分级。 */
const val SEVERITY_OK = 0
const val SEVERITY_MILD = 1
const val SEVERITY_MODERATE = 2
const val SEVERITY_SEVERE = 3

/** 错误码：0 有效；1–6 对应六类兜底情形。 */
const val BLANK_OK = 0
const val BLANK_EMPTY_BODY = 1
const val BLANK_ZERO_WIDTH = 2
const val BLANK_NEGATIVE_HEIGHT = 3
const val BLANK_ALL_NAN = 4
const val BLANK_OVERSIZE = 5
const val BLANK_UNDERSIZE = 6

/** 六类兜底情形枚举；[code] 与错误码一一对应，[strategy] 为收敛策略注记。 */
enum class BlankKind(val code: Int, val label: String, val strategy: String) {
    EMPTY_BODY(BLANK_EMPTY_BODY, "空枕体", "三维归零，待补成形尺寸"),
    ZERO_WIDTH(BLANK_ZERO_WIDTH, "零枕宽", "宽度记零，按常用宽补估"),
    NEGATIVE_HEIGHT(BLANK_NEGATIVE_HEIGHT, "负枕高", "高度负值归零，按常用高补估"),
    ALL_NAN(BLANK_ALL_NAN, "参数全 NaN", "三维归零，拒绝参与计算"),
    OVERSIZE(BLANK_OVERSIZE, "极巨超上限", "各维截断到上限"),
    UNDERSIZE(BLANK_UNDERSIZE, "极微低于下限", "各维抬到有效下限"),
    OK(BLANK_OK, "参数有效", "无需收敛")
}

/**
 * 单维诊断条目。
 * @param name 维度名（枕长 / 枕宽 / 枕高）
 * @param status 状态注记：有效 / 零值 / 负值 / 超上限 / 低于下限
 * @param value 原始入参值
 */
data class DimensionIssue(
    val name: String,
    val status: String,
    val value: Double
)

/**
 * 兜底判定结果。
 *
 * @param kind 兜底情形
 * @param length 收敛后安全枕长（厘米）
 * @param width 收敛后安全枕宽（厘米）
 * @param height 收敛后安全枕高（厘米）
 * @param errorCode 错误码，与 kind.code 一致
 * @param message 可读注记
 * @param recovered 是否经过兜底收敛
 * @param triggerCount 触发兜底的维度数（0 表示有效）
 * @param clampRatio 安全值相对上限的平均折减（0–1），越接近 1 越接近上限
 * @param severity 严重度等级（0–3）
 */
data class BlankResult(
    val kind: BlankKind,
    val length: Double,
    val width: Double,
    val height: Double,
    val errorCode: Int,
    val message: String,
    val recovered: Boolean,
    val triggerCount: Int,
    val clampRatio: Double,
    val severity: Int
) {
    companion object {
        /** 构造兜底结果：kind 决定错误码、说明与严重度，安全值由调用方收敛后传入。 */
        fun of(
            kind: BlankKind,
            length: Double,
            width: Double,
            height: Double,
            message: String,
            recovered: Boolean,
            triggerCount: Int,
            clampRatio: Double
        ): BlankResult = BlankResult(
            kind = kind,
            length = length,
            width = width,
            height = height,
            errorCode = kind.code,
            message = message,
            recovered = recovered,
            triggerCount = triggerCount,
            clampRatio = clampRatio,
            severity = severityOf(kind)
        )

        /**
         * 严重度映射：有效为 0；单维可补估为轻微；缺形或超上限为中等；全 NaN 为严重。
         * 理由：可补估的缺陷不阻塞备料，缺形与超上限需人工复核，全 NaN 数据不可用。
         */
        private fun severityOf(kind: BlankKind): Int = when (kind) {
            BlankKind.OK -> SEVERITY_OK
            BlankKind.ZERO_WIDTH,
            BlankKind.NEGATIVE_HEIGHT,
            BlankKind.UNDERSIZE -> SEVERITY_MILD
            BlankKind.EMPTY_BODY,
            BlankKind.OVERSIZE -> SEVERITY_MODERATE
            BlankKind.ALL_NAN -> SEVERITY_SEVERE
        }
    }
}
