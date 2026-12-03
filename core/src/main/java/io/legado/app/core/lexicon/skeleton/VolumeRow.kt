package io.legado.app.core.lexicon.skeleton

/**
 * 一卷 / 一篇 / 一回骨架记录：书内一行号区间 + 卷次号 + 卷篇名 + 字符数 + 注记。
 *
 * 为什么按行号区间而不是页码：落文正文以物理行入库，典故 / 注疏反查卷次时给出行号即可命中；
 * 区间口径含两端（startLine 与 endLine 都算本卷），与 [SkeletonLookup.volumeAt] 的二分裁决一致。
 *
 * @property book 书名（与 book_skeleton.tsv 首列一致，同名书以各自表内分组隔离，不串表）。
 * @property volumeNo 卷次号（原表 `volume_no` 列；缺口标签可能带前缀，比对归 GapIndex 兜底）。
 * @property volumeTitle 卷 / 篇 / 回名。
 * @property startLine 区间起始行（含）。
 * @property endLine 区间结束行（含）。
 * @property charCount 本卷字符数（原表 `char_count`，仅供目录树展示与对账，不参与命中裁决）。
 * @property note 原表注记列；空表为空串，不填默认值。
 */
data class VolumeRow(
    val book: String,
    val volumeNo: String,
    val volumeTitle: String,
    val startLine: Int,
    val endLine: Int,
    val charCount: Int,
    val note: String,
)
