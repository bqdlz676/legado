package io.legado.app.core.a2.verse2

/**
 * 分句内核辅助件：分句回执模型与质量标记枚举。
 *
 * 为什么模型与内核分件：回执是不可变数据，内核是纯函数入口；分件后统计画像件只依赖
 * 回执模型，不绑定切分算法，便于上层只取快照对账。
 */

/** 分句质量四态：正常 / 推定 / 钳制 / 非法。 */
enum class ClauseMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 句宽归类：五言、七言、其他（长短句、衬字未剥净、非汉字混入）。 */
enum class ClauseWidth2 { FIVE, SEVEN, OTHER }

/**
 * 单句分句回执。
 *
 * @param lineIndex 原句下标（保序）
 * @param raw 原始句
 * @param hanzi 剥离标点与衬字后的汉字串
 * @param width 汉字字数
 * @param widthKind 句宽归类
 * @param strippedAux 剥离掉的标点 / 衬字 / 非汉字字符数
 * @param malformed 句宽不是五 / 七言，判形制不齐
 */
data class ClauseUnit2(
    val lineIndex: Int,
    val raw: String,
    val hanzi: String,
    val width: Int,
    val widthKind: ClauseWidth2,
    val strippedAux: Int,
    val malformed: Boolean,
)

/**
 * 对仗联位置标注：一联两句逐位对应的槽位下标。
 *
 * @param leftLine 上联句下标
 * @param rightLine 下联句下标
 * @param slots 对位槽位下标（0 起，保序）
 * @param width 联内统一句宽；两句宽不等时为 0
 */
data class ParallelPair2(
    val leftLine: Int,
    val rightLine: Int,
    val slots: List<Int>,
    val width: Int,
)

/**
 * 全篇分句回执。
 *
 * @param clauses 分句序列（保序）
 * @param pairs 标注出的对仗联
 * @param lineCount 原始句数
 * @param uniformWidth 全篇统一句宽；参差时为 0
 * @param malformed 存在形制不齐的句子或句宽参差
 * @param mark 质量标记
 */
data class VerseSplitReport2(
    val clauses: List<ClauseUnit2>,
    val pairs: List<ParallelPair2>,
    val lineCount: Int,
    val uniformWidth: Int,
    val malformed: Boolean,
    val mark: ClauseMark2,
)
