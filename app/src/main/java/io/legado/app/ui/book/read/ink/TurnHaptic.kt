package io.legado.app.ui.book.read.ink

import android.view.HapticFeedbackConstants

/**
 * 轻震反馈的「哪一下该震」口径（长计划 N-035）。
 *
 * 为什么做成独立件而不是散在调用点写常量：
 *  1. 触感是「有没有」的开关题，散写会让同一动作在三个入口震法不同（翻页轻、点批注重、选字不震），
 *     用户会觉得手机在随机抽动；
 *  2. 档位（1/2/3）与 Android 常量分离：单测只断言档位，不碰 `HapticFeedbackConstants`——
 *     JVM 单测里 android 常量可能被 mock 成 0，测试直接读常量等于在测 mock 而不是测自己。
 *
 * 口径（每个动作一档，不叠震）：
 *  - 翻页 1 档：最短最轻，对应「纸页擦过」；
 *  - 拖动选字光标 2 档：跟着手指走的那一下；
 *  - 落书签 / 长按取词 3 档：一次到位、给确认感。
 */
object TurnHaptic {

    enum class Moment {
        /** 翻页（掀角起手）。 */
        PageTurn,

        /** 选字光标移动。 */
        SelectionCaret,

        /** 落书签、长按取词等「确认型」动作。 */
        BookmarkSet,
    }

    /** 动作 → 档位（1 最轻、3 最重）；档位是唯一可信的排序真值，测试只认它。 */
    fun levelOf(moment: Moment): Int = when (moment) {
        Moment.PageTurn -> 1
        Moment.SelectionCaret -> 2
        Moment.BookmarkSet -> 3
    }

    /**
     * 动作 → 系统触感常量；绝不返回 0（0 在部分机型表现为静默不震）。
     * 只在真机 / 壳层调用；单测不读本方法。
     */
    fun constantOf(moment: Moment): Int = when (moment) {
        Moment.PageTurn -> HapticFeedbackConstants.VIRTUAL_KEY
        Moment.SelectionCaret -> HapticFeedbackConstants.TEXT_HANDLE_MOVE
        Moment.BookmarkSet -> HapticFeedbackConstants.LONG_PRESS
    }

    /**
     * 是否该震：宿主开关关掉时一律不震（设置里「静音触感」是硬开关）。
     * 不做「低端机不震」的硬件判定——触感几乎不吃 GPU，砍它省不出帧。
     */
    fun shouldFire(userEnabled: Boolean): Boolean = userEnabled
}
