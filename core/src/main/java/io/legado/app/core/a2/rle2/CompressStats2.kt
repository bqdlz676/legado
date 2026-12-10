package io.legado.app.core.a2.rle2

/**
 * 轻量压缩内核画像只读快照。
 *
 * 为什么用不可变快照：压缩画像要喂给缓存策略与排版预算判断，半更新状态会让策略读到错的体积比；
 * 取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param rleBytes 经 RLE 处理的原始字节数
 * @param dictBytes 经字典替换处理的原始字节数
 * @param runCount RLE 游程条数
 * @param tokenCount 字典替换命中条数
 * @param assumedCount 空输入推定条数
 * @param clampedCount 越界钳制条数
 * @param invalidCount 非法条目条数
 */
data class CompressStats2(
    val rounds: Int,
    val rleBytes: Int,
    val dictBytes: Int,
    val runCount: Int,
    val tokenCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段；新建记录器先以此为底。 */
        val Empty: CompressStats2 = CompressStats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：压缩回执就地上报，取 [snapshot] 冻结一帧；本层只计数，编解码归 [Rle2] / [DictComp2]。 */
class CompressStats2Recorder {

    private var rounds = 0
    private var rleBytes = 0
    private var dictBytes = 0
    private var runs = 0
    private var tokens = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次 RLE 回执；[runCount] 为还原出的游程条数。 */
    fun recordRle(out: CompressOut2, runCount: Int) {
        rounds++
        rleBytes += out.originalSize
        runs += runCount
        bucket(out.mark)
    }

    /** 上报一次字典回执；[tokenCount] 为正文命中字典的条数。 */
    fun recordDict(out: CompressOut2, tokenCount: Int) {
        rounds++
        dictBytes += out.originalSize
        tokens += tokenCount
        bucket(out.mark)
    }

    private fun bucket(mark: CompMark2) {
        when (mark) {
            CompMark2.ASSUMED -> assumed++
            CompMark2.CLAMPED -> clamped++
            CompMark2.INVALID -> invalid++
            CompMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): CompressStats2 = CompressStats2(
        rounds = rounds,
        rleBytes = rleBytes,
        dictBytes = dictBytes,
        runCount = runs,
        tokenCount = tokens,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
