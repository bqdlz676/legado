package io.legado.app.core.host.pulseform

// 三部定位：寸、关、尺；本注记不分手左右，只记三部槽位，避免把左右配属塞进文本统计
enum class PulseSite(val label: String) {
    CUN("寸"),
    GUAN("关"),
    CHI("尺"),
}

// 三候：浮取、中取、沉取，对应指力由轻到重；脉位倾向按三候势能均值比较
enum class PulseLevel(val label: String) {
    FU("浮"),
    ZHONG("中"),
    CHEN("沉"),
}

// 至数分档：只按计数落统计档，低/中/高为文本注记口径，不对应任何脉象断语
enum class BeatBand(val label: String) {
    LOW("偏低"),
    MID("居中"),
    HIGH("偏高"),
}

// 单次候脉记录：value 为势能读数，约定 0.0（伏匿）到 1.0（盛满）；beats 为本候记到的至数
data class PulseReading(
    val site: PulseSite,
    val level: PulseLevel,
    val value: Double,
    val beats: Int,
)

// 单候报告：保留原始槽位与校验结论；valid=false 时附错误码，供注记逐条回溯
data class PulseReadingReport(
    val siteLabel: String,
    val levelLabel: String,
    val value: Double,
    val beats: Int,
    val valid: Boolean,
    val error: PulseformError,
)

// 三部剖面：样本数、势能均值、至数合计；缺部不补造，由读取侧兜底 0
data class SiteProfile(
    val site: PulseSite,
    val sampleCount: Int,
    val meanValue: Double,
    val totalBeats: Int,
)

// 三候剖面：样本数与势能均值，用于决出主导候位
data class LevelProfile(
    val level: PulseLevel,
    val sampleCount: Int,
    val meanValue: Double,
)

// 脉案规格：一份序列就是一次独立古籍注记；规格本身不判错，校验全部放在 Host 做
data class PulseformSpec(val readings: List<PulseReading>)

// 错误码口径：越界与非法入参一律折算成码返回，宿主不抛异常，调用方按码分支即可
enum class PulseformError {
    OK,
    EMPTY_SEQUENCE,
    VALUE_OUT_OF_RANGE,
    BEATS_NEGATIVE,
    NON_FINITE_VALUE,
}

// 派生状态：至数取全案均值；脉位倾向取三候势能均值最高者；剖面与报告随案留存
// 所有字段恒有值，非法案回退到与 Empty 一致的口径，不给 null，也不留悬空集合
data class PulseformState(
    val readingCount: Int,
    val meanBeats: Double,
    val beatBand: BeatBand,
    val dominantLevel: PulseLevel,
    val siteMeanValue: Map<PulseSite, Double>,
    val levelMeanValue: Map<PulseLevel, Double>,
    val siteProfiles: List<SiteProfile>,
    val levelProfiles: List<LevelProfile>,
    val reports: List<PulseReadingReport>,
    val error: PulseformError,
)

// 结果载体：state 恒非空，error 为 OK 时才是有效案；这样调用方不必再判空
data class PulseformResult(val state: PulseformState, val error: PulseformError)

// 宿主动作：外部只能通过动作改写状态；Reset 为无参 data object，不带括号
sealed class PulseformAction {
    data class Analyze(val spec: PulseformSpec) : PulseformAction()
    data object Reset : PulseformAction()
}
