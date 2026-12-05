package io.legado.app.core.a2.slug2

/**
 * slug2 标识化内核模型（包内自声明，不跨包引用）。
 *
 * 三态口径：
 * - [PLAIN] 正常：清洗、折叠、兜底均未介入，标识直出。
 * - [ASSUMED] 推定：空结果走了兜底词，或重名靠追加序号消解，结论是推定可用。
 * - [CLAMPED] 钳制：标识超长被按 `maxLen` 截到合法长度。
 * - [INVALID] 非法：分隔符不可用、兜底词清洗后仍为空，结果不可入键。
 */
enum class SlugMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 大小写折叠口径。
 *
 * [FOLD] / [LOWER] 一律折小写；[UPPER] 折大写；[KEEP] 原样保留。
 */
enum class SlugCase2 { FOLD, KEEP, UPPER, LOWER }

/**
 * 单条标识化回执（只读）。
 *
 * @param raw 原始输入
 * @param slug 清洗后的标识；[SlugMark2.INVALID] 时为空串
 * @param mark 三态标记
 * @param removedCount 被剔除 / 降级为分隔符的码点数
 * @param fallbackUsed 是否启用了空结果兜底词
 * @param sequence 重名追加的序号；0 表示未追加
 */
data class SlugResult2(
    val raw: String,
    val slug: String,
    val mark: SlugMark2,
    val removedCount: Int,
    val fallbackUsed: Boolean,
    val sequence: Int,
)

/**
 * 重名消解回执。
 *
 * @param slug 去重后的标识
 * @param sequence 追加序号；0 表示原名未撞名
 * @param mark 三态标记
 */
data class UniqueSlug2(
    val slug: String,
    val sequence: Int,
    val mark: SlugMark2,
)
