package io.legado.app.ui.book.read.ink

import android.content.Context
import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.PersonDirectory
import java.io.File

/**
 * 整本出场持久化表的阅读链路接线件（Q-763）。
 *
 * 职责边界：只做「进入回填 / 命中登记 / 离开落盘」三个动作的薄接线；
 * 表结构、同书同章覆盖、行式编解码、坏行容错全部留在 [PersonDirectory] / [AppearanceRecord]，
 * 本件不复制去重逻辑、不改既有 API 签名。
 *
 * 持久化口径（规格 3.4 / Q-815）：整本阅读过程中的人物出场记录；登记成功后增量追加到
 * `<主表文件>.journal`，离开阅读上下文时压实全量写主表并清 journal，重复进出不累加。
 * 落盘文件固定在应用私有目录（filesDir），不写 assets / 仓库。
 *
 * 兜底：任何 IO 异常、目录不可写、文件缺失 / 损坏行一律 [runCatching] 静默吞掉，
 * 阅读不崩、不弹错；追加 IO 由表内单线程 IO 队列承担，本件不在主线程做文件 IO。
 */
internal object AppearanceStore {

    /** 固定落盘文件名；表可由内存表重建，文件名不变即可跨进出复用。 */
    private const val FILE_NAME = "person_appearances.txt"

    private fun appearanceFile(context: Context): File =
        File(context.filesDir, FILE_NAME)

    /** 进入阅读上下文：从私有目录回填出场表；文件不存在 / 读失败保持空表，不抛。 */
    fun restore(context: Context) = runCatching {
        PersonDirectory.restoreAppearances(appearanceFile(context))
    }

    /** 离开阅读上下文：压实全量写主表并清 journal；IO 异常静默兜底，不阻塞退出链路。 */
    fun persist(context: Context) = runCatching {
        PersonDirectory.persistAppearances(appearanceFile(context))
    }

    /**
     * 登记一条出场记录。
     *
     * 仅登记已被人物档案命中的记录：[personId] 为空（档案未收 / 未命中）直接跳过，不造主键；
     * [bookId] 为空（书未加载）同样跳过。同书同章重复登记的覆盖语义由
     * [PersonDirectory.recordAppearance] 承担，本层不另写去重表。
     *
     * [chapterTitle] 为空 / 空白时不在本层猜标题，由表层统一归一为「第(order+1)章」，
     * 落盘与回填同口径，避免空标题导致回填塌缩（Q-772 / O-3）。
     *
     * @param line 出场段落摘要；调用方负责截到 46 字以内，Tab / 换行由记录编解码层剥离。
     */
    fun record(
        personId: String,
        bookId: String,
        chapterId: String,
        order: Int,
        chapterTitle: String,
        line: String,
    ) {
        if (personId.isBlank() || bookId.isBlank()) return
        runCatching {
            PersonDirectory.recordAppearance(
                AppearanceRecord(
                    personId = personId,
                    bookId = bookId,
                    chapterId = chapterId,
                    order = order,
                    chapterTitle = chapterTitle,
                    line = line,
                ),
            )
        }
    }
}
