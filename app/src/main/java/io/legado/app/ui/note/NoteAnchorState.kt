package io.legado.app.ui.note

/**
 * WB307 · 笔记段落锚定与失效回退判定的封闭状态族（纯 Kotlin，零平台依赖，普通 JVM 可单测）。
 *
 * 为什么存在：笔记保存时记下「锚点原文 + 旧段落偏移」；正文随后被编辑、增删段落或整体
 * 改写后，旧落点会失配。把旧笔记钉回新正文的裁决规则不依赖 Android 控件、不读时钟、
 * 不碰全局状态，沉在 ui 包内纯函数件，接线层只把裁决结果贴到列表上。本件不 import
 * `android.*` / `androidx.*`，边界全部走 sealed 分支，禁 `null` 兜底、禁静默降级。
 *
 * 〔裁决顺序〕原文锚定命中优先：先在当前正文里找锚点原文；唯一命中直接钉回；多处命中按
 * 前后文窗口消歧，前后文不可辨时取正文首现（确定序，不猜第二落点）。原文失效后按旧段落
 * 偏移回退：偏移仍在段落范围内且目标段非空，回退到该段；偏移越界、目标段为空或整段被
 * 改写，落孤立态，原值与原因随状态带出，供上层提示 / 人工找回。
 *
 * 〔口径冻结〕段落以换行符切分，段落偏移 0 起始；字符区间为半开 `[start, end)`，0 起始；
 * 前后文指纹只做原样逐字比对，不做繁简 / 异体归一；同一输入两次裁决结果逐字段一致。
 */

/**
 * 锚定口径：记录落点是靠哪一级线索找回的，供接线层区分「原位命中」与「回退钉回」。
 */
enum class AnchorStrategy {
    /** 锚点原文在当前正文唯一子串命中（最稳落点，非近似）。 */
    EXACT_UNIQUE,

    /** 多处命中，前后文指纹可辨，按距旧段落偏移最近消歧落点。 */
    CONTEXT_DISAMBIGUATED,

    /** 多处命中且前后文指纹相同不可辨，按正文出现顺序取首现（确定序，不并列交人工）。 */
    FIRST_OCCURRENCE,

    /** 锚点原文已不在，按旧段落偏移回退钉回目标段。 */
    PARAGRAPH_FALLBACK,
}

/**
 * 输入拒绝原因码：脏数据整案拒绝，不解释为「已定位到某处」，待数据补齐后可重试。
 */
enum class RejectReason {
    /** 笔记正文为空（含纯空白字符），无段落可锚定。 */
    EMPTY_BODY,

    /** 锚点原文为空白串，无身份线索可匹配。 */
    BLANK_ANCHOR,

    /** 前后文窗口为负值，指纹通道不可用。 */
    INVALID_WINDOW,

    /** 旧段落偏移为负值，记录不可用。 */
    INVALID_OFFSET,
}

/**
 * 孤立态失败原因：锚点与段落偏移两条通道落空后，区分落空方式，供上层回显不同提示。
 */
enum class OrphanReason {
    /** 旧段落偏移越过正文末尾（偏移 ≥ 段落条数），目标段不存在。 */
    OFFSET_OUT_OF_RANGE,

    /** 回退目标段存在但为空白段，无可贴回的有效内容。 */
    BLANK_TARGET_PARAGRAPH,

    /** 正文被整体替换：锚点零次出现，旧段落槽位虽在但与锚点无共同字符，整段已被改写。 */
    BODY_REPLACED,
}

/**
 * 锚定裁决封闭结果：已钉回 / 段落回退 / 孤立 / 拒绝 四态互斥，全部可空判断在类型层
 * 显式表达，禁 `null`。
 */
sealed interface NoteAnchorState {

    /**
     * 已钉回：锚点原文在当前正文命中，落点为某段内的半开字符区间。
     *
     * @param paragraphIndex 命中段落序号（0 起始）
     * @param charStart 区间起点下标（含）
     * @param charEnd 区间终点下标（不含）
     * @param strategy 命中口径
     */
    data class Anchored(
        val paragraphIndex: Int,
        val charStart: Int,
        val charEnd: Int,
        val strategy: AnchorStrategy,
    ) : NoteAnchorState

    /**
     * 段落回退：锚点原文已不在，按旧段落偏移钉回目标段；旧偏移随状态带出备查。
     *
     * @param paragraphIndex 回退落点段落序号（即旧段落偏移的合法落点）
     * @param strategy 固定 [AnchorStrategy.PARAGRAPH_FALLBACK]
     * @param message 回退原因短句，可直接展示核对
     */
    data class FallbackParagraph(
        val paragraphIndex: Int,
        val strategy: AnchorStrategy,
        val message: String,
    ) : NoteAnchorState

    /**
     * 孤立态：两条定位通道均落空；原值不丢，随失败原因带出待人工找回。
     *
     * @param reason 落空方式
     * @param message 失效原因短句
     */
    data class Orphaned(
        val reason: OrphanReason,
        val message: String,
    ) : NoteAnchorState

    /**
     * 输入拒绝：脏数据整案拒绝；不就近取相邻段落 / 默认偏移兜底。
     *
     * @param reason 拒绝原因码
     * @param message 拒绝原因短句
     */
    data class Rejected(
        val reason: RejectReason,
        val message: String,
    ) : NoteAnchorState
}
