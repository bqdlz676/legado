package io.legado.app.core.a2.hash2

/**
 * 三态标记（包内自声明，不跨包引用）：
 * - PLAIN：正常指纹计算，无推定 / 钳制 / 非法情形。
 * - ASSUMED：空输入推定态；空串、纯空白无有效内容，指纹以基线留痕并由 emptyInput 显式标位。
 * - CLAMPED：越界钳制态；分段字数参数 ≤0 或大于文本长度，夹回合法段长。
 * - INVALID：非法条目态；碰撞分组内的空 / 纯空白条目留痕，不入正式分组。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 单段指纹回执：段序号、64 位指纹、三态标记。 */
data class SegmentFp2(val index: Int, val hash: Long, val mark: Mark2)

/**
 * 整袋指纹回执。
 * @param whole 整文 64 位指纹
 * @param segments 分段指纹列表；空输入恒为空列表
 * @param emptyInput 空输入显式标位；不能拿指纹值反推空输入（合法文本也可能恰好散列到基线附近）
 */
data class FingerprintBag2(val whole: Long, val segments: List<SegmentFp2>, val emptyInput: Boolean)

/** 碰撞分组：同一指纹下的成员原文列表；仅 size >= 2 才入组。 */
data class CollisionGroup2(val fingerprint: Long, val members: List<String>)
