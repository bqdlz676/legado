package io.legado.app.ui.main.storage

/**
 * 存储页六类缓存的稳定标识。
 *
 * 为什么单列枚举：统计、清理、行渲染、确认弹窗共用同一套口径；文案与清理说明只在这一处维护，
 * 避免页面措辞与真实目录口径漂移。枚举顺序即页面自上而下的展示顺序。
 *
 * @property title 行主标题（中文短名）。
 * @property blurb 行副文案：这一类缓存装的是什么。
 * @property cleanNote 清理口径，进二次确认弹窗；写明删什么、保留什么。
 */
enum class StorageBucket(
    val title: String,
    val blurb: String,
    val cleanNote: String,
) {

    SOURCE(
        title = "书源缓存",
        blurb = "规则变量 / 探索缓存 / 来源导入快照",
        cleanNote = "清除书源运行时落盘变量与导入快照；不删除书源条目、分组与订阅源本身。",
    ),

    COVER(
        title = "封面",
        blurb = "Glide 封面图与阅读记录本地封面副本",
        cleanNote = "删除已下载的封面图缓存；书架记录、封面原图链接与阅读进度保留。",
    ),

    CONTENT(
        title = "正文缓存",
        blurb = "离线章节正文、漫画图片与缓存电子书",
        cleanNote = "删除已缓存的章节正文、漫画图片与缓存电子书；下次阅读按需重新加载。",
    ),

    AUDIO(
        title = "音频缓存",
        blurb = "朗读音频 / 播放器分片 / TTS 缓存",
        cleanNote = "删除已下载的朗读音频、播放器分片与 TTS 临时件；朗读引擎与设置保留。",
    ),

    PACK(
        title = "数据包",
        blurb = "语料包下载残留与解包暂存",
        cleanNote = "仅清下载临时件（.part）与解包暂存（.staging）；已装数据包与索引保留。",
    ),

    OTHER(
        title = "其它",
        blurb = "配置导出 / 日志 / 上传临时件等残余缓存",
        cleanNote = "删除登记在册的残余临时目录、日志与临时上传件；未识别的用户文件不触碰。",
    ),
}
