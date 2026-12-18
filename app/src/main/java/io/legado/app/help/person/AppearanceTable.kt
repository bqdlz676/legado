package io.legado.app.help.person

import io.legado.app.utils.DebugLog
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executors

/**
 * 人物出场表（整本出场持久化表 + 三级容量裁剪 + 空标题归一 + 落盘/回填）。
 *
 * 拆分动因（Q-781）：原 [PersonDirectory] 单文件 690 行，超单文件 ≥600 候选级上限
 * （见验收 Q-772 D-3 存量债务登记）。出场表与人物档案/别名归并/同名分组是两条独立
 * 内聚职责，按职责边界整体拆出本文件；档案侧留在 [PersonDirectory]，本文件只管出场。
 *
 * 锁归属（Q-781）：`appearanceMap` 只由本对象这一把监视器持有——下列 `@Synchronized`
 * 方法与 `synchronized(this)` 块都锁本对象实例，同线程重入 JVM 允许；[PersonDirectory]
 * 保留档案侧自己的 `@Synchronized`，两对象互不嵌套加锁，不出现第二把出场表监视器。
 *
 * 落盘格式（Q-781 一字未改）：行式文本 Tab 分隔
 * `personId \t bookId \t chapterId \t order \t chapterTitle \t line \t eventTime`，
 * 编解码仍走 [AppearanceRecord.encode] / [AppearanceRecord.decode]，老盘数据可读。
 *
 * 增量落盘（Q-815）：登记成功后把该行同格式追加到 `<主表文件>.journal` 追加文件，
 * 不再等退出阅读才整表重写；恢复时先读主表再顺序重放 journal，压实一次（复用全量写 + 原子改名）
 * 后清 journal。追加 / 压实 / 清理全部走内部单线程 IO 队列串行，监视器内只做内存与快照，不做 IO。
 */
internal object AppearanceTable {

    /** 整本出场持久化表：personId → 出场记录（同书同章重复登记覆盖旧记录）。 */
    private val appearanceMap: MutableMap<String, MutableList<AppearanceRecord>> = mutableMapOf()

    /**
     * 章级倒排索引（Q-813）：章键 (bookId, chapterId) → 本章出现过的 personId 集合。
     * 为什么维护这份索引：共现查询原实现锁内遍历全表各人桶逐条比对章键，复杂度 O(全表段数)，
     * 记录逼近全局上限 50000 时进详情页 / 点气泡都有明显耗时；倒排后只合并「己方章」的成员集合，
     * 复杂度降到 O(Σ 命中章人数)。
     * 为什么章键取 (bookId, chapterId) 而非 (bookId, order)：主表去重与共现口径一直以 chapterId
     * 为章标识（insertRecord 覆盖键、旧共现章键去重均如此），order 是章内序号、同章多段相同；
     * 索引键必须与主表口径逐字一致，否则共现配对错位。
     */
    private val byChapter: MutableMap<Pair<String, String>, MutableSet<String>> = mutableMapOf()

    /**
     * personId → 参与过的章键集合（反向倒排，Q-813）。
     * 为什么需要 personId→章 反向索引：共现查询先要回答「该人物在哪些章出场」；原实现从人桶
     * 记录列表逐条推导章键，反向索引把这一步收成 O(己方章数)，且与 [byChapter] 同生命周期、
     * 由本对象同一把监视器保护。
     */
    private val byPerson: MutableMap<String, MutableSet<Pair<String, String>>> = mutableMapOf()

    init {
        // 种子回填：三条可回源公版典籍出场记录（见 AppearanceSeed）；不挂当前阅读会话，
        // trackActive=false 避免把种子书当成活动阅读册触发跨书裁剪。阅读登记仍走 recordAppearance。
        AppearanceSeed.records.forEach { seed -> insertRecord(seed.record, trackActive = false) }
    }

    /** 日志 tag：索引一致性自检异常只记日志，不在线上抛崩（与本对象容错口径一致）。 */
    private const val TAG = "AppearanceTable"

    /** 每人物出场上限 N：同 personId 只保留最近 N 条（O-1 容量收口，防超长连载单人物表无限增长）。 */
    private const val APPEARANCE_PER_PERSON_MAX = 200

    /** 全局出场上限 M：全表合计超 M 时按最旧事件时间淘汰，防止跨书跨会话累积撑爆内存与落盘文件。 */
    private const val APPEARANCE_GLOBAL_MAX = 50000

    /** 每本书跨书保留条数 K：非当前阅读书的各 bookId 组各留最近 K 条，旧书只留梗概密度。 */
    private const val APPEARANCE_PER_BOOK_MAX = 50

    /** 当前正在读的 bookId：跨书裁剪时整组保留，避免误删当前书的最近章节记录；仅登记侧写入。 */
    private var activeBookId: String? = null

    /**
     * journal 压实阈值：累计追加达到该行数即触发一次全量压实（复用全量写 + 原子改名后清 journal）。
     * 为什么取 200：单行编码后约 100~200 字节，200 行 ≈ 20~40 KB，远小于主表数 MB；一次全量压实成本
     * 被 200 次追加摊薄，崩溃恢复时 journal 回放面也可控。低于 50 会退化为频繁全量重写（问题 A 复发），
     * 高于 500 则进程被杀后回放过长、journal 占盘偏久。
     */
    private const val JOURNAL_COMPACT_THRESHOLD = 200

    /**
     * journal 单线程 IO 队列：追加 / 压实 / 清理全部在这一条后台线程 FIFO 串行执行。
     * 为什么单线程：追加与压实若在两条线程交错，可能出现「压实 rename 主表后、清 journal 前」夹进一条
     * 未落地追加，该条既不在新主表也不在旧 journal。单线程把 append 与 compact 排成先后两段：先到的
     * 追加先落盘，后到的压实快照一定含它；压实清 journal 后再到的追加重建 journal，不丢条。
     * 为什么不用登记调用方线程：点字登记在 UI 线程、被动扫描在 Default 协程，两侧都不许直接做文件 IO
     * （锁内无 IO 口径延伸到登记路径）；线程设为 daemon，不阻塞进程退出。
     */
    private val journalIo = Executors.newSingleThreadExecutor { r ->
        Thread(r, "appearance-journal").apply { isDaemon = true }
    }

    /** 尚未压实进主表的 journal 追加条数；只在本对象监视器内读写，用于阈值判定。 */
    private var journalPendingCount = 0

    /**
     * 最近一次 restore / persist 传入的主表文件：journal 文件名由主表名派生（`<主表名>.journal`）。
     * 为什么要缓存：登记入口 [recordAppearance] 签名不带文件，沿用既有冻结签名不扩参；首次登记早于
     * restore 回调时为 null，该条只入内存表，由下一次全量落盘兜底（与改造前行为同口径）。
     * 为什么 @Volatile（Q-817 O2）：写侧在 restore/persist 调用线程、读侧在 journalIo 线程，普通 var 跨线程可见性无监视器保证；单次赋值/读取不参与复合判定，volatile 单独足够。
     */
    @Volatile
    private var lastMainFile: File? = null

    // ---- 对外查询（PersonDirectory facade 转发到这里）----

    /** 出场记录（按书、章序号排序）；无出场返回空列表。锁内排序生成新列表，不暴露内部 MutableList。 */
    @Synchronized
    fun appearancesOf(raw: String): List<AppearanceRecord> {
        // personId 解析走档案侧门面（只读、不加档案侧锁）；归一兜底复用档案侧同一 normalize，避免双源。
        val id = PersonDirectory.profileOf(raw)?.personId ?: PersonDirectory.normalize(raw)
        if (id.isEmpty()) return emptyList()
        return appearanceMap[id]
            ?.sortedWith(compareBy({ it.bookId }, { it.order }, { it.chapterId }))
            .orEmpty()
    }

    /** 首次出场 → 关键事迹 → 末次出场一句话摘要；无出场返回「未收录」。内部调 [appearancesOf] 属同线程 monitor 重入，JVM 允许。 */
    @Synchronized
    fun appearanceSummary(raw: String): String {
        val list = appearancesOf(raw)
        if (list.isEmpty()) return "未收录"
        val first = list.first()
        val last = list.last()
        val sb = StringBuilder()
        sb.append("首次　").append(chapterLabel(first)).append("　").append(trimLine(first.line))
        if (list.size > 2) {
            val mid = list[list.size / 2]
            sb.append("\n关键　").append(chapterLabel(mid)).append("　").append(trimLine(mid.line))
        }
        sb.append("\n末次　").append(chapterLabel(last)).append("　").append(trimLine(last.line))
        val books = list.map { it.bookId }.distinct().size
        val chapters = list.map { "${it.bookId}/${it.chapterId}" }.distinct().size
        sb.append("\n共 ").append(books).append(" 书 · ").append(chapters).append(" 章 · ")
            .append(list.size).append(" 段")
        return sb.toString()
    }

    /**
     * 同章同现查询（Q-791，纯读）：给出人物所在的每个 (bookId, chapterId) 章，
     * 找同书同章出现的其他人物，按共现章数聚合；不改写路径、不落盘。
     * 排序：共现章数降序 → personId 升序（同数不同人次序确定）；取前 [limit]。
     */
    @Synchronized
    fun coAppearedPersonIds(personId: String, limit: Int = 8): List<Pair<String, Int>> {
        // 非正上限直接退空表：不建桶、不遍历，边界在函数入口收口；主键 / 己方章边界在聚合辅助内收口。
        if (limit <= 0) return emptyList()
        val shared = aggregateCoAppeared(personId) ?: return emptyList()
        // 章数降序为主键，personId 升序为次键稳定排序；章键去重后取 Set 大小为共现章数。
        return shared.map { it.key to it.value.size }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
            .take(limit)
    }

    /**
     * 只计数的共现查询（Q-827，纯读）：统计与己方在**同一书同一章**共现过的不同人物个数。
     * 与 [coAppearedPersonIds] 走同一份私有聚合 [aggregateCoAppeared]（同锁、同主键解析、
     * 同倒排索引口径），不另写一套遍历；本方法不构造 Pair 列表、不排序、不做 limit 截断，
     * 返回真值个数——不存在 999 封顶。空主键 / 归并失败 / 己方章集合为空 → 0；己方一律不计入。
     */
    @Synchronized
    fun coAppearedCount(personId: String): Int {
        val shared = aggregateCoAppeared(personId) ?: return 0
        return shared.size
    }

    /**
     * 共现聚合唯一收口（Q-827 抽出）：解析主键 → 取己方章集合 → 聚合「其他人物 → 共现章键集合」。
     * 两条公开读方法 [coAppearedPersonIds] / [coAppearedCount] 都走这里，避免两套口径漂移；
     * 返回 null 表示边界（空主键 / 归并失败 / 己方无章），调用方各自退空表或 0。
     * 为什么只聚合不排序不截断：列表口径要排序取前 N，计数口径只要键个数；同一份聚合结果
     * 分别满足两种出口，章键去重与自己排除的规则只在此处写一遍。
     */
    private fun aggregateCoAppeared(
        personId: String,
    ): MutableMap<String, MutableSet<Pair<String, String>>>? {
        // 空主键直接退：不建桶、不遍历，边界在函数入口收口。
        if (personId.isBlank()) return null
        // 主键解析与 appearancesOf 同一管道（profileOf 精确命中 → normalize 兜底），避免读侧两套归一。
        val id = PersonDirectory.profileOf(personId)?.personId ?: PersonDirectory.normalize(personId)
        if (id.isEmpty()) return null
        // 己方章集合走反向索引 byPerson：同书同章重复登记只占一个章键，多段记录不重复计入共现基数；
        // 不再回扫人桶记录列表推导章键（Q-813）。
        val ownChapters = byPerson[id].orEmpty()
        if (ownChapters.isEmpty()) return null
        // 聚合其他人物在己方章集合内出现过的不同章；只遍历命中章的成员（byChapter），
        // 不再全表扫各人桶；自己一律排除，不把自己算成共现者。
        val shared = mutableMapOf<String, MutableSet<Pair<String, String>>>()
        for (chapterKey in ownChapters) {
            val members = byChapter[chapterKey] ?: continue
            for (otherId in members) {
                if (otherId == id) continue
                shared.getOrPut(otherId) { mutableSetOf() }.add(chapterKey)
            }
        }
        return shared
    }

    @Synchronized
    fun appearanceCount(): Int = appearanceMap.values.sumOf { it.size }

    /** 序列化为落盘行（整本出场表可重建，行式文本不引 Room）。锁内遍历并生成新行列表，作为可落盘快照。 */
    @Synchronized
    fun dumpAppearanceLines(): List<String> =
        appearanceMap.values.flatten().map { r ->
            // 写入侧归一：空章名不落空串，避免回填后按空标题塌缩成一条（O-3）。
            AppearanceRecord.encode(r.copy(chapterTitle = normalizedChapterTitle(r)))
        }

    /** 从落盘行回填出场表；容错：坏行跳过，不抛异常。 */
    fun loadAppearanceLines(lines: List<String>) {
        synchronized(this) {
            lines.forEach { ln ->
                AppearanceRecord.decode(ln)?.let { decoded ->
                    // restore 侧同口径兜底：旧盘里的空标题在此一并归一，与落盘侧规则一致，不产生双份标题。
                    insertRecord(decoded.copy(chapterTitle = normalizedChapterTitle(decoded)), trackActive = false)
                }
            }
            // restore 尾部按恢复数据全量重建索引（Q-813 兜底）：即便回填途中裁剪路径有漏删，
            // 此处以主表为事实源一次性对齐两份索引，并跑一致性自检。
            rebuildIndex()
        }
    }

    /** 落盘到指定文件：先在 IO 队列内排队等既有追加落地，再全量快照写主表（临时文件 + 原子改名），成功后清掉 journal 与待压实计数。同步阻塞调用方直到写完，沿用既有落盘口径（调用方已在 IO 线程）。 */
    fun persistAppearances(file: File) {
        lastMainFile = file
        runCatching { journalIo.submit { compactToMain(file) }.get() }
    }

    /** 从指定文件回填出场表：先读主表，再顺序重放 journal；主表缺失但 journal 存在时仍从 journal 重放出数据。回放后压实一次；坏行 decode 返 null 跳过，读失败只记日志不崩。 */
    fun restoreAppearances(file: File) {
        lastMainFile = file
        val journal = journalFile(file)
        if (file.exists()) {
            runCatching { loadAppearanceLines(file.readLines()) }
                .onFailure { DebugLog.w(TAG, "主表读取失败：${it.message}") }
        }
        if (journal.exists()) {
            runCatching { loadAppearanceLines(journal.readLines()) }
                .onFailure { DebugLog.w(TAG, "journal 回放失败：${it.message}") }
            // 回放后压实也排入 journalIo FIFO（Q-817 O1）：restore 由 Dispatchers.IO 协程调起、不在本队列线程，自排队不死锁；submit(...).get() 沿用 persist 同步返回口径。
            runCatching { journalIo.submit { compactToMain(file) }.get() }
        }
    }

    /** journal 文件派生路径：与主表同目录，文件名加 `.journal` 后缀；行格式与主表逐字一致，复用既有 decode 回放。 */
    private fun journalFile(main: File): File = File(main.parentFile, "${main.name}.journal")

    /** 全量快照写主表（临时文件 + 原子改名，旧文件先删再换）；先经 [dumpAppearanceLines] 在对象锁内取不可变快照，出锁后再做文件 IO，避免持锁写盘阻塞登记线程。 */
    private fun persistSnapshot(file: File) {
        val lines = dumpAppearanceLines()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.bufferedWriter().use { w -> lines.forEach { w.write(it); w.newLine() } }
        try {
            try {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }

    /** 压实：全量写主表 → 删 journal → 计数归零；任一步失败只记日志，不向调用链路抛崩。 */
    private fun compactToMain(main: File) {
        runCatching {
            persistSnapshot(main)
            journalFile(main).let { if (it.exists()) it.delete() }
            synchronized(this) { journalPendingCount = 0 }
        }.onFailure { DebugLog.w(TAG, "journal 压实失败：${it.message}") }
    }

    // ---- journal 追加（Q-815；全部 IO 在 journalIo 单线程，监视器内只排任务不做 IO）----

    /** 单条追加入 journal 队列：编码 / 写盘 / flush 全在 IO 队列线程；追加失败只记日志，内存表已入桶，下一次压实仍带上本条，不崩登记链路。 */
    private fun enqueueJournalAppend(record: AppearanceRecord) {
        val main = lastMainFile ?: return
        val journal = journalFile(main)
        journalIo.execute {
            runCatching {
                // 淘汰复核（Q-817 O3）：写盘前锁内查桶，已被三级裁剪淘汰的记录跳过不写，淘汰优先于落盘。
                if (!recordStillInTable(record)) return@runCatching
                val line = AppearanceRecord.encode(record.copy(chapterTitle = normalizedChapterTitle(record)))
                FileOutputStream(journal, true).bufferedWriter().use { w ->
                    w.write(line)
                    w.newLine()
                    w.flush()
                }
                bumpPendingBy(1, main)
            }.onFailure { DebugLog.w(TAG, "journal 追加失败：${it.message}") }
        }
    }

    /** 淘汰复核（Q-817 O3）：锁内查桶判断记录是否仍在内存表；口径与 insertRecord 覆盖键一致（personId 桶内 bookId+chapterId 命中），锁内只做内存查表无 IO。 */
    @Synchronized
    private fun recordStillInTable(record: AppearanceRecord): Boolean {
        val bucket = appearanceMap[record.personId] ?: return false
        return bucket.any { it.bookId == record.bookId && it.chapterId == record.chapterId }
    }

    /** 批量追加：一次打开 / 关闭文件句柄写完所有行；口径与单条追加一致。 */
    private fun enqueueJournalAppends(records: List<AppearanceRecord>) {
        val main = lastMainFile ?: return
        val journal = journalFile(main)
        journalIo.execute {
            runCatching {
                var written = 0
                FileOutputStream(journal, true).bufferedWriter().use { w ->
                    records.forEach { r ->
                        if (!recordStillInTable(r)) return@forEach // Q-817 O3 淘汰复核：淘汰优先于落盘
                        val line = AppearanceRecord.encode(r.copy(chapterTitle = normalizedChapterTitle(r)))
                        w.write(line)
                        w.newLine()
                        written++
                    }
                    w.flush()
                }
                bumpPendingBy(written, main)
            }.onFailure { DebugLog.w(TAG, "journal 批量追加失败：${it.message}") }
        }
    }

    /** 追加成功后累计待压实条数；达到阈值即在同一队列尾部排一次压实（FIFO：排在本次追加之后，压实快照含本条）。 */
    private fun bumpPendingBy(count: Int, main: File) {
        val hit = synchronized(this) {
            journalPendingCount += count
            journalPendingCount >= JOURNAL_COMPACT_THRESHOLD
        }
        if (hit) journalIo.execute { compactToMain(main) }
    }

    // ---- register 扩展点（冻结签名 + 回填附属表）----

    /** 登记一条出场记录；同书同章重复登记覆盖旧记录；淘汰在仍持锁内完成，避免淘汰与读并发。入桶成功后把该行追加进 journal 队列。 */
    @Synchronized
    fun recordAppearance(record: AppearanceRecord) {
        insertRecord(record, trackActive = true)
        enqueueJournalAppend(record)
    }

    /** 批量登记出场记录（章节正文粗稿灌入）；批量追加只开关一次文件句柄。 */
    @Synchronized
    fun recordAppearances(records: List<AppearanceRecord>) {
        if (records.isEmpty()) return
        records.forEach { insertRecord(it, trackActive = true) }
        enqueueJournalAppends(records)
    }

    /**
     * 入桶 + 三级裁剪的唯一收口；[trackActive] 为 true 时把本条 bookId 记为当前在读书，
     * 回填路径传 false，避免旧盘书籍覆盖当前书标记。全部动作在调用方持有的对象锁内执行，不另起锁。
     */
    private fun insertRecord(record: AppearanceRecord, trackActive: Boolean) {
        // personId 空串不建桶：与登记侧拦截、decode 空主键返 null 同口径。
        if (record.personId.isBlank()) return
        if (trackActive && record.bookId.isNotBlank()) activeBookId = record.bookId
        val bucket = appearanceMap.getOrPut(record.personId) { mutableListOf() }
        // 删路径①（同书同章覆盖）：旧记录先从两份索引摘除再 removeAll；漏删即脏索引 → 旧章成员
        // 残留在倒排里，共现数据会错把已退场人物算成同章。为什么在 removeAll 之前摘：此时旧记录
        // 仍在桶内，索引键可逐字取到。
        val replaced = bucket.filter { it.bookId == record.bookId && it.chapterId == record.chapterId }
        replaced.forEach { indexRemove(it) }
        bucket.removeAll { it.bookId == record.bookId && it.chapterId == record.chapterId }
        // 入桶前归一标题：内存表、落盘、回填三处同口径，空标题不留空串。
        val normalized = record.copy(chapterTitle = normalizedChapterTitle(record))
        bucket.add(normalized)
        // 新记录入主表后同步进两份索引；索引与主表同由本对象监视器保护，锁内不做 IO。
        indexAdd(normalized)
        trimBucketByBook(bucket)
        trimBucketByPerson(bucket)
        trimGlobalAppearances()
    }

    /** 跨书裁剪：非当前阅读书的各 bookId 组各留最近 K 条；当前书组整组保留，不误删在读章节。 */
    private fun trimBucketByBook(bucket: MutableList<AppearanceRecord>) {
        // 保护组缺失时裁剪等于无差别削历史：activeBookId 为 null/空白（尚无活登记命中当前书）时跳过跨书裁剪，宁可多留不误删，只走后续人桶/全局上限。
        val active = activeBookId?.takeIf { it.isNotBlank() } ?: return
        val kept = bucket.groupBy { it.bookId }.flatMap { (bookId, rows) ->
            if (bookId == active) rows else rows.sortedWith(newerComparator).take(APPEARANCE_PER_BOOK_MAX)
        }
        // 删路径②（跨书裁剪）：被旧书组超限丢弃的记录同步出两份索引；不摘则旧书章在倒排里残留
        // 已淘汰成员，共现查询会召回已被 K 口径收口的人物。
        bucket.filterNot { it in kept }.forEach { indexRemove(it) }
        bucket.clear()
        bucket.addAll(kept)
    }

    /** 每人物裁剪：桶超 N 条时按新近度保留最近 N 条，最旧的先淘汰。 */
    private fun trimBucketByPerson(bucket: MutableList<AppearanceRecord>) {
        if (bucket.size <= APPEARANCE_PER_PERSON_MAX) return
        val kept = bucket.sortedWith(newerComparator).take(APPEARANCE_PER_PERSON_MAX)
        // 删路径③（人桶超限淘汰）：最旧的 N 条被淘汰，同步从两份索引摘除；
        //  kept 内记录引用不变，仅淘汰条出索引。
        bucket.filterNot { it in kept }.forEach { indexRemove(it) }
        bucket.clear()
        bucket.addAll(kept)
    }

    /** 全局裁剪：全表超 M 条时按最旧 eventTime 淘汰；eventTime 无载（null）视为最新受保护，不优先清理。 */
    private fun trimGlobalAppearances() {
        val total = appearanceMap.values.sumOf { it.size }
        if (total <= APPEARANCE_GLOBAL_MAX) return
        val kept = appearanceMap.values.flatten()
            .sortedWith(globalOldestComparator)
            .takeLast(APPEARANCE_GLOBAL_MAX)
        appearanceMap.clear()
        kept.groupBy { it.personId }.forEach { (pid, rows) -> appearanceMap[pid] = rows.toMutableList() }
        // 删路径④（全局淘汰）：被淘汰记录散在各人桶、逐条追删比对成本高且易漏；主表既已整表重建，
        // 索引直接按 kept 全量重建，与主表同生命周期收口（删路径同步的兜底形态）。
        rebuildIndex()
    }

    // ---- 章级索引维护（Q-813；全部在对象锁内调用，不做 IO）----

    /** 索引写入：一条记录入主表后同步进两份索引；章键 = (bookId, chapterId)，与主表覆盖键同口径。 */
    private fun indexAdd(record: AppearanceRecord) {
        val chapterKey = record.bookId to record.chapterId
        byChapter.getOrPut(chapterKey) { mutableSetOf() }.add(record.personId)
        byPerson.getOrPut(record.personId) { mutableSetOf() }.add(chapterKey)
    }

    /**
     * 索引删除：一条记录从主表移除后同步清两份索引；成员 / 章集合空桶即摘除，不留空壳。
     * 为什么删路径必须逐条同步：索引是主表的派生视图，漏删一条就会让已退场人物在某章成员里
     * 残留，共现章数被虚增；空壳键还会让重建自检的章键集合对不上。
     */
    private fun indexRemove(record: AppearanceRecord) {
        val chapterKey = record.bookId to record.chapterId
        byChapter[chapterKey]?.let { members ->
            members.remove(record.personId)
            if (members.isEmpty()) byChapter.remove(chapterKey)
        }
        byPerson[record.personId]?.let { chapters ->
            chapters.remove(chapterKey)
            if (chapters.isEmpty()) byPerson.remove(record.personId)
        }
    }

    /**
     * 索引全量重建 + 一致性自检（Q-813 兜底）：怀疑索引与主表不一致（restore 回填 / 全局淘汰后）
     * 时按主表重算两份索引。主表是事实源，索引只是派生视图；任何漏删都可由本函数一次性纠偏。
     * 自检口径：byChapter 章键集合与主表去重章键集合必须相等；不等只记 [DebugLog.w]，
     * 不在线上抛崩（本对象落盘 / 回填一路容错，索引告警不阻断登记链路）。
     */
    private fun rebuildIndex() {
        byChapter.clear()
        byPerson.clear()
        appearanceMap.values.flatten().forEach { indexAdd(it) }
        val mainChapterKeys = appearanceMap.values.flatten()
            .map { it.bookId to it.chapterId }
            .toSet()
        if (byChapter.keys != mainChapterKeys) {
            DebugLog.w(TAG, "rebuildIndex: 索引章键 ${byChapter.size} 与主表章键 ${mainChapterKeys.size} 不一致，已按主表重建")
        }
        // 反向索引自检：byPerson 的人键集合必须与主表人桶键集合相等；不等同样只记日志不抛崩。
        if (byPerson.keys != appearanceMap.keys) {
            DebugLog.w(TAG, "rebuildIndex: 索引人键 ${byPerson.size} 与主表人桶 ${appearanceMap.size} 不一致，已按主表重建")
        }
    }

    /** 新近度比较：order 大者更新；order 相同有 eventTime 者优先；末位用 chapterId/line 定序，同序淘汰结果确定。 */
    private val newerComparator: Comparator<AppearanceRecord> =
        compareByDescending<AppearanceRecord> { it.order }
            .thenByDescending { it.eventTime != null }
            .thenBy { it.chapterId }
            .thenBy { it.line }

    /** 全局淘汰序（旧→新）：eventTime null 排到最后（受保护），非 null 按 order 升序，旧条目先被淘汰。 */
    private val globalOldestComparator: Comparator<AppearanceRecord> =
        compareBy({ it.eventTime == null }, { it.order }, { it.chapterId }, { it.line })

    // ---- 标题归一与摘要辅助（出场表内部口径，不对外暴露）----

    /** 空章名兜底标题：章未加载时 title 落空串会导致回填塌缩，统一归一为「第(order+1)章」；order 为负时序号钳到 1，不出现第0章。 */
    private fun fallbackChapterTitle(order: Int): String = "第${(order + 1).coerceAtLeast(1)}章"

    /** 标题归一入口：空白标题替换为兜底标题；已是非空标题原样返回，入桶 / 落盘 / 回填三处同口径。 */
    private fun normalizedChapterTitle(r: AppearanceRecord): String =
        r.chapterTitle.takeIf { it.isNotBlank() } ?: fallbackChapterTitle(r.order)

    /** 读侧归一入口：供详情页等读侧复用与入桶/落盘/回填同一份兜底口径（负序钳到 1）；UI 不另写第二份兜底串，避免双源漂移。 */
    fun chapterTitleOf(r: AppearanceRecord): String = normalizedChapterTitle(r)

    private fun chapterLabel(r: AppearanceRecord): String =
        "${normalizedChapterTitle(r)}（${r.bookId}）"

    private fun trimLine(s: String): String {
        val one = s.replace('\n', ' ')
        return if (one.length <= 46) one else one.take(45) + "…"
    }
}
