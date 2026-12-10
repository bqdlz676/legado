package io.legado.app.core.a2.speech2

import kotlin.math.ceil

/**
 * 句级朗读单元：一条已按句读标点切出的短句，附带估算朗读时长（秒）。
 *
 * @param text 短句原文；句读标点保留在句尾，便于朗读停顿与回源对齐
 * @param duration 估算朗读时长；本层不做语速校正，口径由上层语速档位另单传入
 */
data class SpeechUnit(
    val text: String,
    val duration: Double,
)

/**
 * 朗读块：归并后一段待读文本，是朗读排队与高亮推进的最小单位。
 *
 * @param text 块内拼接文本
 * @param duration 块内估算时长（秒）
 * @param resplit 原句本身超目标时长、被二次切开；正常归并出的块此标记为 false
 * @param unitCount 块内含原句条数；二次切分出来的块只记 1，不回溯被切的原句
 */
data class SpeechChunk(
    val text: String,
    val duration: Double,
    val resplit: Boolean,
    val unitCount: Int,
)

/** 分块结论：有效归并结果与非法参数互斥；非法目标时长显式标 Invalid，不出空壳块。 */
sealed interface ChunkOutcome {

    /**
     * 有效分块结果。
     *
     * @param chunks 归并后的块序列；二次切分的块仍保留在序列里以便对账留痕
     * @param resplitCount 被二次切开的原句条数；与块内 resplit 标记一一对应
     */
    data class Built(
        val chunks: List<SpeechChunk>,
        val resplitCount: Int,
    ) : ChunkOutcome

    /** 目标时长未就绪（<=0）或语速估算系数非法：无法定块，整条判 Invalid 跳过。 */
    data object Invalid : ChunkOutcome
}

/**
 * 朗读分块器：按句读标点切句，再把相邻短句合并到目标时长；超长句二次切开。
 *
 * 为什么合并口径是「塞进下一句会超目标就封口」而不是全局最优装箱：朗读排队要求
 * 顺序稳定、可逐句回退，最优装箱会打乱原文次序；顺序贪心只在块边界上让步，
 * 上层续播与高亮锚点才能按原文位置对账。
 */
object SpeechChunker {

    /** 默认语速：每秒约读 4.5 个汉字，仅作缺省估算；上层可按语速档位覆盖。 */
    const val DEFAULT_CHARS_PER_SECOND: Double = 4.5

    /** 句读结束标点：命中即收口成一句；逗号、顿号留在句内，不单独断句。 */
    private val SENTENCE_END = setOf('。', '！', '？', '!', '?', '；', ';')

    /**
     * 从整段文本分块：先按句读标点切句，按字数估算时长，再归并到目标时长。
     *
     * @param text 待读文本；空白文本仍属有效输入，产出空块序列
     * @param targetDuration 单块目标时长（秒）；<=0 判 Invalid
     * @param charsPerSecond 估算语速（字/秒）；<=0 判 Invalid，堵住除零与脏系数
     */
    fun splitText(
        text: String,
        targetDuration: Double,
        charsPerSecond: Double = DEFAULT_CHARS_PER_SECOND,
    ): ChunkOutcome {
        if (targetDuration <= 0.0 || charsPerSecond <= 0.0) {
            return ChunkOutcome.Invalid
        }
        val units = splitSentences(text, charsPerSecond)
        return chunkUnits(units, targetDuration)
    }

    /**
     * 对已估算好时长的句序列直接归并；切句与估算职责在调用方，本入口只做合并与二次切。
     *
     * @param units 句序列；空序列产出空块序列
     * @param targetDuration 单块目标时长（秒）；<=0 判 Invalid
     */
    fun chunkUnits(units: List<SpeechUnit>, targetDuration: Double): ChunkOutcome {
        if (targetDuration <= 0.0) {
            return ChunkOutcome.Invalid
        }

        val chunks = mutableListOf<SpeechChunk>()
        var resplitUnits = 0
        val currentText = StringBuilder()
        var currentDuration = 0.0
        var currentUnits = 0

        fun flushCurrent() {
            if (currentUnits > 0) {
                chunks.add(
                    SpeechChunk(
                        text = currentText.toString(),
                        duration = currentDuration,
                        resplit = false,
                        unitCount = currentUnits,
                    ),
                )
                currentText.clear()
                currentDuration = 0.0
                currentUnits = 0
            }
        }

        for (unit in units) {
            if (unit.duration > targetDuration) {
                // 超长句先封口当前块，再单独二次切开；原句不与其他句并块，避免块时长失控。
                flushCurrent()
                chunks.addAll(resplitUnit(unit, targetDuration))
                resplitUnits += 1
                continue
            }
            if (currentUnits > 0 && currentDuration + unit.duration > targetDuration) {
                flushCurrent()
            }
            currentText.append(unit.text)
            currentDuration += unit.duration
            currentUnits += 1
        }
        flushCurrent()

        return ChunkOutcome.Built(chunks = chunks, resplitCount = resplitUnits)
    }

    /** 按句读标点切句；空白片段不入序列，时长按字数除以语速估算。 */
    private fun splitSentences(text: String, charsPerSecond: Double): List<SpeechUnit> {
        val units = mutableListOf<SpeechUnit>()
        val builder = StringBuilder()

        fun flush() {
            val sentence = builder.toString()
            builder.clear()
            if (sentence.isBlank()) return
            units.add(SpeechUnit(text = sentence, duration = sentence.length / charsPerSecond))
        }

        for (ch in text) {
            builder.append(ch)
            if (ch in SENTENCE_END) flush()
        }
        flush()
        return units
    }

    /**
     * 超长句二次切分：按目标时长反推片数，字符尽量均分；每片时长 = 原句时长 / 片数。
     *
     * 为什么按字符均分而不是按时长均分：片内字数是唯一可静态量度的口径，时长估算
     * 本身就带误差；字符均分保证任意一片都不会因字数堆积而显著超长。
     */
    private fun resplitUnit(unit: SpeechUnit, targetDuration: Double): List<SpeechChunk> {
        if (unit.text.isBlank()) {
            return listOf(SpeechChunk(text = unit.text, duration = unit.duration, resplit = true, unitCount = 1))
        }
        val pieceCount = ceil(unit.duration / targetDuration).toInt().coerceAtLeast(1)
        val length = unit.text.length
        val base = length / pieceCount
        var remainder = length % pieceCount
        var cursor = 0
        val pieceDuration = unit.duration / pieceCount.toDouble()

        return (0 until pieceCount).map {
            val size = base + if (remainder > 0) {
                remainder -= 1
                1
            } else {
                0
            }
            val slice = unit.text.substring(cursor, cursor + size)
            cursor += size
            SpeechChunk(text = slice, duration = pieceDuration, resplit = true, unitCount = 1)
        }
    }
}
