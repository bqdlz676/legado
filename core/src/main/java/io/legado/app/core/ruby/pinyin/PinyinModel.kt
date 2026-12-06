package io.legado.app.core.ruby.pinyin

/**
 * 注音夹批 · 多音字取音模型（不可变纯数据，纯 JVM 零平台依赖）。
 *
 * 职责边界：本件只定义取音回执的形状；打分规则归 [PinyinScorer]，兜底归 [PinyinFallback]，
 * 门面编排归 [PinyinPicker]。上层语料 / 字体 / 渲染一律不在本件。
 */

/**
 * 取音三态（包内自声明，不散字符串；与既有 a2 三态枚举互不引用）。
 * - [PLAIN]：候选命中且词频有效，取音成立。
 * - [FALLBACK]：无候选或词频全零，回落原字兜底并留痕，不猜读音。
 * - [INVALID]：输入非汉字 / 空白等非法情形，不进正式注音排版。
 */
enum class PinyinMark { PLAIN, FALLBACK, INVALID }

/**
 * 多音字候选读音条目。
 * @param reading 候选读音（拼音串，如 "zhǎng"）；不可空串。
 * @param weight 上下文词频权重：语料中该读音的频次基线；词频优先是常用读音概率最高的口径。
 * @param collocations 该读音绑定的搭配词（如 zhǎng 绑「生长、长辈、行长」）；用于上下文消歧。
 * @param firstSeenIndex 候选在候选表中的首现位次；同分时位次小者先出现、优先胜出（确定性收口）。
 */
data class PinyinCandidate(
    val reading: String,
    val weight: Double,
    val collocations: List<String>,
    val firstSeenIndex: Int,
)

/**
 * 上下文窗口内的一个搭配词。
 * @param word 搭配词原文。
 * @param index 该词在句中的位次（从 0 起）；位次仅作留痕与确定性排序，不参与加权。
 */
data class PinyinContext(
    val word: String,
    val index: Int,
)

/**
 * 单字取音回执（不可变）。
 * @param char 被取音的原字（原值回传，便于接线层核对）。
 * @param reading 落定读音；[PinyinMark.FALLBACK] 时回落为原字串，[PinyinMark.INVALID] 为空串。
 * @param mark 三态标记。
 * @param score 选中候选的打分值；兜底 / 非法态为 0。
 * @param contextHits 命中的搭配词数；消歧留痕用。
 * @param reason 成因短句（中文，可直接展示核对）；任何分支都必须留痕，禁空串静默兜底。
 * @param recordedAtMs 回执时间戳；由上层注入 nowMs，本件不读系统钟（纯度约束）。
 */
data class PinyinChoice(
    val char: Char,
    val reading: String,
    val mark: PinyinMark,
    val score: Double,
    val contextHits: Int,
    val reason: String,
    val recordedAtMs: Long,
)
