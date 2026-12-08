package io.legado.app.core.host.card

/**
 * 卡片列表纯函数政策（core 纯 JVM 内核 · 不可变数据 + 增删排序 reducer）。
 *
 * 〔为什么需要本文件〕既有 [CardHostReducer] 管单张卡片的交互 / 选中 / 展开迁移；
 * 列表层还需要一条独立政策：卡片数据不可变、去重键冲突如何处置、插入 / 删除 / 排序
 * 产出什么结果。本文件把这条政策收口成纯函数，宿主装配层调用后拿到新列表，不就地改写。
 *
 * 〔谁消费〕书架 / 发现页 / 搜索结果 / 名物索引等列表宿主：把数据层卡片换算成
 * [CardListItem] 后经 [CardListReducer.reduce] 出列；单卡交互迁移仍回 [CardHostReducer]，
 * 本文件不碰 interaction / selected / expanded 等卡片内结论。
 *
 * 〔边界〕本文件不持有位图 / 字体 / 颜色类型；排序只给确定性字典序，不做本地化拼音 /
 * 笔画序（口径同 [io.legado.app.core.shelf.ShelfOrderPolicy] 文本比较注释）；
 * 不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 *
 * 〔不可变承诺〕所有方法输入列表本身不被改写，返回新 [List]；同一输入多次调用结果逐位
 * 一致；无 IO、无 clock、无随机、无可变全局。
 */

/**
 * 列表项：稳定去重键 + 不可变内容快照。
 *
 * @param key 去重稳定标识（bookUrl / 条目 id 等）；空白键视为非法项，插入被拒收
 * @param content 卡片内容快照；列表政策不改写其字段（同 [CardHostContract.CardContent] 口径）
 */
data class CardListItem(
    val key: String,
    val content: CardHostContract.CardContent,
)

/** 列表变更结果类别（供宿主埋点 / 断言回读，不携带视觉量）。 */
enum class CardListOutcome {
    /** 新键追加成功。 */
    ADDED,

    /** 同键 upsert 落地，原位替换内容。 */
    REPLACED,

    /** 插入遇同键冲突，列表原样保留（默认策略不静默覆盖）。 */
    DUPLICATE_REJECTED,

    /** 按键删除成功。 */
    REMOVED,

    /** 无实际变更（删除键不存在 / 非法键 / 空列表操作）。 */
    NOOP,

    /** 排序完成（顺序可能未变，但动作已执行）。 */
    SORTED,
}

/** 列表动作封闭集合；reducer 只认本集合。 */
sealed interface CardListAction {

    /** 插入新项；同键冲突拒收（不覆盖既有项）。 */
    data class Insert(val item: CardListItem) : CardListAction

    /** 按键 upsert：存在则原位替换，不存在则追加。 */
    data class Upsert(val item: CardListItem) : CardListAction

    /** 按键删除；键不存在时列表原样。 */
    data class Remove(val key: String) : CardListAction

    /** 按标题字典序稳定排序，并列按键兜底。 */
    data object SortByTitle : CardListAction

    /** 按去重键字典序稳定排序。 */
    data object SortByKey : CardListAction
}

/**
 * 列表变更结果。
 *
 * @param items 变更后的新列表（输入列表不被就地改写）
 * @param outcome 变更类别
 * @param conflictKey 冲突 / 未命中的键；无关联键时为 null
 */
data class CardListResult(
    val items: List<CardListItem>,
    val outcome: CardListOutcome,
    val conflictKey: String? = null,
)

/**
 * 卡片列表 reducer（纯函数政策对象）。
 *
 * 政策要点：
 * - **不可变**：返回新列表，原列表与原 [CardListItem] 字段均不被改写；
 * - **去重键**：[CardListAction.Insert] 默认拒绝同键（[CardListOutcome.DUPLICATE_REJECTED]），
 *   需要覆盖语义必须显式走 [CardListAction.Upsert]，避免新数据静默顶掉旧卡片状态；
 * - **非法键**：空白键不入库，结果 [CardListOutcome.NOOP]；
 * - **排序稳定**：Kotlin `sortedWith` 稳定，并列时按键字典序兜底，消除同键并列抖动；
 * - **空态边界**：空列表插入正常；空列表删除 / 排序均返回空列表，不抛异常。
 */
object CardListReducer {

    /**
     * 纯函数迁移：当前列表 + 动作 → 新列表 + 结果类别；列表政策只此一处收口，宿主装配层不就地改写原列表，去重与排序口径不散落各调用点。
     */
    fun reduce(current: List<CardListItem>, action: CardListAction): CardListResult = when (action) {
        is CardListAction.Insert -> insert(current, action.item, upsert = false)

        is CardListAction.Upsert -> insert(current, action.item, upsert = true)

        is CardListAction.Remove -> remove(current, action.key)

        is CardListAction.SortByTitle -> CardListResult(
            items = current.sortedWith(TitleThenKeyComparator),
            outcome = CardListOutcome.SORTED,
        )

        is CardListAction.SortByKey -> CardListResult(
            items = current.sortedBy { it.key },
            outcome = CardListOutcome.SORTED,
        )
    }

    /** 插入 / upsert 共用通路；upsert=false 时同键冲突拒收。 */
    private fun insert(
        current: List<CardListItem>,
        item: CardListItem,
        upsert: Boolean,
    ): CardListResult {
        if (item.key.isBlank()) {
            return CardListResult(current, CardListOutcome.NOOP, conflictKey = item.key)
        }
        val index = current.indexOfFirst { it.key == item.key }
        if (index < 0) {
            return CardListResult(current + item, CardListOutcome.ADDED)
        }
        if (!upsert) {
            return CardListResult(current, CardListOutcome.DUPLICATE_REJECTED, conflictKey = item.key)
        }
        // upsert：原位替换，保持原位置与其余项相对顺序。
        val replaced = current.toMutableList()
        replaced[index] = item
        return CardListResult(replaced.toList(), CardListOutcome.REPLACED, conflictKey = item.key)
    }

    /** 按键删除；不存在时原样返回 NOOP。 */
    private fun remove(current: List<CardListItem>, key: String): CardListResult {
        if (key.isBlank() || current.none { it.key == key }) {
            return CardListResult(current, CardListOutcome.NOOP, conflictKey = key)
        }
        return CardListResult(
            items = current.filterNot { it.key == key },
            outcome = CardListOutcome.REMOVED,
            conflictKey = key,
        )
    }

    /**
     * 标题比较器：先折叠空白再按 UTF-16 代码单元字典序；标题并列按键字典序兜底。
     * 口径与 [io.legado.app.core.shelf.ShelfOrderPolicy] 文本比较一致，不依赖默认 Locale。
     */
    private object TitleThenKeyComparator : Comparator<CardListItem> {
        override fun compare(a: CardListItem, b: CardListItem): Int {
            val titleA = foldSpace(a.content.title)
            val titleB = foldSpace(b.content.title)
            val primary = titleA.compareTo(titleB)
            return if (primary != 0) primary else a.key.compareTo(b.key)
        }

        private fun foldSpace(text: String): String =
            text.trim().replace(Regex("\\s+"), " ")
    }
}
