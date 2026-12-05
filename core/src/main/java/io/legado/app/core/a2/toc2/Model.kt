package io.legado.app.core.a2.toc2

/**
 * 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么用枚举而不是自由字符串：层级推断的「推定 / 钳制 / 非法」一旦散成字符串，
 * 上层展示与对账要到处写分支匹配；枚举收口后新增情形编译器可兜底检查。
 *
 * - [PLAIN] 正常：类别与层级都由序号 / 缩进直接判定，无兜底。
 * - [ASSUMED] 推定：标题序号缺失，层级由缩进或相邻条目兜底推定，可降权展示。
 * - [CLAMPED] 钳制：层级跳变超过一级，被钳回到合法父层级。
 * - [INVALID] 非法：条目为空或不可解析，不进入正式目录树。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 标题层级类别。
 *
 * 为什么分类别而不是只看缩进：同一本书缩进可能错位（空格 / Tab 混用），序号词
 * （卷 / 章 / 节）是比缩进更稳的层级锚点；两类信号在推断层交叉对账。
 */
enum class HeadingKind2 {
    /** 卷 / 部 / 辑 / 编：下属若干章，本身不承载正文。 */
    VOLUME,

    /** 章 / 回：正文章节主体。 */
    CHAPTER,

    /** 节 / 小节：章下属条目。 */
    SECTION,

    /** 平铺行：无序号词、缩进顶格，按平层级处理。 */
    FLAT,

    /** 类别无法识别：层级退化为只看缩进。 */
    UNKNOWN,
}

/**
 * 单行目录条目（平铺态）。
 *
 * @param raw 原始标题文本（含序号与前导空白之外的原文）
 * @param indent 前导缩进折算层级：每两个空格记一级，0 为顶格
 * @param number 解析出的序号文本；null 记无序号，走缩进推定口径
 * @param title 去掉序号后的标题正文
 * @param kind 标题类别
 * @param level 推断层级：VOLUME=0、CHAPTER=1、SECTION=2，其余由缩进推定
 * @param mark 三态标记
 */
data class TocLine2(
    val raw: String,
    val indent: Int,
    val number: String?,
    val title: String,
    val kind: HeadingKind2,
    val level: Int,
    val mark: Mark2,
)

/**
 * 树节点。
 *
 * @param id 平铺序序号（0 起），回源到原始条目次序
 * @param title 标题正文
 * @param level 层级（0 起）
 * @param kind 标题类别
 * @param children 子节点；内部就地挂载，出参仍按列表只读使用
 */
data class TocNode2(
    val id: Int,
    val title: String,
    val level: Int,
    val kind: HeadingKind2,
    val children: MutableList<TocNode2> = mutableListOf(),
)

/**
 * 目录树回执。
 *
 * @param roots 顶层节点序列
 * @param depth 最大深度；单层树 depth=1，空树 depth=0
 * @param repairedJumps 层级跳变被修补（钳回合法父层级）的条目数
 * @param assumedCount 推定条目数
 * @param clampedCount 钳制条目数
 * @param invalidCount 非法条目数
 * @param invalid 是否存在非法输入（空序列等）
 */
data class TocTree2(
    val roots: List<TocNode2>,
    val depth: Int,
    val repairedJumps: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val invalid: Boolean,
)
