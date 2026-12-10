package io.legado.app.core.index

/**
 * 名物索引「同音同形条目归并与代表项裁决」状态机的条目模型、合并组快照、裁决 sealed、
 * 处理事件与集中阈值（纯 JVM 内核件，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定一批待入索引的条目（内部键、显示名、拼音键、来源标记、出现次数），
 * 「同拼音键且同显示名首字者并组、代表项按出现次数 / 显示名长度 / 键名三键裁决、组内与
 * 组间稳定排序、空输入 / 键重复 / 拼音键空 / 条目超限 / 显示名空 / 组数超限」都是封闭规则
 * 判定；本件不分词、不查字典、不读时钟、不读写存储、不起线程，也不持有视图状态，不引用
 * 平台包与视觉层包（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。条目持久化与
 * 索引页渲染归后置接线层，本件只出归并组快照与事件留痕。
 *
 * 〔与同包既有件的分工，W22 冲突矩阵〕
 * - `PinyinKeyBuilder` / `PinyinKeyState`：词条 → 全拼排序键的生成件；本件只消费接线层
 *   注入的拼音键，自身不做转写、不剥离调号、不猜多音字读音。
 * - `IndexBucketer` / `IndexPageWindow`：条目按字母 / 页码分桶与窗口规划；本件只在归并后的
 *   条目面上裁决代表项，不做分桶、不切页窗。
 * - `AlphaJumpPlanner` / `AlphaJumpState`：按字符首字符分 A–Z 字母桶；本件分组键是
 *   「拼音键 + 显示名首字」复合键，不产出字母桶，也不改写跳转排位。
 * - `IndexAliasMerger`：别名归一挂主、双主冲突、别名环路；`IndexDeduper`：逐条候选对照
 *   登记表的同名去重；`IndexSynonymAggregator`：单词条别名清单闸门。本件口径是「同音同形
 *   条目并组 + 代表项裁决」，不做别名挂接、不判同名全等去重、不检别名环路；两套结构由接线
 *   层各自挂载，互不持有对方状态。
 *
 * 〔边界口径，冻结在本件常量处〕
 * - 并组口径：拼音键（trim 后）相等且显示名首字（trim 后首字符）相等才并组；任一不同即
 *   分立为组，不静默把同音不同形条目并入同组。
 * - 代表项裁决：出现次数升序 → 显示名长度升序 → 键名字典序升序；三键全等时保留入参首现序
 *   （稳定），不依赖 map 遍历序或 hash 序。
 * - 残缺 / 越界输入一律落封闭 [IndexMergeResult.Rejected] 分支并带原因码与 detail；
 *   禁 `null` 兜底、禁静默替选、禁空白态。
 */
object IndexMergeState {

    /**
     * 单批归并允许的条目数上限（兜底取值：规格切片 01–27 与
     * `docs/数据-词库格式与索引-20261202.md` 均无「索引归并条目数上限」逐字条文）。
     *
     * 兜底理由：词库词条总量 279,003、按类别懒加载入索引（`docs/数据-词库格式与索引-20261202.md:19`
     * 总量口径；名物索引按类别懒加载，单类首屏量级有限）；同包 `IndexAliasState.MAX_ENTRIES`
     * 取 500 覆盖单类常规量级，本件对齐该口径取 500，超出视为词典串号、跨类混入或整段正文
     * 误入索引，整体拒绝并在 detail 留痕，不静默截断。调参只改本常量与对应单测。
     */
    const val MAX_MERGE_ENTRIES: Int = 500

    /**
     * 归并后允许的组数上限（兜底取值：规格切片与词库格式文档均无「同音同形组数上限」逐字条文）。
     *
     * 兜底理由：拼音首字母桶共 23 个字母 + 空读音桶（`docs/数据-词库格式与索引-20261202.md:23`），
     * 组是「拼音键 × 显示名首字」复合桶，单类别懒加载面上同音同形组为个位数到两位数量级；取
     * 200 留宽余量，超出视为分域串行或跨类混入，整体拒绝并在 detail 留痕。调参只改本常量与
     * 对应单测。
     */
    const val MAX_MERGE_GROUPS: Int = 200

    /**
     * 待归并的原始条目（不可变纯数据；归并函数只读它，不就地改任何字段）。
     *
     * @param key 内部键：条目稳定标识，同批内不得重复；重复键整体拒绝。
     * @param displayName 展示名原文；trim 后为空串落 [IndexMergeRejectReason.EMPTY_DISPLAY_NAME]。
     * @param pinyinKey 拼音键（由 `PinyinKeyBuilder` 一路产出后由接线层注入）；trim 后为空串落
     *   [IndexMergeRejectReason.EMPTY_PINYIN_KEY]，本件自身不做转写。
     * @param source 来源标记（如正文 / 批注 / 词典注入）；只留痕，不参与并组与裁决比较。
     * @param occurrence 出现次数（非负整数）；代表项裁决第一比较键，升序取小。
     */
    data class IndexMergeEntry(
        val key: String,
        val displayName: String,
        val pinyinKey: String,
        val source: String,
        val occurrence: Int,
    )

    /**
     * 归并组快照（不可变；代表项裁决与组内键序都基于本结构）。
     *
     * @param representative 本组代表条目（三键裁决胜出者）；展示位与回挂都按它。
     * @param memberKeys 被并入条目的内部键清单（不含代表项自身键），按键名字典序稳定升序；
     *   单条自成组时为空表，禁静默补代表键。
     */
    data class IndexMergeGroup(
        val representative: IndexMergeEntry,
        val memberKeys: List<String>,
    )

    /**
     * 拒绝原因码：每条整体拒绝必须带本码与 detail，禁止只给一句自由文本。
     */
    enum class IndexMergeRejectReason {

        /** 入参条目表为空（空表 / 无任何条目）；无任何可归并身份。 */
        EMPTY_INPUT,

        /** 同批内条目键重复；重复键在 detail 逐条列出，禁静默去重留一条。 */
        DUPLICATE_KEY,

        /** 条目拼音键 trim 后为空（空串 / 纯空白）；空读音条目在 detail 列出。 */
        EMPTY_PINYIN_KEY,

        /** 条目数超 [MAX_MERGE_ENTRIES] 上限；整体拒绝，不截断保留尾部。 */
        OVER_ENTRY_LIMIT,

        /** 条目显示名 trim 后为空（空串 / 纯空白）；空展示名条目在 detail 列出。 */
        EMPTY_DISPLAY_NAME,

        /** 归并后组数超 [MAX_MERGE_GROUPS] 上限；整体拒绝，不静默合并不同组。 */
        OVER_GROUP_LIMIT,
    }

    /**
     * 归并处理事件：每条边界判定都发一条事件留痕，供接线层回查与 B 段对账；
     * 事件只记录发生了什么，不携带可被静默吞掉的结论。
     */
    sealed interface IndexMergeEvent {

        /** 入参条目表为空，未进入归并流程。 */
        data object InputEmpty : IndexMergeEvent

        /** 条目键 [key] 在同批内重复，整体拒绝。 */
        data class DuplicateKey(val key: String) : IndexMergeEvent

        /** 条目 [key] 拼音键 trim 后为空，整体拒绝。 */
        data class PinyinKeyBlank(val key: String) : IndexMergeEvent

        /** 条目数 [count] 超上限 [cap]，整体拒绝。 */
        data class EntryOverLimit(val count: Int, val cap: Int) : IndexMergeEvent

        /** 条目 [key] 显示名 trim 后为空，整体拒绝。 */
        data class DisplayNameBlank(val key: String) : IndexMergeEvent

        /** 归并后组数 [groupCount] 超上限 [cap]，整体拒绝。 */
        data class GroupOverLimit(val groupCount: Int, val cap: Int) : IndexMergeEvent

        /** 条目 [representativeKey] 归入以其为代表的组，被并入成员 [memberCount] 条（不含代表项）。 */
        data class GroupMerged(val representativeKey: String, val memberCount: Int) : IndexMergeEvent
    }

    /**
     * 归并裁决封闭两态：已合并 / 整体拒绝；互斥，禁 `null` 兜底。
     * 两态都带 [events] 事件留痕；拒绝态必须显式携带原因码与 detail，不允许只给原因不给清单。
     */
    sealed interface IndexMergeResult {

        /** 本次归并过程发出的全部事件（保序），供接线层回查每条边界判定。 */
        val events: List<IndexMergeEvent>

        /**
         * 已合并：[groups] 按代表键字典序稳定升序排列；[entryCount] 为入批条目总数（含各组成员）。
         */
        data class Merged(
            val groups: List<IndexMergeGroup>,
            val entryCount: Int,
            override val events: List<IndexMergeEvent>,
        ) : IndexMergeResult

        /**
         * 整体拒绝：无任何可落定的归并组；[reason] 为原因码，[message] 为可回源的中文说明，
         * [detail] 为命中面清单（重复键 / 空拼音键条目键 / 空显示名条目键 / 超限计数），便于
         * 词典侧回查，禁只给计数不给清单。
         */
        data class Rejected(
            val reason: IndexMergeRejectReason,
            val message: String,
            val detail: String,
            override val events: List<IndexMergeEvent>,
        ) : IndexMergeResult
    }
}
