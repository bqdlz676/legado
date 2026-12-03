package io.legado.app.core.annotate

/**
 * 批注导出分卷切分状态机：条目模型 + 卷容量配置 + 卷结果模型 + 切分封闭状态与事件，纯规则内核
 * （零平台依赖，纯 JVM 可测；不读时钟、不持有视图、不 import `android.*` / `androidx.*` 与
 * `io.legado.app.ui.*`）。
 *
 * 为什么归 core：「给定一批待导出条目，按每卷条数与字符量双阈值贪心切成若干卷、卷名带三位补零序号、
 * 末卷不足不回填、超总卷数上限整单拒绝」是不依赖阅读页、不依赖持久化的纯口径判定；本件只持有模型、
 * 状态类型与阈值常量，贪心装卷的纯函数实现见 [ExportVolumeSplitter]。
 *
 * 〔与既有 annotate 件的分工〕
 * - [AnnotationExport] 管「条目分组、去重、渲染成纯文本 / Markdown 片段」，其 `ExportChunk` 是
 *   单篇文档内部按段落条序做的条数分片（[AnnotationExport.ENTRIES_PER_CHUNK]），不带字符量阈值、
 *   不带总卷数上限、不出三位补零卷名；本件管「跨多卷的批次级分卷」，两套切片分域并存，互不调用
 *   （冲突矩阵见写码报告）。
 * - [ExportTemplateState] 管「每条批注在某档模板下保留哪些字段、必填是否齐」；本件不做字段裁剪、
 *   不做条目排序，只按输入给定次序装卷。
 * - 条目文本如何渲染、分卷落盘与分享面板归接线层；本件不联网、不写文件系统，全部产出为内存结构体。
 *
 * 〔口径冻结〕
 * - 卷序号 1 起始，卷名 = 前缀 + 三位补零序号（001、002…）；末卷条目与字符量不足一卷，原样保留不填充。
 * - 贪心装卷：当前卷还容得下（条数未到上限且加入后字符量未超上限）就装入，否则闭卷开新卷；
 *   单条字符量超字符上限整单拒绝，不静默丢弃、不拆条。
 * - 总卷数超上限为显式拒绝分支，携带需卷数与上限；空条目、条数上限非正、字符上限非正、卷名前缀空、
 *   单条超字符上限均为显式拒绝分支，禁 `null` 兜底、禁默认值降级、禁猜默认前缀。
 * - 定序：卷内条目次序与输入列表一致；同输入两次切分结果确定且幂等，不依赖 hash 序。
 */
object ExportVolumeState {

    /**
     * 每卷条数上限（兜底默认值）。
     *
     * 兜底取值（W21：规格无条目）：已检索 `docs/落文-规格切片/` 全切片、
     * `docs/落文-规格切片/落文-原文-03-阅读进度云同步.md` §2「导出批注集」与
     * `docs/落文-规格切片/落文-原文-04-八项新功能.md` §8「注释/批注播放」，均未约定每卷条目数。
     * 取与同包 [AnnotationExport.ENTRIES_PER_CHUNK]（`AnnotationExport.kt:30`）同一档 20：
     * 既有段落分片即以 20 条为一档，本件条数口径与之对齐，避免域内两套条数档；字符量阈值另由
     * [DEFAULT_CHARS_PER_VOLUME] 约束，条数先到或字符先到均触发闭卷。
     */
    const val DEFAULT_ENTRIES_PER_VOLUME: Int = 20

    /**
     * 每卷字符量上限（兜底默认值，单位：字符）。
     *
     * 兜底取值（W21：规格无条目）：规格切片与功能约束均未载明单卷字符量。注意不借用
     * [AnnotationExport.MAX_EXCERPT_CHARS]（`AnnotationExport.kt:27`，120 字）：该口径是
     * 「单条摘录长度」，超限落 Truncated 留痕而非整单拒绝，语义与「单卷累计字符量」不同，故不套用。
     * 按每卷 20 条、单条摘录 + 批注日常 ≤200 字符估算，取 4_000 字符 / 卷；阈值集中此处定义，
     * 不在分支里散落魔法数。
     */
    const val DEFAULT_CHARS_PER_VOLUME: Int = 4_000

    /**
     * 总卷数上限（兜底默认值）：整批切出的卷数超过该值即整单拒绝并报需卷数。
     *
     * 兜底取值（W21：规格无条目）：规格未载明批次分卷总数。按每卷 20 条估算，12 卷覆盖约 240 条
     * 常规批注批次；超出说明批次异常（脏数据 / 外部导入），由上层收敛，内核不在切分时静默裁尾条目。
     */
    const val DEFAULT_MAX_VOLUMES: Int = 12

    /**
     * 卷名前缀兜底默认值；前缀为空串 / 纯空白为显式拒绝分支，不猜默认前缀。
     */
    const val DEFAULT_VOLUME_PREFIX: String = "批注导出"

    /** 卷名序号补零位数：三位（001、002…）；序号超过三位按原值展开，不截断高位。 */
    const val VOLUME_NAME_ORDINAL_WIDTH: Int = 3

    /**
     * 待导出条目（不可变纯数据；拒绝分支也保留原值，供上层回显）。
     *
     * @param ordinal 条目在输入列表中的下标（0 起始）；卷内次序与输入一致，不重排
     * @param charCount 该条目导出文本的字符数；非负，超字符上限整单拒绝
     */
    data class VolumeEntry(
        val ordinal: Int,
        val charCount: Int,
    )

    /**
     * 卷容量配置（不可变纯数据）；四项阈值集中一处，调用方不自行拼魔法数。
     *
     * @param entriesPerVolume 每卷条数上限（必须为正）
     * @param charsPerVolume 每卷字符量上限（必须为正）
     * @param maxVolumes 总卷数上限；非正时按「任何非空批次都超限」落入总卷数超限拒绝
     * @param namePrefix 卷名前缀；空白为显式拒绝分支
     */
    data class VolumeConfig(
        val entriesPerVolume: Int,
        val charsPerVolume: Int,
        val maxVolumes: Int,
        val namePrefix: String,
    ) {
        companion object {
            /** 兜底默认配置：四项阈值取本对象常量区默认值，供未显式传参的调用方使用。 */
            fun default(): VolumeConfig = VolumeConfig(
                entriesPerVolume = DEFAULT_ENTRIES_PER_VOLUME,
                charsPerVolume = DEFAULT_CHARS_PER_VOLUME,
                maxVolumes = DEFAULT_MAX_VOLUMES,
                namePrefix = DEFAULT_VOLUME_PREFIX,
            )
        }
    }

    /**
     * 切出的一卷：携带序号、起止条目下标、条目数、字符合计与卷名。
     *
     * @param ordinal 卷序号（1 起始）
     * @param startIndex 本卷起始条目下标（0 起始，含）
     * @param endIndexExclusive 本卷结束条目下标（不含）；[startIndex] 到 [endIndexExclusive] 即本卷条目区间
     * @param entryCount 本卷条目数
     * @param charTotal 本卷字符合计
     * @param name 卷名 = 前缀 + 三位补零序号
     */
    data class ExportVolume(
        val ordinal: Int,
        val startIndex: Int,
        val endIndexExclusive: Int,
        val entryCount: Int,
        val charTotal: Int,
        val name: String,
    )

    /**
     * 分卷切分封闭状态：未切分 / 已切分 / 拒绝三族互斥，禁 `null`。
     */
    sealed interface VolumeSplitState {

        /** 未切分：尚未收到有效条目与配置，不解释为「已切出空卷」。 */
        data object Unsplit : VolumeSplitState

        /**
         * 已切分：[volumes] 按卷序号升序，[totalEntryCount] 为输入条目总数。
         *
         * @param volumes 切出的卷清单（末卷原样，不填充）
         * @param totalEntryCount 输入条目总数
         */
        data class Split(
            val volumes: List<ExportVolume>,
            val totalEntryCount: Int,
        ) : VolumeSplitState

        /**
         * 拒绝族：输入或配置非法，整批退回；各子态携带涉事条目 / 阈值与可核对原因，
         * 不静默截断、不丢原值。
         */
        sealed interface Rejected : VolumeSplitState {

            /** 可直接展示给上层核对的中文短句。 */
            val reason: String
        }

        /**
         * 条目为空：无条目可切分，不产出空卷。
         *
         * @param reason 可核对原因短句
         */
        data class EmptyEntries(
            override val reason: String,
        ) : Rejected

        /**
         * 条数上限非正：每卷条数上限 ≤ 0，装卷口径非法。
         *
         * @param declaredLimit 非法声明的条数上限
         * @param reason 可核对原因短句
         */
        data class NonPositiveEntryLimit(
            val declaredLimit: Int,
            override val reason: String,
        ) : Rejected

        /**
         * 字符上限非正：每卷字符量上限 ≤ 0，装卷口径非法。
         *
         * @param declaredLimit 非法声明的字符上限
         * @param reason 可核对原因短句
         */
        data class NonPositiveCharLimit(
            val declaredLimit: Int,
            override val reason: String,
        ) : Rejected

        /**
         * 总卷数超上限：贪心切分所需卷数超过 [maxVolumes]；[neededVolumes] 为按阈值实算的需卷数。
         *
         * @param maxVolumes 生效的总卷数上限
         * @param neededVolumes 实算所需卷数
         * @param reason 可核对原因短句
         */
        data class MaxVolumesExceeded(
            val maxVolumes: Int,
            val neededVolumes: Int,
            override val reason: String,
        ) : Rejected

        /**
         * 单条超字符上限：某条目字符量超过每卷字符上限；单条无法单独成卷，整单拒绝，不静默丢弃。
         *
         * @param entryOrdinal 涉事条目下标（0 起始）
         * @param charCount 该条目实测字符数
         * @param limit 生效的字符上限
         * @param reason 可核对原因短句
         */
        data class EntryOverCharLimit(
            val entryOrdinal: Int,
            val charCount: Int,
            val limit: Int,
            override val reason: String,
        ) : Rejected

        /**
         * 卷名前缀空：前缀为空白串，卷名无法构成；不猜默认前缀。
         *
         * @param reason 可核对原因短句
         */
        data class BlankPrefix(
            override val reason: String,
        ) : Rejected
    }

    /**
     * 切分事件流：状态机在校验 / 装卷各阶段产出的可追溯事件，供上层记录处理过程；与三族结果一一对应。
     */
    sealed interface VolumeSplitEvent {

        /** 收到一批待切分条目与容量配置；[entryCount] 为条目条数。 */
        data class InputProvided(
            val entries: List<VolumeEntry>,
            val config: VolumeConfig,
            val entryCount: Int,
        ) : VolumeSplitEvent

        /** 切分完成；[volumeCount] 切出卷数，[totalEntryCount] 条目总数。 */
        data class Resolved(
            val volumeCount: Int,
            val totalEntryCount: Int,
        ) : VolumeSplitEvent

        /** 空条目被拒绝。 */
        data object EmptyEntriesBlocked : VolumeSplitEvent

        /** 条数上限非正被拒绝；[declaredLimit] 为非法声明上限。 */
        data class NonPositiveEntryLimitBlocked(
            val declaredLimit: Int,
        ) : VolumeSplitEvent

        /** 字符上限非正被拒绝；[declaredLimit] 为非法声明上限。 */
        data class NonPositiveCharLimitBlocked(
            val declaredLimit: Int,
        ) : VolumeSplitEvent

        /** 总卷数超限被拒绝；[maxVolumes] 上限，[neededVolumes] 实算需卷数。 */
        data class MaxVolumesExceededBlocked(
            val maxVolumes: Int,
            val neededVolumes: Int,
        ) : VolumeSplitEvent

        /** 单条超字符上限被拒绝；[entryOrdinal] 涉事条目下标，[charCount] 实测字符数。 */
        data class EntryOverCharLimitBlocked(
            val entryOrdinal: Int,
            val charCount: Int,
        ) : VolumeSplitEvent

        /** 卷名前缀空白被拒绝。 */
        data object BlankPrefixBlocked : VolumeSplitEvent
    }
}
