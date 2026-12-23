package io.legado.app.core.host.inkread

/**
 * 手写墨迹笔画重采样与折点简化模型。纯 JVM 纯数据：坐标一律 Int，距离一律整数
 * 平方和比较，不持有 UI / 平台类型；本包独立声明点与笔画类型，不引用其他 host 包。
 */

/** 整数平面点。坐标不做范围校验，越界由上层兜底。 */
data class InkPoint(val x: Int, val y: Int)

/**
 * 一条原始笔画。
 *
 * @property id 笔画标识；同 id 只保留首条。
 * @property points 按书写顺序排列的点列；空列与单点列由宿主判非法。
 */
data class InkStroke(val id: String, val points: List<InkPoint>)

/**
 * 简化结果快照（不可变，外部只读）。
 *
 * @property strokeId 原始笔画标识。
 * @property originalCount 原始点列长度。
 * @property retained 经 Douglas-Peucker 保留下来的原始点下标，升序。
 * @property resampled 均匀重采样后选中的原始点下标，升序。
 * @property thresholdSq 本次简化使用的平方阈值；0 表示一帧不丢。
 */
data class ReadState(
    val strokeId: String,
    val originalCount: Int,
    val retained: List<Int>,
    val resampled: List<Int>,
    val thresholdSq: Long,
)

/** 事件封闭集合：笔画侧发动作，迁移规则收口在 [InkreadHost]。 */
sealed interface ReadEvent {

    /** 笔画就绪：先按 [resampleCount] 均匀重采样，再按 [thresholdSq] 简化。 */
    data class DataReady(val stroke: InkStroke, val thresholdSq: Long, val resampleCount: Int) : ReadEvent

    /** 笔画数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : ReadEvent

    /** 复位：清空笔画与结果。 */
    data object Reset : ReadEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 参数非法被拒；[DEGRADED] 有折点被丢弃。 */
enum class ReadMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/** 宿主四态：[Ready] 常规；[Degraded] 丢点；[Empty] 零笔画；[Failed] 数据缺失。 */
enum class ReadStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
