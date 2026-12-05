package io.legado.app.core.a2.diff2

/**
 * 文本差异三态标记（包内自声明，不跨包引用）：
 * - PLAIN：前后缀裁剪 / LCS 片段 / 块合并正常，无推定、钳制、非法情形。
 * - ASSUMED：空输入推定态；新旧串皆空，回执留空结构，不冒充有效差异。
 * - CLAMPED：阈值降级态；任一串超 LCS 预算，整段降级为替换，不跑完整 DP。
 * - INVALID：非法条目态；LCS 预算阈值非正，回执兜底整段替换并标脏。
 */
enum class DiffMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 差异操作体例：保留旧文、删旧文、插新文。 */
enum class DiffOp2 { KEEP, DELETE, INSERT }

/**
 * 单个差异块。
 * @param oldStart 旧串下标起（含）
 * @param oldEnd 旧串下标止（不含）；INSERT 块新旧下标相同
 * @param newStart 新串下标起（含）
 * @param newEnd 新串下标止（不含）；DELETE 块新旧下标相同
 * @param text 块内文本
 */
data class DiffBlock2(
    val op: DiffOp2,
    val oldStart: Int,
    val oldEnd: Int,
    val newStart: Int,
    val newEnd: Int,
    val text: String,
)

/**
 * 一次文本差异回执。
 * @param blocks 合并后的差异块序列
 * @param commonPrefix 公共前缀字数
 * @param commonSuffix 公共后缀字数
 * @param lcsLength 最长公共子序列长度（前缀 / 后缀 + 中段 LCS）
 * @param degraded 是否走了阈值降级整段替换
 * @param mark 三态标记
 */
data class DiffResult2(
    val blocks: List<DiffBlock2>,
    val commonPrefix: Int,
    val commonSuffix: Int,
    val lcsLength: Int,
    val degraded: Boolean,
    val mark: DiffMark2,
)
