package io.legado.app.core.a2.merge2

/**
 * merge2 辅助件：三态标记、变更分类、冲突区间、去重回执、合并结果回执。
 *
 * 本包自声明三态，不跨包引用；与既有 syncx2 / meta2 / refresh2 / text 下的合并实现并存作对照。
 */

/**
 * 三态标记（包内自声明）：
 * - [PLAIN] 三方逐行对齐，无推定、补位、冲突。
 * - [ASSUMED] 推定态：ours 与 theirs 改成同一文本（双方合意），或相邻重复行被去重。
 * - [CLAMPED] 钳制态：某一侧行表偏短，缺行按存在侧内容补位收口。
 * - [INVALID] 非法态：存在未消解冲突区间（两侧同时改动且不一致）；三侧行表全空亦归此态。
 */
enum class Merge2Probe2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单行变更分类（相对 base）。
 *
 * - [UNCHANGED] ours / theirs 都与 base 一致。
 * - [OURS_ONLY] 仅 ours 改动，theirs 保持 base。
 * - [THEIRS_ONLY] 仅 theirs 改动，ours 保持 base。
 * - [BOTH_AGREE] 两侧都改动但改成同一文本。
 * - [CONFLICT] 两侧都改动且文本不一致，需人工裁决。
 */
enum class Merge2Change2 { UNCHANGED, OURS_ONLY, THEIRS_ONLY, BOTH_AGREE, CONFLICT }

/**
 * 冲突区间回执：对齐到行号，留存两侧文本与成因。
 *
 * @param startLine 冲突起始行号（0 起，对齐口径）
 * @param endLine 冲突结束行号（含）
 * @param ours ours 侧冲突文本
 * @param theirs theirs 侧冲突文本
 * @param reason 冲突成因说明
 */
data class Merge2Conflict2(
    val startLine: Int,
    val endLine: Int,
    val ours: String,
    val theirs: String,
    val reason: String,
)

/**
 * 相邻重复行去重回执。
 *
 * @param lines 去重后行序列（保留首次出现）
 * @param removed 剔除的相邻重复行数
 */
data class Merge2Dedup2(val lines: List<String>, val removed: Int)

/**
 * 三方合并结果回执。
 *
 * @param lines 合并后行序列（已做相邻重复去重）
 * @param conflicts 未消解冲突区间（空集表示自动合并干净）
 * @param dedupRemoved 合并链路中剔除的相邻重复行数
 * @param paddedCount 因行表偏短补位收口的行数
 * @param mark 整份结果三态标记
 */
data class Merge2Result2(
    val lines: List<String>,
    val conflicts: List<Merge2Conflict2>,
    val dedupRemoved: Int,
    val paddedCount: Int,
    val mark: Merge2Probe2,
)
