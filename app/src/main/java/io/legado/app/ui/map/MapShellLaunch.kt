package io.legado.app.ui.map

import android.content.Context
import android.content.Intent

/**
 * 舆图壳的**唯一**对外发射口（契约 211 六主 + 二附）。
 *
 * 〔为什么还要再加一层〕[MapShellEntry] 是纯函数，只把「视图 / 分区 / 专题 / 定位键」四个标量
 * 归一成 [MapShellEntry.Request]；但六个主入口 + 两个附入口散在阅读页、发现页、人物 Sheet、
 * 书架长按里，若各自 `Intent().putExtra(EXTRA_…)`，一旦某个入口把视图写成非法值或只给半个
 * 定位键，壳就会被开成一张白屏——而这类问题只在真机点进去才看得见。收口到这里以后，
 * 入口侧只需要说「我在哪 / 我关心谁」，非法值一律由 [MapShellEntry.resolve] 收口成能成图的默认。
 *
 * 〔为什么不放进 MapShellEntry〕那个文件是纯 JVM 的，单测不碰 Robolectric；
 * 一旦 import 了 Android 的 Context / Intent，纯 JVM 单测的类加载就会被拖进框架。
 * 所以 Android 那一半单独放这里，规则仍然只有一份（都走 resolve）。
 *
 * 适用条件：任何跨域入口都可以调；已在 [MapShellActivity] 内的调用不需要再绕这一圈。
 */
object MapShellLaunch {

    /**
     * 按入口语义直接起壳。参数全可空，没说的字段按 [MapShellEntry] 的兜底规则补。
     *
     * @param view 视图名（PLANAR / SANDBOX / GLOBE / SKY / CROSSING 或中文短签）
     * @param region 分区（CN / WORLD 或中国 / 世界）
     * @param subject 专题意图（MARX / PARTY / CAMPAIGN / PERSON / BOOK）
     * @param lat / lng 定位键，必须成对；只给一个按没给处理（不猜经度）
     * @param bookKey 名著场景书名分量；缺省 / 非法回落内置 honglou 场景
     * @param chapter 回跳阅读页章节锚点（纯标量，可空）
     * @param placeId 回跳阅读页地点锚点（纯标量，可空）
     */
    fun launch(
        context: Context,
        view: String? = null,
        region: String? = null,
        subject: String? = null,
        lat: Double? = null,
        lng: Double? = null,
        bookKey: String? = null,
        chapter: String? = null,
        placeId: String? = null,
    ) {
        val request = MapShellEntry.resolve(
            view = view,
            region = region,
            subject = subject,
            lat = lat,
            lng = lng,
            bookKey = bookKey,
            chapter = chapter,
            placeId = placeId,
        )
        context.startActivity(intent(context, request))
    }

    /**
     * 阅读页「入景」唯一发射口：直开沙盘名著场景，带书名 / 章节 / 地点锚点。
     *
     * 视图固定沙盘、专题固定「本书地理」；分量非法或缺省由 [MapShellEntry.resolve]
     * 收口成安全默认，不抛、不开白屏。阅读页侧只调这一处进 3D，不再各自拼 Intent。
     */
    fun launchBookScene(
        context: Context,
        bookKey: String? = null,
        chapter: String? = null,
        placeId: String? = null,
    ) {
        val request = MapShellEntry.resolve(
            view = MapMode.SANDBOX.name,
            subject = MapShellEntry.Subject.BOOK_PLACES.name,
            bookKey = bookKey,
            chapter = chapter,
            placeId = placeId,
        )
        context.startActivity(intent(context, request))
    }

    /**
     * 只造 Intent 不启动（给需要 `startActivityForResult` / 加 FLAG 的调用方）。
     * 分区与专题都按枚举名写 extra：解析侧两套写法都认，但写枚举名最不容易拼错。
     */
    fun intent(context: Context, request: MapShellEntry.Request): Intent =
        Intent(context, MapShellActivity::class.java).apply {
            putExtra(MapShellActivity.EXTRA_VIEW, request.view.name)
            putExtra(MapShellActivity.EXTRA_REGION, request.region.name)
            putExtra(MapShellActivity.EXTRA_SUBJECT, request.subject.name)
            // 定位键成对写、成对不写：只写一个会让壳里的 hasFocus 为假，
            // 但会留下一个「半个键」的 extra，日后有人在 Activity 里读单键就会拿到 NaN。
            if (request.hasFocus) {
                putExtra(MapShellActivity.EXTRA_LAT, request.lat!!)
                putExtra(MapShellActivity.EXTRA_LNG, request.lng!!)
            }
            // 名著场景分量：空值不写 extra，解析侧按没给处理，回落内置默认场景。
            request.bookKey?.let { putExtra(MapShellActivity.EXTRA_BOOK_KEY, it) }
            request.chapter?.let { putExtra(MapShellActivity.EXTRA_CHAPTER, it) }
            request.placeId?.let { putExtra(MapShellActivity.EXTRA_PLACE_ID, it) }
        }
}
