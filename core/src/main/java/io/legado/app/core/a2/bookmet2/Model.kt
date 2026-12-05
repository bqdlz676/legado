package io.legado.app.core.a2.bookmet2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 规整后字段可用，无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：卷序标记缺失，按单行本推定；字段清洗后空出按缺省留痕。
 * - [CLAMPED] 越界钳制态：本包当前无下标口径，预留档位供上层越界字段回落。
 * - [INVALID] 非法输入态：原始字段为 null / 空白；非法结果不回填正式书目。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 字段置信度（与三态标记正交，不混用）。
 *
 * - [HIGH] 原值与清洗值逐字一致。
 * - [MEDIUM] 仅做空白 / 前缀后缀等轻度规整。
 * - [LOW] 依赖推定或缺标记派生，需上层二次复核。
 * - [NONE] 字段为空，无置信可言。
 */
enum class Confidence2 { HIGH, MEDIUM, LOW, NONE }

/** 书名清洗回执。 */
data class CleanedTitle2(
    val title: String,
    val mark: Mark2,
    val confidence: Confidence2,
)

/**
 * 作者清洗回执。
 *
 * @param author 去角色后缀后的作者串（多作者以 、 连接）
 * @param strippedSuffix 首个被剥离的角色后缀（著 / 编 / 译 / 主编…）；未剥离为 null
 */
data class CleanedAuthor2(
    val author: String,
    val strippedSuffix: String?,
    val mark: Mark2,
    val confidence: Confidence2,
)

/**
 * 系列卷序解析回执。
 *
 * @param series 系列名（剥离卷序标记后的余串）；无系列名为 null
 * @param volume 卷序号（1 起）；未识别为 null
 * @param volumeLabel 命中的原始卷序文案（第三部 / Vol.2 / 上…）；未识别为 null
 */
data class VolumeRef2(
    val series: String?,
    val volume: Int?,
    val volumeLabel: String?,
    val mark: Mark2,
    val confidence: Confidence2,
)

/** 单字段规整回执：原值、清洗值、置信度、三态标记四元组。 */
data class MetaField2(
    val raw: String,
    val cleaned: String,
    val confidence: Confidence2,
    val mark: Mark2,
)
