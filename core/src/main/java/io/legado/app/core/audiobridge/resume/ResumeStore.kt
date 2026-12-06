package io.legado.app.core.audiobridge.resume

/**
 * 断点原始存储器（纯 JVM，零平台依赖）。
 *
 * 干什么：按书号独立存放断点——多书互不串位；同一本书再次记忆时覆盖旧断点。
 *
 * 〔划界〕本件只做内存映射与基础入参校验，不核验章节结构有效性（归归档件），
 * 不读写文件、不接本地持久化；书号前后空白先归一为键。
 */
class ResumeStore {

    private val marks = mutableMapOf<String, ResumeMark>()

    /**
     * 落位断点；书号空白或保存时间戳为负时拒绝，不覆盖旧断点。
     * @return true 保存成功；false 入参不可受理。
     */
    fun save(mark: ResumeMark): Boolean {
        if (mark.bookId.isBlank()) return false
        if (mark.savedAtMs < 0) return false
        marks[mark.bookId.trim()] = mark
        return true
    }

    /** 按书号取断点；无记忆为 null。 */
    fun load(bookId: String): ResumeMark? = marks[bookId.trim()]

    /** 是否已有该书断点。 */
    fun contains(bookId: String): Boolean = marks.containsKey(bookId.trim())

    /** 全量快照；供接线层渲染与测试对照。 */
    fun snapshot(): Map<String, ResumeMark> = marks.toMap()
}
