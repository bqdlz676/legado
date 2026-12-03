package io.legado.app.core.annotate

/**
 * 导出模板选择状态机：模板封闭集 + 字段集模型 + 裁剪 / 必填 / 拒绝封闭状态与事件，纯规则内核
 * （零平台依赖，纯 JVM 可测）。
 *
 * 为什么归 core：「按导出模板（纯文本 / 卡片 / Markdown 三档）裁剪批注字段集、校验必填字段、
 * 字段顺序与空值处理」是给定模板键与字段表后的纯规则判定；不读皮肤字号、不起线程、不写文件系统。
 * 字段的实际文本渲染、分片、落盘与分享面板归接线层，本件只持有模型、状态类型与阈值常量。
 *
 * 〔与既有 annotate 件的分工〕
 * - [AnnotationExport] 管「条目怎么分组、去重、渲染成纯文本与 Markdown 片段」（按书章 / 时间 / 标签
 *   三种组织方式 + 段落级分片）；本件管「每条批注在某档模板下保留哪些字段、按什么序、必填是否齐」，
 *   两套导出组织分域并存，互不调用（冲突矩阵见写码报告）。
 * - [AnnotationListGrouper] 管列表展示分组（章节 / 作者 / 不分组），面向屏幕列表，不涉导出字段裁剪。
 * - `AnnotationReplyFolder`（WB113）管回复楼层折叠，属线程结构分域，不参与导出字段取舍。
 *
 * 〔口径冻结〕
 * - 模板为封闭三档：纯文本 / 卡片 / Markdown；未登记模板键落 [TemplateState.Rejected]，禁猜默认档。
 * - 必填字段缺失为显式 [TemplateState.MissingRequired] 态，缺项名逐条列出，禁静默补齐默认值。
 * - 字段重复、字段集为空、字段数超上限、字段名超长均为显式拒绝分支；空值（null / 空白串）字段保留不丢，
 *   是否在渲染层隐藏空行由 [AnnotationExport] 一侧决定，本件不裁空值。
 * - 阈值集中在本对象常量区，KDoc 写明兜底理由，不在分支里散落魔法数。
 */
object ExportTemplateState {

    /**
     * 单条导出字段数上限。
     *
     * 兜底取值：规格切片与功能约束均未载明单条批注导出的字段个数上限（W21：规格无条目，记兜底理由）。
     * 既有 [AnnotationExport.ExportAnnotation] 实体共 9 个字段（书名 / 章序号 / 章标题 / 摘录 / 批注 /
     * 回复 / 标签 / 时间 / 次数）；取 12 覆盖既有字段并留少量自定义字段余量，超出整批拒绝，不在内核里
     * 静默裁尾字段。
     */
    const val MAX_FIELD_COUNT: Int = 12

    /**
     * 单字段名长度上限（字符数）。
     *
     * 兜底取值：规格未载明字段名长度；既有实体字段名最长为 `occurrenceCount`（15 字符）。取 32 覆盖
     * 驼峰命名余量；超长字段名整体落拒绝分支，不在内核里截断字段名。
     */
    const val MAX_FIELD_NAME_LENGTH: Int = 32

    /** 字段键：原文摘录（批注锚定的正文片段）。 */
    const val FIELD_EXCERPT: String = "excerpt"

    /** 字段键：批注正文（批注者写下的备注；空串表示仅划线无批注）。 */
    const val FIELD_NOTE: String = "note"

    /** 字段键：书名。 */
    const val FIELD_BOOK_TITLE: String = "bookTitle"

    /** 字段键：章标题。 */
    const val FIELD_CHAPTER_TITLE: String = "chapterTitle"

    /** 字段键：标签列表。 */
    const val FIELD_TAGS: String = "tags"

    /** 字段键：回复正文列表。 */
    const val FIELD_REPLIES: String = "replies"

    /** 字段键：批注时刻（毫秒时间戳）。 */
    const val FIELD_TIMESTAMP: String = "timestamp"

    /**
     * 导出模板封闭集：纯文本 / 卡片 / Markdown 三档；每档自带默认字段序与必填字段表。
     *
     * @param code 口径字符串键；上层（配置 / 持久化）通常存键名，枚举映射集中在 [fromCode]
     * @param displayName 模板人话名，供拒绝 / 回显文案使用
     * @param defaultOrder 本档默认字段序；裁剪后输出字段按此序稳定排列
     * @param required 本档必填字段名表；请求字段集缺任一项即落 [TemplateState.MissingRequired]
     */
    enum class ExportTemplate(
        val code: String,
        val displayName: String,
        val defaultOrder: List<String>,
        val required: List<String>,
    ) {
        /** 纯文本档：轻量行式输出，默认序 摘录 → 批注 → 书名 → 章标题 → 时间。 */
        PlainText(
            code = "plain",
            displayName = "纯文本",
            defaultOrder = listOf(
                FIELD_EXCERPT,
                FIELD_NOTE,
                FIELD_BOOK_TITLE,
                FIELD_CHAPTER_TITLE,
                FIELD_TIMESTAMP,
            ),
            required = listOf(FIELD_EXCERPT),
        ),

        /** 卡片档：书与章锚点前置，默认序 书名 → 章标题 → 摘录 → 批注 → 标签 → 时间。 */
        Card(
            code = "card",
            displayName = "卡片",
            defaultOrder = listOf(
                FIELD_BOOK_TITLE,
                FIELD_CHAPTER_TITLE,
                FIELD_EXCERPT,
                FIELD_NOTE,
                FIELD_TAGS,
                FIELD_TIMESTAMP,
            ),
            required = listOf(FIELD_BOOK_TITLE, FIELD_EXCERPT),
        ),

        /** Markdown 档：含回复层级，默认序 摘录 → 批注 → 书名 → 章标题 → 标签 → 回复 → 时间。 */
        Markdown(
            code = "markdown",
            displayName = "Markdown",
            defaultOrder = listOf(
                FIELD_EXCERPT,
                FIELD_NOTE,
                FIELD_BOOK_TITLE,
                FIELD_CHAPTER_TITLE,
                FIELD_TAGS,
                FIELD_REPLIES,
                FIELD_TIMESTAMP,
            ),
            required = listOf(FIELD_EXCERPT, FIELD_BOOK_TITLE),
        );

        companion object {
            /**
             * 模板键 → 枚举；兼容英文码与中文别名，未知键返回 null，交入口落拒绝态。
             *
             * @param code 原始键名；null / 纯空白视为未知模板
             */
            fun fromCode(code: String?): ExportTemplate? = when (code?.trim()) {
                "plain", "text", "纯文本" -> PlainText
                "card", "卡片" -> Card
                "markdown", "md", "Markdown" -> Markdown
                else -> null
            }
        }
    }

    /**
     * 待裁剪字段（不可变纯数据；规划函数只读它，不就地改动）。
     *
     * @param name 字段键；取值口径见 `FIELD_*` 常量，也允许调用方带模板外字段（附在模板序之后）
     * @param value 字段值；null / 空白串表示空值，空值字段保留不丢，不在内核里补默认值
     */
    data class ExportField(
        val name: String,
        val value: String?,
    )

    /**
     * 拒绝原因码：每条拒绝快照带原因码与可展示细节，不解释为「裁剪已完成」。
     */
    enum class RejectReason {
        /** 模板键未登记到封闭三档。 */
        UnknownTemplate,

        /** 请求字段集为空（裁剪前即无字段）。 */
        EmptyFieldSet,

        /** 同一字段名出现多次（去空白后比较）。 */
        DuplicateField,

        /** 字段条数超过 [MAX_FIELD_COUNT]。 */
        FieldCountExceeded,

        /** 某字段名长度超过 [MAX_FIELD_NAME_LENGTH]。 */
        FieldNameTooLong,
    }

    /**
     * 裁剪封闭三态：已裁剪 / 必填缺失 / 拒绝；三态互斥，禁 `null`。
     */
    sealed interface TemplateState {

        /**
         * 已裁剪：模板与字段集均通过校验；[fields] 按模板默认序稳定排列，空值字段原样保留。
         *
         * @param template 命中的导出模板
         * @param fields 裁剪并定序后的字段清单；[fieldCount] 等于其条数
         * @param fieldCount 裁剪后字段数，随状态携带便于上层计数核对
         */
        data class Pruned(
            val template: ExportTemplate,
            val fields: List<ExportField>,
            val fieldCount: Int,
        ) : TemplateState

        /**
         * 必填缺失：模板可识别，但请求字段集缺必填项；[missing] 按模板必填序列出缺项名，
         * 缺项不静默补齐，待上层补字段后重试。
         *
         * @param template 命中的导出模板
         * @param missing 缺失的必填字段名清单（模板必填序）
         */
        data class MissingRequired(
            val template: ExportTemplate,
            val missing: List<String>,
        ) : TemplateState

        /**
         * 拒绝：输入不成立（模板未知 / 字段集空 / 字段重复 / 超上限 / 字段名超长），不产出裁剪结果。
         *
         * @param reason 拒绝原因码
         * @param detail 可直接展示给上层核对的中文短句
         * @param offending 触发拒绝的字段名 / 模板键；无明确单一项时为 null
         */
        data class Rejected(
            val reason: RejectReason,
            val detail: String,
            val offending: String?,
        ) : TemplateState
    }

    /**
     * 状态机输入事件：规划函数按事件口径消费，纯函数不持有事件队列。
     */
    sealed interface TemplateEvent {

        /**
         * 提交一次模板裁剪请求；由规划入口构造 [TemplateState]。
         *
         * @param templateKey 模板口径键；null / 未登记落 [TemplateState.Rejected]
         * @param fields 请求字段集（顺序任意，入口内按模板序重排；不就地改动）
         */
        data class Plan(
            val templateKey: String?,
            val fields: List<ExportField>,
        ) : TemplateEvent

        /** 重置：清空当前裁剪结果，回到待输入态；展示层消费，内核不保留历史状态。 */
        data object Reset : TemplateEvent
    }
}
