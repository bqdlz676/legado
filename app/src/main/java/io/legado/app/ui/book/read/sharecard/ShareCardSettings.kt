package io.legado.app.ui.book.read.sharecard

import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString
import splitties.init.appCtx

/**
 * 分享卡题字（落款署名）的真实用户设置存取。
 *
 * 口径：题字读 SharedPreferences 真实键；用户未填（空串 / 纯空格）时**显式回落默认题字**，
 * 不落空署名、不编示例署名。默认题字与内核署名兜底（`SignatureTexts.DEFAULT_SIGNATURE`）
 * 同文，保持门面口径一致。
 *
 * 边界：本件只读写偏好层，不碰 DAO / 位图 / 落盘；读取走 SP 内存缓存，主线程可取。
 */
object ShareCardSettings {

    /**
     * SP 键：分享卡题字（用户落款）。
     * 公开常量：B3 设置页「分享卡题字」行与本件共用同一键名，不另立第二份字面量。
     */
    const val KEY_INSCRIPTION: String = "sharecard_inscription"

    /** 缺省题字：用户未设置时落此默认，保证署名位永远非空。 */
    const val DEFAULT_INSCRIPTION: String = "落文摘录"

    /**
     * 读用户题字；空白回落 [DEFAULT_INSCRIPTION]。
     * @return 非空题字文案。
     */
    fun inscription(): String =
        // 截图 / headless 环境无宿主偏好：读取失败回落默认题字，避免空宿主解引用进入书摘卡组合期。
        runCatching { appCtx.getPrefString(KEY_INSCRIPTION)?.trim().orEmpty() }
            .getOrDefault("")
            .ifEmpty { DEFAULT_INSCRIPTION }

    /** 用户是否自填过题字（非默认）；供输入框占位与「恢复默认」判断。 */
    fun hasCustomInscription(): Boolean =
        appCtx.getPrefString(KEY_INSCRIPTION)?.trim().orEmpty().isNotEmpty()

    /**
     * 保存题字；空串 / 纯空格等于清空，下次读取回落默认。
     */
    fun setInscription(value: String?) {
        appCtx.putPrefString(KEY_INSCRIPTION, value?.trim().orEmpty())
    }
}
