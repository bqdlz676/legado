package io.legado.app.core.widget

/**
 * 桌面组件尺寸档位（WIDGET-HOME-01，v3 §6.6）。
 *
 * 为什么只做三档：规格拍板小/中/大单一 Widget 按尺寸渲染，不复制 30+ Provider；
 * 档位是内核与外壳之间的唯一尺寸契约，外壳（Android AppWidgetProvider）只负责把
 * 系统发回的尺寸字符串翻译成枚举，渲染选择全部留在本纯 JVM 层。
 */
enum class WidgetSize {
    SMALL,
    MEDIUM,
    LARGE;

    companion object {
        /**
         * 未知/缺失尺寸回落 [SMALL] 不崩：桌面端下发的尺寸名可能是厂商方言或空串，
         * 内核不抛异常，按最保守的小模板兜底，外壳再按实际网格微调。
         */
        fun fromRaw(raw: String?): WidgetSize = when (raw?.trim()?.uppercase()) {
            "MEDIUM" -> MEDIUM
            "LARGE" -> LARGE
            "SMALL" -> SMALL
            else -> SMALL
        }
    }
}

/**
 * 组件模板槽位：一个尺寸模板由若干槽位按固定顺序拼装。
 * 顺序即契约——单测按此顺序断言，调整顺序必须同步改测试。
 */
enum class WidgetTemplate {
    /** 继续阅读：书架最近进度入口。 */
    READING_CONTINUE,

    /** 今日章句：摘句/名句展示。 */
    DAILY_VERSE,

    /** 听书控制：播放/暂停与进度入口。 */
    AUDIO_CONTROL,

    /** 更新提醒：有新书/章节更新时提示。 */
    UPDATE_REMINDER
}

/**
 * 尺寸 → 模板槽位映射表（规格原文：小=继续阅读；中=继续阅读+今日章句；
 * 大=继续阅读+今日章句+听书控制+更新提醒）。
 *
 * 返回不可变列表，模板顺序固定，保证同一尺寸两次渲染结果逐字一致（刷新幂等前提之一）。
 */
object WidgetTemplateCatalog {

    private val BY_SIZE: Map<WidgetSize, List<WidgetTemplate>> = mapOf(
        WidgetSize.SMALL to listOf(WidgetTemplate.READING_CONTINUE),
        WidgetSize.MEDIUM to listOf(WidgetTemplate.READING_CONTINUE, WidgetTemplate.DAILY_VERSE),
        WidgetSize.LARGE to listOf(
            WidgetTemplate.READING_CONTINUE,
            WidgetTemplate.DAILY_VERSE,
            WidgetTemplate.AUDIO_CONTROL,
            WidgetTemplate.UPDATE_REMINDER,
        ),
    )

    /** 取某尺寸的模板槽位；未知尺寸回落 [WidgetSize.SMALL] 的映射。 */
    fun templatesFor(size: WidgetSize): List<WidgetTemplate> =
        BY_SIZE.getValue(size)
}
