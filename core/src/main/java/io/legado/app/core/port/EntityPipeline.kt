package io.legado.app.core.port

/**
 * FU-101 实体识别编排端口（core 纯 JVM 接缝；接口只给方法签名与 KDoc 契约，零实现）。
 *
 * 为什么需要它：名物 / 人物 / 地名 / 术语四类识别此前散在各自 Provider 内部，阅读页
 * 编排一旦直调某一具体 Provider 类，换实现、打桩断网 / 缺词库都做不到，也无法在纯
 * JVM 单测里断言「四类命中按什么顺序合并」。本端口把「对一段正文跑一遍编排、拿回统一
 * 命中清单」抽象出去：生产装配接既有 Provider 链，测试装配接内存假实现，调用方只认
 * [EntityPipeline] 接口，不持有任何具体 Provider 类型（R4：调用方 grep 不到实现类名）。
 *
 * 编排锚点（开写前 grep 命中的既有真实件；本端口只做编排入口，禁重写被调实现，R3）：
 *  - `core/src/main/java/io/legado/app/core/provider/EntityProvider.kt:10`
 *    `interface EntityProvider {` —— 名物查询缝，按名取 [EntityContent]。
 *  - `core/src/main/java/io/legado/app/core/provider/entity/EntityIndex.kt:46`
 *    `fun scan(text: String): List<Hit>` —— AC 自动机整文扫描，命中带起止下标。
 *  - `core/src/main/java/io/legado/app/core/provider/relation/PersonRelationProvider.kt:72`
 *    `interface PersonRelationProvider {` —— 人物关系边查询缝。
 *  - `core/src/main/java/io/legado/app/core/provider/measure/MeasureProvider.kt:13`
 *    `interface MeasureProvider {` —— 度量衡条目查询缝。
 *  - `core/src/main/java/io/legado/app/core/provider/ProviderRegistry.kt`
 *    `registerEntityDomain(...)` —— 名物域四件套批量登记入口。
 *
 * 边界：
 *  - 只做编排与结果合并；单类识别的打分 / 消歧归对应 Provider 与 core/person 域，本层
 *    不补第二套判据。
 *  - 失败以空清单 + 调用侧留痕表达，不抛异常穿透；任一 Provider 未登记不拖垮其余类别。
 *  - 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`。
 */
interface EntityPipeline {

    /**
     * 对正文 [text] 跑四类识别编排，返回统一命中清单。
     *
     * @param text 待识别正文；空串返回空清单。
     * @param ctx 上下文线索（出处书目、共现人物 id 等）；缺线索时对应判据留空，不猜。
     * @return 命中清单；顺序由装配层按登记序 / 置信度稳定排出，调用方不得静默只取首条。
     */
    fun detect(text: String, ctx: EntityContext): List<EntityHit>
}

/**
 * 命中实体的粗类别（编排域口径；不复用 core/text/layout/cooccur/MentionSpan.kt 的
 * `EntityKind`，避免同域类型撞名——R5 并存而非覆盖）。
 */
enum class EntityHitKind {
    /** 人物（D2 人物层候选）。 */
    PERSON,

    /** 地名（D3 地名层候选）。 */
    PLACE,

    /** 名物 / 器物 / 建筑（D1 名物表候选）。 */
    ARTIFACT,

    /** 术语 / 典故 / 度量等其余可识别项。 */
    TERM,
}

/**
 * 一条实体命中（纯 DTO，不携带平台句柄）。
 *
 * 下标口径（接缝类最常见缺陷：把字符下标写成字节下标）：
 *  - [start] / [end] 是正文字符下标（Kotlin `String` 的 UTF-16 码元口径），半开区间
 *    `[start, end)`，与 `String.substring(start, end)` 对齐；**不是字节偏移**。
 *  - 调用方回切原文必须用 [start] / [end]，不得按 UTF-8 字节长度重算。
 *
 * @param kind 粗类别，见 [EntityHitKind]。
 * @param start 命中起始下标（含）。
 * @param end 命中结束下标（不含）；约定 `0 <= start < end <= text.length`。
 * @param confidence 归一化置信度，区间 `[0.0, 1.0]`；1.0 为最强把握，0.0 为最弱。
 *   实现层不得返回区间外数值；区间外属坏数据，调用侧按不可信命中处理。
 */
data class EntityHit(
    val kind: EntityHitKind,
    val start: Int,
    val end: Int,
    val confidence: Double,
)

/**
 * 识别上下文线索（纯 DTO；缺线索为 `null` / 空表，编排层不据此硬猜）。
 *
 * @param bookHint 出处书目名；供上层留痕与跨书共现，识别判据不直接加权。
 * @param cooccurIds 同书 / 同段共现的已知人物 id；空表表示无共现线索。
 */
data class EntityContext(
    val bookHint: String? = null,
    val cooccurIds: List<String> = emptyList(),
)
