package io.legado.app.ui2.reader

import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinSpec
import io.legado.app.ui2.typo.metric.TypeMetrics
import splitties.init.appCtx
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString

/**
 * 新皮 ↔ 老皮既有设置存储的窄桥（第三片：目录 / 设置浮层）。
 *
 * 边界：
 * - 排版参数（字号 / 行距 / 左右边距 / 翻页方式）读写老皮现成的 [ReadBookConfig]，
 *   写回后走其既有 `save()` 落盘；不新建 SharedPreferences 文件；
 * - 新皮当前皮肤 id 老皮配置槽位里没有对应字段，借用既有默认 sp 存一个 id 字符串，
 *   键名固定在本桥内；缺省回落 [BuiltinSkins.silkInkGold]；
 * - 本桥不承接老皮排版 / 分页 / 翻页任何类，只做取值、夹取与换算。
 */
internal object ReaderSkinPrefs {

    /** 默认 sp 内保存当前新皮皮肤 id 的键；仅存 id 字符串，不存整套样式。 */
    private const val SKIN_ID_KEY = "ui2_active_skin_id"

    /** 合法区间：字号 sp / 行距倍率 / 左右边距 dp；越界值一律夹回，不抛异常。 */
    private const val FONT_SIZE_MIN = 12
    private const val FONT_SIZE_MAX = 32
    private const val LINE_EXTRA_MIN = -10
    private const val LINE_EXTRA_MAX = 40
    private const val MARGIN_MIN = 8
    private const val MARGIN_MAX = 48

    /** 读取当前皮肤 id；未选过返回 null。 */
    fun readActiveSkinId(): String? = appCtx.getPrefString(SKIN_ID_KEY)

    /** 当前皮肤契约；id 失配或未选过时回落绢帛墨金。 */
    fun readActiveSkin(): SkinSpec {
        val id = readActiveSkinId() ?: return BuiltinSkins.silkInkGold
        return BuiltinSkins.all.firstOrNull { it.id.value == id } ?: BuiltinSkins.silkInkGold
    }

    /** 记录当前皮肤 id；不直接改全局配色，换肤由宿主壳重读皮肤契约完成。 */
    fun applySkin(id: String) {
        appCtx.putPrefString(SKIN_ID_KEY, id)
        ReaderSkinBridge.refreshSkin()
    }

    /**
     * 把老皮既有排版配置换算成新皮正文度量：
     * - 字号：[ReadBookConfig.textSize]（sp），夹到 [FONT_SIZE_MIN]..[FONT_SIZE_MAX]；
     * - 行距倍率：[ReadBookConfig.lineSpacingExtra] / 10f（老皮基线 extra=10 即 1.0），夹到 1.0..2.0；
     * - 字距 / 缩进沿用皮肤契约与正文层级口径，不被本桥覆盖；
     * - 左右边距：[ReadBookConfig.paddingLeft]（dp），左右按对称处理，夹到 [MARGIN_MIN]..[MARGIN_MAX]。
     */
    fun readerMetrics(spec: SkinSpec): TypeMetrics {
        val textSizeSp = ReadBookConfig.textSize.coerceIn(FONT_SIZE_MIN, FONT_SIZE_MAX)
        val lineMultiplier = (ReadBookConfig.lineSpacingExtra / 10f)
            .coerceIn(1.0f, 2.0f)
        val marginDp = ReadBookConfig.paddingLeft.coerceIn(MARGIN_MIN, MARGIN_MAX).toFloat()
        return TypeMetrics(
            fontSizeSp = textSizeSp.toFloat(),
            lineHeightMultiplier = lineMultiplier,
            letterSpacingEm = spec.type.letterSpacing,
            paragraphIndentEm = 2f,
            marginHorizontalDp = marginDp,
        )
    }

    /** 写字号（sp）并落盘；越界夹回合法区间。 */
    fun applyFontSize(sp: Int) {
        ReadBookConfig.textSize = sp.coerceIn(FONT_SIZE_MIN, FONT_SIZE_MAX)
        ReadBookConfig.save()
        ReaderSkinBridge.bumpConfigVersion()
    }

    /** 写行距偏移（0.1 倍行高为单位，口径同老皮 lineSpacingExtra）并落盘。 */
    fun applyLineSpacing(extra: Int) {
        ReadBookConfig.lineSpacingExtra = extra.coerceIn(LINE_EXTRA_MIN, LINE_EXTRA_MAX)
        ReadBookConfig.save()
        ReaderSkinBridge.bumpConfigVersion()
    }

    /** 写左右对称边距（dp）并落盘。 */
    fun applyMargin(dp: Int) {
        val value = dp.coerceIn(MARGIN_MIN, MARGIN_MAX)
        ReadBookConfig.paddingLeft = value
        ReadBookConfig.paddingRight = value
        ReadBookConfig.save()
        ReaderSkinBridge.bumpConfigVersion()
    }

    /** 写翻页方式（老皮 PageAnim 常量：0 覆盖 / 1 滑动）并落盘。 */
    fun applyPageAnim(anim: Int) {
        ReadBookConfig.pageAnim = anim
        ReadBookConfig.save()
        ReaderSkinBridge.bumpConfigVersion()
    }

    /**
     * 读翻页方式：老皮 PageAnim 常量里新皮只承接 0 覆盖（卷曲）/ 1 滑动两档；
     * 其余取值（仿真 / 滚动 / 无动效）回落覆盖档，不在新皮内新增动画路径。
     */
    fun readPageAnim(): Int = when (ReadBookConfig.pageAnim) {
        1 -> 1
        else -> 0
    }
}
