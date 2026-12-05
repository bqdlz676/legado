package io.legado.app.core.port

/**
 * FU-122 整本出场持久化端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：整本阅读过程中的人物出场记录要能按书回填 / 落盘；功能器官一旦直连私有目录
 * 落盘件或既有出场表，纯 JVM 单测无法断言「某个人物在哪几章出现、各出现几次」。本端口把
 * 「按书保存 / 回填出场表」抽象出去：生产实现桥到既有出场持久化件，测试实现落内存表。
 *
 * 并存关系（R5 对照组）：仓内既有同域接线件
 * `app/src/main/java/io/legado/app/ui/book/read/ink/AppearanceStore.kt:22`
 * `internal object AppearanceStore`（进入回填 / 命中登记 / 离开落盘的薄接线）。按 R5 同域
 * 并存口径，本端口挂 `2` 后缀与既有件对照，不删除、不吞并、不复制其落盘 / 容错逻辑。
 *
 * 编排锚点（开写前 grep 命中的既有真实件；本端口只做持久化出口收敛，禁重写被调实现，R3）：
 *  - `app/src/main/java/io/legado/app/help/person/AppearanceRecord.kt:14`
 *    `data class AppearanceRecord(...)` —— 单条出场记录结构（人物域既有 Appearance 同源）。
 *  - `app/src/main/java/io/legado/app/help/person/AppearanceTable.kt:219`
 *    `fun persistAppearances(file: File)` —— 压实全量写主表。
 *  - `app/src/main/java/io/legado/app/help/person/AppearanceTable.kt:225`
 *    `fun restoreAppearances(file: File)` —— 回填出场表。
 *  - `app/src/main/java/io/legado/app/help/person/AppearanceTable.kt:324`
 *    `fun recordAppearance(record: AppearanceRecord)` —— 单条登记。
 *
 * DTO 字段同源口径（不另造结构）：
 *  - [AppearanceEntry2.chapterIndex] 章节序号，0 起；同
 *    `core/src/main/java/io/legado/app/core/bubble/BubbleExtras2.kt:128` `Appearance2.chapterIndex`。
 *  - [AppearanceEntry2.count] 本章出现次数；同
 *    `core/src/main/java/io/legado/app/core/bubble/BubbleContextEnricher.kt:336`
 *    `Appearance.occurrenceCount`。
 *  - [AppearanceEntry2.firstOffset] 本章首次出现偏移（含）；同
 *    `BubbleContextEnricher.Appearance.firstOffset`。
 *
 * 边界：
 *  - `load` 无记载 / 读取失败返回 `null`，不抛异常穿透；`save` 空书号静默收束。
 *  - 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`。
 */
interface AppearanceStore2Port {

    /**
     * 按书保存整本出场表。
     *
     * @param bookId 书标识；空白串按非法入参静默忽略，不落盘。
     * @param map 人物 id → 该人物出场条目清单；条目顺序按章节稳定排列。
     */
    fun save(bookId: String, map: Map<String, List<AppearanceEntry2>>)

    /**
     * 按书回填出场表。
     *
     * @param bookId 书标识；空白串返回 `null`。
     * @return 人物 id → 出场条目清单；无记载 / 读取失败返回 `null`，不抛异常。
     */
    fun load(bookId: String): Map<String, List<AppearanceEntry2>>?
}

/**
 * 章级出场条目纯数据（不可变 DTO；与人物域既有 Appearance 同源，字段口径见端口 KDoc）。
 *
 * @param chapterIndex 章节序号，0 起；不为负。
 * @param count 本章出现次数；不为负。
 * @param firstOffset 本章首次出现偏移（含）；不为负。
 */
data class AppearanceEntry2(
    val chapterIndex: Int,
    val count: Int,
    val firstOffset: Int,
)
