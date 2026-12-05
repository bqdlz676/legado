package io.legado.app.core.a2.definite2

/**
 * definite2 辅助件：三态标记、条目回执、定义块与扫描回执。
 *
 * 本包自声明三态，不跨包引用；与既有 gloss2 / lexicon2 / dict2 下的注释词典实现
 * 并存作对照，互不挂接。
 */

/**
 * 三态标记（包内自声明）：
 * - [PLAIN] 术语 / 释义配对、续行合并、缩进层级全部按正常口径命中。
 * - [ASSUMED] 推定态：释义为空按空释义标注；续行缩进不能被单位整除；冒号口径兜底推定。
 * - [CLAMPED] 钳制态：续行缩进层级一次跳过多层被收回为一层。
 * - [INVALID] 非法态：术语为空、块内无条目；回执占位不进正式排版口径。
 */
enum class Definite2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 一条定义条目回执。
 *
 * @param index      术语行序号（相对入参行表，0 起）
 * @param term       术语文本（裁剪后）
 * @param definition 释义逐行列表（内联释义一行；多行续行按顺序入账）
 * @param joined     释义续行合并文本（行间以空格连接）
 * @param level      释义相对术语的缩进层级（0 起）
 * @param emptyDef   空释义标注：释义列表为空或全空白
 * @param inline     是否内联形态（冒号同行配对）；false 为两行续行形态
 * @param mark       条目三态标记
 * @param rawTerm    术语原始整行文本
 */
data class DefEntry2(
    val index: Int,
    val term: String,
    val definition: List<String>,
    val joined: String,
    val level: Int,
    val emptyDef: Boolean,
    val inline: Boolean,
    val mark: Definite2Mark2,
    val rawTerm: String,
)

/**
 * 一个定义块回执。
 *
 * @param entries     条目列表（顺序与行表一致）
 * @param baseIndent  块内术语基准缩进
 * @param consumedLines 块在入参行表中占去的行数
 * @param mark        整块三态标记
 * @param issues      口径留痕条目
 */
data class DefBlock2(
    val entries: List<DefEntry2>,
    val baseIndent: Int,
    val consumedLines: Int,
    val mark: Definite2Mark2,
    val issues: List<String>,
)

/**
 * 整份行表扫描回执。
 *
 * @param blocks        识别出的定义块
 * @param scannedLines  扫描入账行数
 * @param nonEntryLines 未入账任何定义块的行数
 */
data class DefScan2(
    val blocks: List<DefBlock2>,
    val scannedLines: Int,
    val nonEntryLines: Int,
)
