package io.legado.app.core.host.settingfind

/**
 * 设置项搜索命中档位：标题前缀 > 标题包含 > 关键词包含 > 拼音首字母 > 未命中。
 *
 * 为什么档位用枚举而不是布尔链：四档排序主键固定，视觉层可按档着色；
 * 未命中的条目不进上屏清单，只在统计口径里留痕。
 */
enum class FindField {

    TITLE_PREFIX,
    TITLE_CONTAIN,
    KEYWORD_CONTAIN,
    INITIAL,
    NONE,
}

/**
 * 高亮区间：半开 [start, end)，与 Kotlin 下标口径一致。
 *
 * @param start 命中起点下标（含）
 * @param end 命中终点下标（不含）
 * @param field 命中档位，渲染层据此选高亮色
 */
data class HighlightSpan(
    val start: Int,
    val end: Int,
    val field: FindField,
)

/**
 * 一条设置项原始条目（纯数据，不含平台类型）。
 *
 * @param id 设置项稳定标识；去重与回跳按此键
 * @param title 设置项标题；上屏直接展示
 * @param keywords 补充关键词列表；标题未命中时在此回退匹配
 * @param initials 拼音首字母串（如「阅读偏好」记为 ydph）；由上游词典供给，本包不做拼音切分
 */
data class SettingEntry(
    val id: String,
    val title: String,
    val keywords: List<String>,
    val initials: String,
)

/**
 * 打分后的命中条目：条目 + 命中档位 + 整数分数 + 高亮区间。
 *
 * @param id 设置项标识
 * @param title 设置项标题
 * @param score 整数分数；档位分为主键，词长修正为次键，同分行字典序
 * @param field 命中档位
 * @param spans 高亮区间列表；前缀/包含档落在词面，关键词/首字母档覆盖整行标题
 */
data class MatchedEntry(
    val id: String,
    val title: String,
    val score: Int,
    val field: FindField,
    val spans: List<HighlightSpan>,
)

/**
 * 搜索只读快照：当前关键词、排序后的命中条目、被截断丢弃条数。
 *
 * @param keyword 当前输入词；空串表示尚未输入关键词
 * @param matched 上屏命中条目，档位降序、同分按词面字典序
 * @param dropped 超出截断上限被丢弃的命中条数
 */
data class FindState(
    val keyword: String,
    val matched: List<MatchedEntry>,
    val dropped: Int,
)

/**
 * 搜索状态机输入事件封闭集合。
 *
 * 视觉层只把输入与条目回执翻译成这些事件；四档打分、截断、兜底口径全部收口在
 * [SettingfindHost]，渲染层不得自行拼装命中清单。
 */
sealed interface FindEvent {

    /** 输入关键词：只改关键词，不自行生成命中。 */
    data class Input(
        val keyword: String,
    ) : FindEvent

    /** 条目回执：按四档打分排序后截断到 [maxResults] 条。 */
    data class Result(
        val entries: List<SettingEntry>,
        val maxResults: Int,
    ) : FindEvent

    /** 数据缺失回执：携带可读原因码，等待下一次条目回执恢复。 */
    data class Failure(
        val reasonCode: String,
    ) : FindEvent

    /** 清空关键词与命中。 */
    data object Clear : FindEvent

    /** 复位：回到空关键词初始态；累计统计不清零。 */
    data object Reset : FindEvent
}

/** 宿主显式状态枚举，供视觉层按态分流；与宿主四态一一对应。 */
enum class FindStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
