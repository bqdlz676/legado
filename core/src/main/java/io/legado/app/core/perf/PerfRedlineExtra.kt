package io.legado.app.core.perf

/**
 * GUARDPERF D 组剩余红线 · 补充常量单源（core 纯 JVM，零 `android.*` / 界面层包依赖）。
 *
 * 〔本单边界〕
 * 本对象只立「规格切片已写死、HEAD 尚无同口径常量」的红线数值；不接任何消费点、不改既有
 * 行为。每条常量注释回源「切片:行号 + 值 + 常量已立，消费点待接线」。后续渲染 / 词典 /
 * WebView 层接线时只允许引用本对象，不在画面或编排里另写同名数值，避免两处口径漂移。
 *
 * 〔与既有常量的隔离〕
 * 数值相同但语义不同的红线不混用：沙盘容量 / draw call 既有单源在沙盘配置对象；启动页墨 /
 * 金分组粒数既有单源在启动参数对象；地球仪首开 800ms 既有单源在地球仪配置对象；字体加载
 * 800ms 超时在字体回退参数对象，与 WebView 首开红线不是同一口径，不复用。本对象只补上述
 * 锚点未覆盖的缺口，已收口项在交付报告登记「已存在」，不重复定义。
 */
object PerfRedlineExtra {

    // ── 场景粒子数与帧率底线（切片-03 设计token · 粒子 / 帧率表）──────────────

    /**
     * 切片-03:323 启动页粒子数：60 粒（墨滴坠落 + 金粉粒子）。
     * 常量已立，消费点待接线。
     */
    const val SPLASH_PARTICLE_COUNT: Int = 60

    /**
     * 切片-03:323 启动页帧率底线：55fps。
     * 常量已立，消费点待接线。
     */
    const val SPLASH_TARGET_FPS: Int = 55

    /**
     * 切片-03:324 阅读页背景氛围粒子数：40 粒（极淡，不高于 #000 8%）。
     * 常量已立，消费点待接线。
     */
    const val READING_BG_PARTICLE_COUNT: Int = 40

    /**
     * 切片-03:324 阅读页背景帧率：保持 60fps，否则降级到静态。
     * 常量已立，消费点待接线。
     */
    const val READING_BG_TARGET_FPS: Int = 60

    /**
     * 切片-03:325 地图 3D 地形粒子数：200 粒（高程地形 + 光柱 + 粒子上升 + 冲击环）。
     * 常量已立，消费点待接线。
     */
    const val TERRAIN_PARTICLE_COUNT: Int = 200

    /**
     * 切片-03:325 地图 3D 地形帧率底线：45fps。
     * 常量已立，消费点待接线。
     */
    const val TERRAIN_TARGET_FPS: Int = 45

    // ── 启动页分组粒子总量（切片-01 启动动画）─────────────────────────────

    /**
     * 切片-01:86 启动页粒子总量上限：≤140 粒（墨 50 + 金 80）。
     * 墨 / 金分组上限已由启动参数对象的 INK_PARTICLES_MAX=50 / GOLD_PARTICLES_MAX=80
     * 收口，本常量只补总量红线。常量已立，消费点待接线。
     */
    const val SPLASH_TOTAL_PARTICLE_LIMIT: Int = 140

    // ── 纹理 atlas 合并（切片-08:31）──────────────────────────────────────

    /**
     * 切片-08:31 合并前独立 Canvas 纹理数：22 张（现状基线值）。
     * 合并后「1 张 atlas」红线已由沙盘配置对象的 LABEL_ATLAS_COUNT=1 收口，本对象不重复立 1。
     * 常量已立，消费点待接线。
     */
    const val ATLAS_SOURCE_TEXTURE_COUNT: Int = 22

    // ── 页面进入 / 首开时延预算 ───────────────────────────────────────────

    /**
     * 切片-04:27 地图页进入：地形渲染完成 ≤2s。
     * 常量已立，消费点待接线。
     */
    const val MAP_PAGE_ENTER_BUDGET_MS: Long = 2000L

    /**
     * 切片-08:82 WebView 首次打开 ≤800ms。
     * 隔离口径：字体回退参数对象 LOAD_TIMEOUT_MS=800L 是字体加载超时推定值；
     * 地球仪配置对象 FIRST_LOAD_MS=800 是地球仪 2K 纹理首开，均非同一场景红线，不复用。
     * 常量已立，消费点待接线。
     */
    const val WEBVIEW_FIRST_OPEN_BUDGET_MS: Long = 800L

    // ── 词典分项内存 / 时延预算（切片-08:19-23）───────────────────────────

    /**
     * 切片-08:19 zh_ci 内存上限：3MB（15.6MB → 3MB）。
     * 常量已立，消费点待接线。
     */
    const val DICT_ZH_CI_LIMIT_BYTES: Long = 3L * 1024L * 1024L

    /**
     * 切片-08:19 zh_ci 首查时延上限：≤50ms。
     * 常量已立，消费点待接线。
     */
    const val DICT_ZH_CI_FIRST_QUERY_BUDGET_MS: Long = 50L

    /**
     * 切片-08:21 allusion 单页扫描时延上限：≤80ms。
     * 常量已立，消费点待接线。
     */
    const val DICT_ALLUSION_SCAN_BUDGET_MS: Long = 80L

    /**
     * 切片-08:22 person 内存上限：2MB（12MB → 2MB）。
     * 常量已立，消费点待接线。
     */
    const val DICT_PERSON_LIMIT_BYTES: Long = 2L * 1024L * 1024L

    /**
     * 切片-08:23 person_terms 匹配时延上限：≤5ms。
     * 常量已立，消费点待接线。
     */
    const val DICT_PERSON_TERMS_MATCH_BUDGET_MS: Long = 5L
}
