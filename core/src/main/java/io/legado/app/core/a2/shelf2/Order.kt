package io.legado.app.core.a2.shelf2

import io.legado.app.core.text.order.LabelOrder
import java.text.Collator
import java.util.Locale

/**
 * 书架排序模式：最近阅读 / 书名 / 作者 / 手动。
 *
 * 四模式收口在一个枚举里：上层只传模式，不自己拼比较器；否则各页面各写一套，
 * 书名序与作者序的次级键口径会漂移（比如一处按标题兜底、一处按 id 兜底）。
 */
enum class SortMode {
    /** 按最近阅读时刻倒序，越新读的越靠前。 */
    RECENT_READ,

    /** 按书名字典序升序。 */
    TITLE,

    /** 按作者字典序升序，同作者再按书名。 */
    AUTHOR,

    /** 按手动显式序号升序；未给序号的下沉末尾。 */
    MANUAL,
}

/**
 * 书架条目纯数据；不持有封面、阅读状态等展示字段，本层只裁决次序。
 *
 * @param id 书唯一标识；次级键兜底用，保证同名同作者时次序确定
 * @param title 书名
 * @param author 作者
 * @param lastReadMillis 最近阅读时刻 epoch 毫秒；越小越久没读
 * @param manualOrder 手动序显式序号；null 表示未排，手动模式下沉末尾
 */
data class BookEntry(
    val id: String,
    val title: String,
    val author: String,
    val lastReadMillis: Long,
    val manualOrder: Int?,
)

/**
 * 排序结果：排好的条目清单 + 手动序号冲突计数。
 *
 * 为什么把冲突计数留在结果里而不是只在排序时隐去：冲突意味着用户的手动拖拽
 * 次序没有被完整表达，上层要据此提示「有两本书排在了同一个序号」。
 */
data class OrderResult(
    val ordered: List<BookEntry>,
    val collisionCount: Long,
)

/** 书架排序裁决器：给定清单与模式，返回次序与冲突计数；不改写入参。 */
object BookOrder {

    /** 普通中文书名 / 作者的拼音序比较器；天干序由 [LabelOrder] 收口。 */
    private val chinaCollator: Collator = Collator.getInstance(Locale.CHINA)

    /**
     * 排序入口。
     *
     * 自动模式（最近/书名/作者）不产生冲突；冲突只可能出现在手动模式——
     * 两个条目拿到同一个显式序号。冲突条目按书名次键稳定排序，再用 id 兜底，
     * 保证同样输入永远得到同样输出。
     */
    fun sort(books: List<BookEntry>, mode: SortMode): OrderResult {
        if (books.isEmpty()) return OrderResult(emptyList(), 0L)

        val comparator = when (mode) {
            SortMode.RECENT_READ -> compareByDescending<BookEntry> { it.lastReadMillis }
                .thenBy { it.id }
            SortMode.TITLE -> Comparator<BookEntry> { a, b ->
                chinaCollator.compare(a.title, b.title)
            }.thenBy { it.id }
            SortMode.AUTHOR -> Comparator<BookEntry> { a, b ->
                chinaCollator.compare(a.author, b.author)
            }.thenBy(Comparator<BookEntry> { a, b -> chinaCollator.compare(a.title, b.title) })
                .thenBy { it.id }
            SortMode.MANUAL -> Comparator<BookEntry> { a, b ->
                compareValues(a.manualOrder ?: Int.MAX_VALUE, b.manualOrder ?: Int.MAX_VALUE)
            }.thenBy(Comparator<BookEntry> { a, b -> LabelOrder.compare(a.title, b.title) })
                .thenBy { it.id }
        }

        val ordered = books.sortedWith(comparator)
        return OrderResult(ordered, collisionCount(books, mode))
    }

    /**
     * 手动模式下统计序号冲突：同一显式序号被多于一本书占用时，占用它的书都计入。
     * 未给序号（null）不参与冲突判定——没排过序谈不上撞号。
     */
    private fun collisionCount(books: List<BookEntry>, mode: SortMode): Long {
        if (mode != SortMode.MANUAL) return 0L
        val duplicated = books.mapNotNull { it.manualOrder }
            .groupingBy { it }
            .eachCount()
            .filter { it.value > 1 }
            .keys
        return books.count { it.manualOrder != null && it.manualOrder in duplicated }.toLong()
    }
}
