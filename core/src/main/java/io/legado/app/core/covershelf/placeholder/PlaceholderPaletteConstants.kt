package io.legado.app.core.covershelf.placeholder

/**
 * 占位配色 · 色板与口径常量（纯 JVM，零 Android / ui / 时间依赖）。
 * 为什么集中在本件：前景 / 底色轮换表、对比度底线、散列常数都是可调口径，集中一处便于
 * 单测反例回源；本件只载不可变数值与色样，不做配色裁决。
 */
object PlaceholderPaletteConstants {

    /** 对比度底线：前景压底色的亮度对比比不得低于此值；低于即回退安全对。取 WCAG AA 正文口径。 */
    const val CONTRAST_FLOOR: Double = 4.5

    /** FNV-1a 32 位初始偏移基线（FNV 规范常数；改动即历史配色全部漂移，禁调）。 */
    const val FNV_OFFSET_BASIS: Long = 2166136261L

    /** FNV-1a 32 位质数（FNV 规范常数；改动即配色口径漂移，禁调）。 */
    const val FNV_PRIME: Long = 16777619L

    /** 32 位掩码：乘 / 异或按低 32 位回绕，与无符号 32 位结果逐位一致。 */
    const val MASK32: Long = 0xFFFFFFFFL

    /** 前景轮换组：深墨 / 石青 / 落文金，只压在浅色底上；色样 RGB 恒在 0..255。 */
    val FOREGROUND: List<PlaceholderSwatch> = listOf(
        PlaceholderSwatch("墨色", 26, 26, 26),
        PlaceholderSwatch("石青", 31, 78, 98),
        PlaceholderSwatch("落文金", 146, 104, 34),
    )

    /** 底色轮换组：绢帛 / 纸白，浅色组，不进前景轮换，避免浅字压浅底失对比。 */
    val BACKGROUND: List<PlaceholderSwatch> = listOf(
        PlaceholderSwatch("绢帛底", 238, 228, 206),
        PlaceholderSwatch("纸白", 250, 248, 242),
    )

    /** 安全前景：对比度兜底时强制压在 [SAFE_BACKGROUND] 上，恒满足底线。 */
    val SAFE_FOREGROUND: PlaceholderSwatch = FOREGROUND[0]

    /** 安全底色：与 [SAFE_FOREGROUND] 配对，深墨压纸白。 */
    val SAFE_BACKGROUND: PlaceholderSwatch = BACKGROUND[1]
}
