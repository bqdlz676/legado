package io.legado.app.core.a2.dupx2

/**
 * 重名消歧内核算件 · 数据模型（辅助件）。
 *
 * 纯算口径：不持线程、不做 IO、不读系统时钟、无可变全局；三态全部用枚举，不散字符串。
 * 本包与 a2 下其他任何包互不 import。
 */

/**
 * 三态标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN] 分组与消歧正常完成，无推定、钳制、非法情形。
 * - [ASSUMED] 来源缺失推定态：条目 source 归一后为空，占位为同源待补，不冒充已核验来源。
 * - [CLAMPED] 组容量钳制态：同一撞名键条目超过 [Dupx2Kernel.MAX_GROUP_SIZE]，
 *   超出部分不进分组，单列在 [DupxOutcome.clamped]。
 * - [INVALID] 非法输入态：条目 name 归一后为空，不参与分组与消歧。
 *
 * 优先级：INVALID > ASSUMED > CLAMPED > PLAIN；一趟回执只记一个标记。
 */
enum class DupxMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 待消歧条目（不可变）：内部编号、展示名、来源标识。
 *
 * @param id 条目标识，回传方案时原样带回
 * @param name 展示名（撞名比对的主字段）
 * @param source 来源标识；空串表示来源缺失，走 ASSUMED 口径
 */
data class DupEntry(val id: String, val name: String, val source: String)

/**
 * 同名撞名组：归一撞名键、组内条目、是否跨来源。
 *
 * @param key 归一后的撞名键（小写、空白压平）
 * @param entries 组内条目，保留输入顺序
 * @param crossSource 组内出现 ≥2 个非空来源时为 true
 */
data class DupGroup(val key: String, val entries: List<DupEntry>, val crossSource: Boolean)

/**
 * 单条消歧方案：原展示名、最终空闲名、追加序号（0 表示未追加）。
 *
 * @param id 条目编号
 * @param original 原始展示名
 * @param finalName 避让后的最终名
 * @param suffix 追加的序号；未追加为 0
 */
data class RenamePlan(val id: String, val original: String, val finalName: String, val suffix: Int)

/**
 * 消歧回执只读快照：分组、单本、非法出局、容量钳制与方案清单分开列。
 *
 * @param groups 撞名组，按键首次出现顺序稳定排列
 * @param singletons 未撞名条目
 * @param invalid 归一后名为空的非法条目
 * @param clamped 超出组容量上限的条目
 * @param plans 按输入稳定顺序排出的消歧方案
 */
data class DupxOutcome(
    val groups: List<DupGroup>,
    val singletons: List<DupEntry>,
    val invalid: List<DupEntry>,
    val clamped: List<DupEntry>,
    val plans: List<RenamePlan>,
)
