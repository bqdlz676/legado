package io.legado.app.core.host.statustip

/**
 * 阅读时长与章节字数提示模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径约定：
 * - 阅读时长 readMinutes 与章节字数 chapterChars 均为整数；
 * - 剩余阅读分钟按包内固定阅读速度取整向上；休息提示每满 45 分钟一次；
 * - 结果走封闭四态 [TipOutcome]，禁止用 null 兜底空态或失败态。
 */

/** 提示宿主显式四态：Ready / Degraded / Empty / Failed。 */
sealed interface TipOutcome {

    /** 常规：时长与字数均可消费，给出剩余分钟、休息标志与文案键。 */
    data class Ready(
        val remainMinutes: Int,
        val restPrompt: Boolean,
        val textKey: String,
        val readMinutes: Int,
        val chapterChars: Int,
    ) : TipOutcome

    /** 降级：时长越出单日上限但可钳制，note 供回查越界类型。 */
    data class Degraded(
        val remainMinutes: Int,
        val restPrompt: Boolean,
        val textKey: String,
        val note: String,
        val readMinutes: Int,
        val chapterChars: Int,
    ) : TipOutcome

    /** 空态：当前章节尚无正文，暂不估算剩余时长。 */
    data class Empty(
        val reasonKey: String,
        val suggestion: String,
    ) : TipOutcome

    /** 失败：时长或字数为负，破坏不可修复的不变量。 */
    data class Failed(
        val errorKey: String,
        val suggestion: String,
    ) : TipOutcome
}

/** 提示包内固定常量：阅读速度、休息周期与单日分钟上限。 */
object TipConst {

    /** 估算阅读速度：每分钟可读字数（整数口径，不做浮点换算）。 */
    const val SPEED_CHARS_PER_MIN: Int = 400

    /** 休息提示周期：累计阅读满 45 分钟即提示。 */
    const val REST_EVERY_MIN: Int = 45

    /** 单日阅读分钟上限：超过即钳制走 Degraded。 */
    const val MAX_READ_MINUTES: Int = 1440
}
