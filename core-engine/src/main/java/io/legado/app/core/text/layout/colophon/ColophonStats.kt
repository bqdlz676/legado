package io.legado.app.core.text.layout.colophon

/**
 * 卷末落款记账：clamped / truncated / empty / collapsed / shifted 次数，末次落款字数、
 * 列数、落款区高与印章越界次数。计数器只在本类内部累加，对外只暴露只读快照，回执不得就地改计数。
 *
 * 〔记账口径〕clamped 来自规格钳制与贴位越框内钳；truncated 来自两列仍放不下；
 * empty 来自空文；collapsed 来自留白任一段塌陷；shifted 来自印章重叠向下让位；
 * sealOutOfBounds 单列印章原始候选越框次数，不并入 clamped。
 */
class ColophonStats {

    private var _clamped = 0
    private var _truncated = 0
    private var _empty = 0
    private var _collapsed = 0
    private var _shifted = 0
    private var _sealOutOfBounds = 0
    private var _charCount = 0
    private var _columns = 0
    private var _signatureAreaPx = 0

    /** 记录一笔规格：钳制记 clamped。 */
    fun record(spec: ColophonSpec) {
        if (spec.clamped) _clamped += 1
    }

    /** 记录一次排版：截断记 truncated，空文记 empty；回写字数与列数（末次为准）。 */
    fun record(block: SignatureBlockResult) {
        if (block.truncated) _truncated += 1
        if (block.empty) _empty += 1
        _charCount = block.charCount
        _columns = block.columns
    }

    /** 记录一次贴位：越框钳记 clamped，重叠让位记 shifted，原始越界记印章越界次数。 */
    fun record(anchor: SealAnchorResult) {
        if (anchor.clamped) _clamped += 1
        if (anchor.shifted) _shifted += 1
        if (anchor.outOfBounds) _sealOutOfBounds += 1
    }

    /** 记录一次留白拆分：任一段塌陷记 collapsed；回写落款区高（末次为准）。 */
    fun record(split: WhitespaceSplit) {
        if (split.topCollapsed || split.signatureCollapsed || split.bottomCollapsed) _collapsed += 1
        _signatureAreaPx = split.signaturePx
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): ColophonStatsSnapshot =
        ColophonStatsSnapshot(
            clamped = _clamped,
            truncated = _truncated,
            empty = _empty,
            collapsed = _collapsed,
            shifted = _shifted,
            sealOutOfBounds = _sealOutOfBounds,
            charCount = _charCount,
            columns = _columns,
            signatureAreaPx = _signatureAreaPx,
        )

    companion object {

        /** 空统计：各次数归零，末次尺寸为 0。 */
        val Empty: ColophonStatsSnapshot =
            ColophonStatsSnapshot(
                clamped = 0,
                truncated = 0,
                empty = 0,
                collapsed = 0,
                shifted = 0,
                sealOutOfBounds = 0,
                charCount = 0,
                columns = 0,
                signatureAreaPx = 0,
            )
    }
}

/**
 * 只读统计快照：口径与 [ColophonStats] 一一对应。
 *
 * @property clamped 规格钳制 + 贴位越框内钳次数。
 * @property truncated 两列仍放不下、只取前 N 的次数。
 * @property empty 空文落款次数。
 * @property collapsed 留白任一段 ≤0 的次数。
 * @property shifted 印章与落款重叠向下让位次数。
 * @property sealOutOfBounds 印章原始候选越框次数。
 * @property charCount 末次落款落格字数。
 * @property columns 末次落款列数。
 * @property signatureAreaPx 末次落款区预留高（px）。
 */
data class ColophonStatsSnapshot(
    val clamped: Int,
    val truncated: Int,
    val empty: Int,
    val collapsed: Int,
    val shifted: Int,
    val sealOutOfBounds: Int,
    val charCount: Int,
    val columns: Int,
    val signatureAreaPx: Int,
)
