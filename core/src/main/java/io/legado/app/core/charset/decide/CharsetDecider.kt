package io.legado.app.core.charset.decide

import io.legado.app.core.charset.probe.BomCheck
import io.legado.app.core.charset.probe.Utf8Validator
import io.legado.app.core.charset.score.AsciiScorer
import io.legado.app.core.charset.score.GbkScorer
import io.legado.app.core.charset.score.ScoreTable
import io.legado.app.core.charset.score.Utf16Scorer

/**
 * 编码决策：BOM 优先，其次打分最高者；证据不足时回退 UTF-8 并显式标注。
 */
object CharsetDecider {

    private const val LOW_CONFIDENCE = 0.35f // 低于此阈值视为证据不足，回退 UTF-8

    /**
     * nowMs 由调用方时钟注入，本件不读系统时钟；时间戳随 reason 透传留痕。
     */
    fun decide(bytes: ByteArray, nowMs: Long): DecideReport {
        // BOM 是最强证据，优先于一切打分
        val bom = BomCheck.detect(bytes)
        if (bom != null) return DecideReport(bom, 1f, "bom@$nowMs")

        val table = ScoreTable(
            utf8 = Utf8Validator.validRatio(bytes),
            gbk = GbkScorer.score(bytes),
            utf16le = Utf16Scorer.score(bytes, littleEndian = true),
            utf16be = Utf16Scorer.score(bytes, littleEndian = false),
            ascii = AsciiScorer.score(bytes),
        )
        val key = table.best()
        val confidence = when (key) {
            "gbk" -> table.gbk
            "utf16le" -> table.utf16le
            "utf16be" -> table.utf16be
            "ascii" -> table.ascii
            else -> table.utf8
        }

        return if (confidence < LOW_CONFIDENCE) {
            // 证据不足回退 UTF-8：reason 显式标 low-confidence，便于上层感知兜底发生过
            DecideReport("UTF-8", confidence, "low-confidence@$nowMs")
        } else {
            DecideReport(labelOf(key), confidence, "score@$nowMs")
        }
    }

    private fun labelOf(key: String): String = when (key) {
        "gbk" -> "GBK"
        "utf16le" -> "UTF-16LE"
        "utf16be" -> "UTF-16BE"
        "ascii" -> "ASCII"
        else -> "UTF-8"
    }
}
