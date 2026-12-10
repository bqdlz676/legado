package io.legado.app.core.host.shadowlampblank

// 影戏空态兜底：六种病态输入各返回确定对象，禁止 null、禁止抛异常。
// 本文件装空态类别、输入输出契约与兜底默认值；识别逻辑在 Host。

/** 错误码：0 正常；其余为落入兜底档。
 *  兜底不是错误中断：调用方拿到结构完整的对象后可继续走展示链路。 */
object ShadowlampBlankCode {
    const val OK = 0
    const val FALLBACK = 1
}

/** 空态类别常量。与六种病态输入一一对应，另留 NORMAL 表示正常入参。 */
object BlankKind {
    const val NORMAL = "NORMAL"
    const val EMPTY_MASK = "EMPTY_MASK"
    const val ZERO_JOINT = "ZERO_JOINT"
    const val NEG_ROD = "NEG_ROD"
    const val ALL_NAN = "ALL_NAN"
    const val VAST = "VAST"
    const val TINY = "TINY"

    /** 六类病态清单：Stats 按此清单对齐计数。 */
    val fallbackKinds: List<String> = listOf(
        EMPTY_MASK,
        ZERO_JOINT,
        NEG_ROD,
        ALL_NAN,
        VAST,
        TINY
    )
}

/** 输入契约：与面具包同字段口径，但本包不做比值校验，只做空态识别。 */
data class BlankInput(
    val height: Double,
    val width: Double,
    val eyeSpacing: Double,
    val jointCount: Int,
    val rodLength: Double
)

/** 输出契约。fallbackApplied 标记是否用过默认值；
 *  兜底时字段取锚点默认值，保证下游读取不到 null 或 NaN。 */
data class BlankOut(
    val kind: String,
    val height: Double,
    val width: Double,
    val eyeSpacing: Double,
    val freedom: Int,
    val rodRatio: Double,
    val fallbackApplied: Boolean,
    val errorCode: Int
) {
    /** 是否为正常入参：展示链路据此决定是否叠加空态提示样式。 */
    val isNormal: Boolean
        get() = errorCode == ShadowlampBlankCode.OK
}

/** 兜底锚点：默认尺寸取自常见影戏头偶规格；默认杆长配比取等称 1.0。
 *  为什么默认自由度记 0：空态下不承诺可动幅度，记 0 比记正数安全。 */
object ShadowlampBlankAnchor {
    const val DEFAULT_HEIGHT = 24.0
    const val DEFAULT_WIDTH = 16.0
    const val DEFAULT_EYE = 6.0
    const val DEFAULT_FREEDOM = 0
    const val DEFAULT_ROD_RATIO = 1.0
    const val VAST = 1.0e6
    const val TINY = 1.0e-6
}

/** 空态类别中文注记与补救提示：展示层据此给录入者一句可操作的建议。 */
object BlankKindDescriptor {

    /** 类别中文名；未知类别回退“未分类”。 */
    fun label(kind: String): String {
        return when (kind) {
            BlankKind.EMPTY_MASK -> "空面具"
            BlankKind.ZERO_JOINT -> "零关节"
            BlankKind.NEG_ROD -> "负杆长"
            BlankKind.ALL_NAN -> "参数全缺"
            BlankKind.VAST -> "极巨"
            BlankKind.TINY -> "极微"
            else -> "未分类"
        }
    }

    /** 补救提示：每类病态对应一条录入修正方向，不承诺自动修复原值。 */
    fun remedy(kind: String): String {
        return when (kind) {
            BlankKind.EMPTY_MASK -> "补录面具高宽"
            BlankKind.ZERO_JOINT -> "补录傀儡关节数"
            BlankKind.NEG_ROD -> "杆长改为非负值"
            BlankKind.ALL_NAN -> "逐项补录缺失参数"
            BlankKind.VAST -> "核对尺寸单位是否串栏"
            BlankKind.TINY -> "核对小数点是否漏写"
            else -> "核对原始录入"
        }
    }
}

/** 输入审计标记：四个维度分别亮灯，定位病态来源。 */
data class BlankInputAudit(
    val sizePresent: Boolean,
    val eyePresent: Boolean,
    val jointPresent: Boolean,
    val rodPresent: Boolean
) {
    val allPresent: Boolean
        get() = sizePresent && eyePresent && jointPresent && rodPresent
}
