package io.legado.app.core.text.layout.piece

/**
 * 散篇起排统计：篇数、五类种类各自数、十二类标记次数、平均 / 最长篇行数、另页起篇数。
 *
 * 〔口径〕计数器只在本类内部累加，对外只暴露只读快照，回执不得就地改计数；空输入全零。
 * 标记口径与 [Piece] / [StartDecision] / [CenterDecision] / [SignatureResult] 同系。
 */
class PieceStats {

    private var _pieceCount = 0
    private var _prefaceCount = 0
    private var _postscriptCount = 0
    private var _colophonCount = 0
    private var _letterCount = 0
    private var _otherCount = 0
    private var _invalidCount = 0
    private var _assumedCount = 0
    private var _untitledCount = 0
    private var _clampedCount = 0
    private var _inlineCount = 0
    private var _freshPageCount = 0
    private var _centeredCount = 0
    private var _signatureBlocksCount = 0
    private var _tooLongCount = 0
    private var _noSignatureCount = 0
    private var _tooWideCount = 0
    private var _lineTotal = 0
    private var _validPieceCount = 0
    private var _maxLineCount = 0

    /** 记录一趟散篇及其三份裁决回执。 */
    fun record(
        piece: Piece,
        start: StartDecision,
        center: CenterDecision,
        signature: SignatureResult,
    ) {
        _pieceCount += 1
        when (piece.kind) {
            PieceKind.PREFACE -> _prefaceCount += 1
            PieceKind.POSTSCRIPT -> _postscriptCount += 1
            PieceKind.COLOPHON -> _colophonCount += 1
            PieceKind.LETTER -> _letterCount += 1
            PieceKind.OTHER -> _otherCount += 1
        }
        if (piece.invalid) _invalidCount += 1
        if (piece.assumed) _assumedCount += 1
        if (piece.untitled) _untitledCount += 1
        if (start.clamped) _clampedCount += 1

        when (start.mode) {
            StartMode.INLINE -> _inlineCount += 1
            StartMode.FRESH_PAGE -> _freshPageCount += 1
        }

        when (center.mode) {
            CenterMode.CENTERED -> _centeredCount += 1
            CenterMode.SIGNATURE_BLOCKS -> _signatureBlocksCount += 1
            CenterMode.TOO_LONG -> _tooLongCount += 1
            CenterMode.BLOCK -> Unit
        }

        if (signature.noSignature) _noSignatureCount += 1
        if (signature.tooWide) _tooWideCount += 1

        if (!piece.invalid) {
            _lineTotal += piece.lineCount
            _validPieceCount += 1
            if (piece.lineCount > _maxLineCount) _maxLineCount = piece.lineCount
        }
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): PieceStatsSnapshot {
        val avg = if (_validPieceCount > 0) {
            _lineTotal.toDouble() / _validPieceCount
        } else {
            0.0
        }
        return PieceStatsSnapshot(
            pieceCount = _pieceCount,
            prefaceCount = _prefaceCount,
            postscriptCount = _postscriptCount,
            colophonCount = _colophonCount,
            letterCount = _letterCount,
            otherCount = _otherCount,
            invalidCount = _invalidCount,
            assumedCount = _assumedCount,
            untitledCount = _untitledCount,
            clampedCount = _clampedCount,
            inlineCount = _inlineCount,
            freshPageCount = _freshPageCount,
            centeredCount = _centeredCount,
            signatureBlocksCount = _signatureBlocksCount,
            tooLongCount = _tooLongCount,
            noSignatureCount = _noSignatureCount,
            tooWideCount = _tooWideCount,
            avgLineCount = avg,
            maxLineCount = _maxLineCount,
        )
    }

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无篇」。 */
        val Empty: PieceStatsSnapshot = PieceStatsSnapshot(
            pieceCount = 0,
            prefaceCount = 0, postscriptCount = 0, colophonCount = 0,
            letterCount = 0, otherCount = 0,
            invalidCount = 0, assumedCount = 0, untitledCount = 0, clampedCount = 0,
            inlineCount = 0, freshPageCount = 0,
            centeredCount = 0, signatureBlocksCount = 0, tooLongCount = 0,
            noSignatureCount = 0, tooWideCount = 0,
            avgLineCount = 0.0, maxLineCount = 0,
        )
    }
}

/**
 * 只读统计快照：口径与 [PieceStats] 一一对应。
 *
 * @property pieceCount 入参散篇数。
 * @property prefaceCount 序数。
 * @property postscriptCount 跋 / 后记数。
 * @property colophonCount 题跋识语数。
 * @property letterCount 书札数。
 * @property otherCount 其他（含未知回落）数。
 * @property invalidCount 非法篇次数（种类未知或行数非正）。
 * @property assumedCount 种类按其他档假设采用次数。
 * @property untitledCount 无题篇数。
 * @property clampedCount 填充比例越界钳回次数。
 * @property inlineCount 接排当前页篇数。
 * @property freshPageCount 另页起篇数。
 * @property centeredCount 居中篇数。
 * @property signatureBlocksCount 随落款贴底对齐篇数。
 * @property tooLongCount 超长不居中篇数。
 * @property noSignatureCount 无落款篇数。
 * @property tooWideCount 落款超半页宽篇数。
 * @property avgLineCount 有效篇平均行数（非法篇不计入）。
 * @property maxLineCount 有效篇最长行数。
 */
data class PieceStatsSnapshot(
    val pieceCount: Int,
    val prefaceCount: Int,
    val postscriptCount: Int,
    val colophonCount: Int,
    val letterCount: Int,
    val otherCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val untitledCount: Int,
    val clampedCount: Int,
    val inlineCount: Int,
    val freshPageCount: Int,
    val centeredCount: Int,
    val signatureBlocksCount: Int,
    val tooLongCount: Int,
    val noSignatureCount: Int,
    val tooWideCount: Int,
    val avgLineCount: Double,
    val maxLineCount: Int,
)
