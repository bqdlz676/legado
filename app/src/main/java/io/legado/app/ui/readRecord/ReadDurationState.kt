package io.legado.app.ui.readRecord

/**
 * 单条阅读计时区间被拒绝的归类（封闭枚举）。
 *
 * 为什么用枚举：每类边界对应一条显式分支，消费方 `when` 穷尽后才允许落记录；
 * 禁止把多类脏数据并入笼统的「非法」桶，事后无法按原因分桶回查。
 */
enum class ReadDurationRejectReason {

    /** 缺少开始时间戳：开始时刻为 null，无法构成任何计时区间。 */
    MISSING_START,

    /** 时区偏移非法：偏移分钟数落在 [ReadDurationSplitter.MIN_OFFSET_MINUTES, ReadDurationSplitter.MAX_OFFSET_MINUTES] 之外。 */
    INVALID_OFFSET,

    /** 时钟回拨：结束时刻早于开始时刻，时段倒置，整段丢弃不切分。 */
    END_BEFORE_START,

    /** 时长为零：结束与开始同毫秒，无阅读时长可计。 */
    ZERO_DURATION,

    /** 时间戳为负：epoch 毫秒口径不允许 1970 之前的负时刻。 */
    NEGATIVE_TIMESTAMP,
}

/**
 * 切分后的一日阅读段（不可变纯数据）。一段落在同一个本地自然日内，起点含、终点不含。
 *
 * @property dayIndex 本地自然日序号（自 1970-01-01 起向下取整的天数），纯序数，不格式化成日期标签。
 * @property startMs 本段起点纪元毫秒（含）。
 * @property endMs 本段终点纪元毫秒（不含）。
 * @property durationMs 本段时长毫秒，恒等于 [endMs] - [startMs]，恒大于 0。
 */
data class ReadDurationSegment(
    val dayIndex: Long,
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long,
)

/**
 * 阅读时长切分的封闭结果集合。成功出段列表 / 拒绝带原因，互斥禁 `null`、禁静默降级兜底。
 *
 * 消费侧约定：拿到本类型必须 `when` 穷尽两个分支，不允许再补默认分支猜测业务口径。
 */
sealed interface ReadDurationState {

    /**
     * 切分成功：跨零点区间已按本地自然日切段；单段超阈值部分截断计入 [truncatedMs]，
     * 截断余量不进 [segments]，供回源对账。
     *
     * @property segments 按时间升序的日段列表；合法输入至少一段。
     * @property truncatedMs 被单段上限裁掉的余量毫秒合计；未超阈恒为 0。
     * @property zoneOffsetMinutes 本次判定采用的时区偏移分钟数（原样带回）。
     */
    data class Split(
        val segments: List<ReadDurationSegment>,
        val truncatedMs: Long,
        val zoneOffsetMinutes: Int,
    ) : ReadDurationState

    /**
     * 拒绝：入参落入某类封闭边界，整段不切分。
     *
     * @property reason 失败归类，消费方按分支给提示，不做笼统报错。
     * @property message 人读明细，记录失败时的具体取值口径（中文短句，可回源展示）。
     */
    data class Rejected(
        val reason: ReadDurationRejectReason,
        val message: String,
    ) : ReadDurationState
}
