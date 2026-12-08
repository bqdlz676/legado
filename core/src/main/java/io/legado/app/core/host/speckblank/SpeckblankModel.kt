package io.legado.app.core.host.speckblank

/**
 * 斑纹压印·空态分诊模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：把三类空态分别分诊——斑点为 0、斑径非法（负半径）、面积为 0，
 * 每类给出稳定文案键与可执行建议键；壳层只翻译键，不在页面各写一套分支。
 * 斑数、斑径一律 Int；面积为 Long；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 空态分诊标记：初始占位 / 就绪 / 降级提示 / 空态 / 非法入参。 */
enum class SpeckblankMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 空态类别：无空态 / 斑点为零 / 斑径非法 / 面积为零。 */
enum class SpeckblankKind {
    NONE,
    ZERO_SPOTS,
    ILLEGAL_RADIUS,
    ZERO_AREA,
}

/** 事件封闭集合：壳层把原始度量换算成事件，分诊收口在 [SpeckblankHost]。 */
sealed interface SpeckblankEvent {

    /** 一次分诊：斑数、斑径、已算面积，nowMs 入参代替系统钟。 */
    data class Diagnose(
        val count: Int,
        val radius: Int,
        val area: Long,
        val nowMs: Long,
    ) : SpeckblankEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : SpeckblankEvent
}

/** 一次分诊装配出的面孔（不可变，外部只读）。 */
data class SpeckblankFace(
    val kind: SpeckblankKind,
    val copyKey: String,
    val suggestion: String,
    val count: Int,
    val radius: Int,
    val area: Long,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 有斑、半径合法、面积为正，无空态；
 * - [Degraded] 提示性偏弱状态，保留相位以对齐四包契约；
 * - [Empty] 斑点为零或面积为零，需要引导补斑或增大斑径；
 * - [Failed] 斑径为负、斑数为负或时刻为负，入参破坏不变量。
 */
sealed interface SpeckblankStage {
    data object Ready : SpeckblankStage
    data object Degraded : SpeckblankStage
    data object Empty : SpeckblankStage
    data object Failed : SpeckblankStage
}
