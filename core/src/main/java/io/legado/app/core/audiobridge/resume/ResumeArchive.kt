package io.legado.app.core.audiobridge.resume

/**
 * 断点归档核验器（纯 JVM，零平台依赖）。
 *
 * 干什么：记住上次朗读位置；恢复时按当前章节结构核验断点——坐标有效原样恢复；
 * 位置失效回退到最近有效段（章 / 句 / 偏移逐级钳制）并逐条留痕；多书各自独立断点。
 *
 * 〔划界〕结构表 chapterSentenceCounts 由调用方入参提供（每章句数）；本件不读文件、
 * 不读系统钟、不猜章节内容；时间戳合法性在落位时核验。
 */
class ResumeArchive {

    private val store = ResumeStore()

    /** 记忆断点：入参合法后落位；同书旧断点被覆盖。 */
    fun remember(mark: ResumeMark): ResumeVerdict {
        if (mark.bookId.isBlank()) {
            return ResumeVerdict.Rejected("书号为空：拒绝落位断点")
        }
        if (mark.savedAtMs < 0) {
            return ResumeVerdict.Rejected("保存时间戳不能为负：savedAtMs=${mark.savedAtMs}")
        }
        if (!store.save(mark)) {
            return ResumeVerdict.Rejected("断点落位失败：bookId=${mark.bookId}")
        }
        return ResumeVerdict.Saved(mark)
    }

    /**
     * 按书号恢复断点。
     * @param chapterSentenceCounts 当前结构：下标为章号，值为该章句数。
     */
    fun restore(bookId: String, chapterSentenceCounts: List<Int>): ResumeVerdict {
        if (bookId.isBlank()) {
            return ResumeVerdict.Rejected("书号为空：无法恢复断点")
        }
        val mark = store.load(bookId) ?: return ResumeVerdict.Empty("该书尚无朗读断点：bookId=$bookId")

        if (chapterSentenceCounts.isEmpty()) {
            // 为什么：无结构表无法核验有效性；原样回退并标注结构缺失，不猜坐标。
            return ResumeVerdict.Fallback(mark, "章节结构为空，未做坐标核验")
        }

        val repaired = repair(mark, chapterSentenceCounts)
        if (repaired.notes.isEmpty()) {
            return ResumeVerdict.Restored(mark)
        }
        // 为什么：任何一级坐标被钳制都走回退支，原因逐条拼接留痕，便于上层提示用户。
        return ResumeVerdict.Fallback(repaired.mark, repaired.notes.joinToString("；"))
    }

    /** 各书断点全量快照；验证多书独立落位用。 */
    fun snapshot(): Map<String, ResumeMark> = store.snapshot()

    /** 坐标核验与逐级钳制：章越界回最近章，句越界回该章末句，偏移越界回句首。 */
    private fun repair(mark: ResumeMark, counts: List<Int>): RepairResult {
        val notes = mutableListOf<String>()
        var chapter = mark.chapterIndex
        var sentence = mark.sentenceIndex
        var offset = mark.charOffset

        when {
            chapter < 0 -> {
                chapter = 0
                notes.add("章号 ${mark.chapterIndex} 小于 0，回退到首章")
            }
            chapter >= counts.size -> {
                chapter = counts.size - 1
                notes.add("章号 ${mark.chapterIndex} 超出末章 ${counts.size - 1}，回退到末章")
            }
        }

        val sentenceCount = counts[chapter]
        when {
            sentenceCount <= 0 -> {
                // 为什么：空章没有可落句，置句首占位并留痕，避免下标 -1 悬空。
                if (sentence != 0) {
                    sentence = 0
                    notes.add("本章无成句，句号回退到句首占位")
                }
            }
            sentence < 0 -> {
                sentence = 0
                notes.add("句号 ${mark.sentenceIndex} 小于 0，回退到首句")
            }
            sentence >= sentenceCount -> {
                sentence = sentenceCount - 1
                notes.add("句号 ${mark.sentenceIndex} 超出本章末句 ${sentenceCount - 1}，回退到末句")
            }
        }

        if (offset < 0) {
            offset = 0
            notes.add("句内偏移 ${mark.charOffset} 小于 0，回退到句首")
        }

        val repairedMark = mark.copy(
            chapterIndex = chapter,
            sentenceIndex = sentence,
            charOffset = offset,
        )
        return RepairResult(repairedMark, notes)
    }

    /** 核验中间结果：钳制后的断点与回退留痕清单。 */
    private data class RepairResult(val mark: ResumeMark, val notes: List<String>)
}
