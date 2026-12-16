package io.legado.app.ui2.perf

/**
 * 落文 · 规格性能红线 token 单源（第一批：帧率下限 / 场景粒子上限 / 沙盘容量）。
 *
 * 〔本件干什么〕把规格切片里此前没有实现锚点的性能红线数值收成 const 常量，一处定义、
 * 守卫与后续接线统一引用；注释逐条回源「切片:行号 + 原文短句」，改口径先改规格再改实现。
 *
 * 〔本件边界〕
 *  - 纯数值、零 Android / Compose 依赖，普通 JVM 单测可直接断言；
 *  - 只登记规格红线值，不在本件造运行时行为；尚未接到生产循环 / 生成器 / 池的项标记为
 *  「纸面」，接线状态逐条登记在 wip-PERFTOK-交付.md，不在件内臆造消费点；
 *  - 与既有单源同口径的值不复制第二份：如金环 80/55 归 ChronoTokens、沙盘容量归
 *  SandboxConfig、启动墨 / 金分组上限归 SplashParams，本文件只补缺口径。
 *
 * 〔口径冲突留痕〕切片-03:323 启动页「60 粒」与切片-01:87「≤140 粒（墨 50 + 金 80）」
 *  两组并存，规格内部口径待裁决；本件两条 token 各自按原文落值，不静改既有实现。
 */
object PerformanceRedlineTokens {

    // ───────────────────── 帧率红线（fps）─────────────────────

    /** 翻页帧率下限：切片-08:79「翻页掉帧 | 偶尔 40fps | 稳定 58-60fps」，下限 58fps。 */
    const val PAGE_TURN_FPS_FLOOR: Int = 58

    /** 低端机帧率保底：切片-08:34「低端机掉帧 | hardwareConcurrency < 4 → 粒子减半… | 50fps 保底」。 */
    const val LOW_END_TARGET_FPS: Int = 50

    /**
     * 中档 / 轻档切换阈值：漫画页帧率 30fps 以下降轻档（30–50 中档，50 以上满档）。
     * 口径与 TerrainLod.FPS_THRESHOLD（50f 地形降级）、MotionTierPolicy.LOW_FPS_THRESHOLD
     * （45.0 运动档）不同，三处阈值各自单源，不共用同一常量。
     */
    const val LOW_MID_TARGET_FPS: Int = 30

    /** 启动页帧率底线：切片-03:323「启动页 | 墨滴坠落 + 金粉粒子 | 60 | 55fps」。 */
    const val SPLASH_TARGET_FPS: Int = 55

    /** 地图 3D 地形帧率底线：切片-03:325「地图 3D 地形 | 高程地形 + 光柱 + 粒子上升 + 冲击环 | 200 | 45fps」。 */
    const val TERRAIN_TARGET_FPS: Int = 45

    // ───────────────────── 场景粒子上限（粒）─────────────────────

    /** 启动页粒子上限：切片-03:323 启动页粒子上限 60 粒。 */
    const val SPLASH_PARTICLE_CAP: Int = 60

    /** 阅读页背景水墨氛围粒子上限：切片-03:324 粒子上限 40 粒（极淡，不高于 #000 8%）。 */
    const val READING_BG_PARTICLE_CAP: Int = 40

    /** 地图 3D 地形粒子上限：切片-03:325 粒子上限 200 粒。 */
    const val TERRAIN_PARTICLE_CAP: Int = 200

    /** 启动页粒子总量上限：切片-01:87「Three.js 粒子：≤ 140 粒（墨 50 + 金 80）」。 */
    const val SPLASH_TOTAL_PARTICLE_CAP: Int = 140

    // ───────────────────── shader 行数上限（行 GLSL）─────────────────────

    /** 大气 fragment shader 行数上限：切片-19:69「大气 shader | fragment shader ≤ 20 行 GLSL」。 */
    const val ATMOSPHERE_SHADER_MAX_LINES: Int = 20

    /** 海洋 fragment shader 行数上限：切片-19:70「ocean shader | fragment shader ≤ 15 行 GLSL」。 */
    const val OCEAN_SHADER_MAX_LINES: Int = 15
}
