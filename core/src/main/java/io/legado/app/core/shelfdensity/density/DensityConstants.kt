package io.legado.app.core.shelfdensity.density

/**
 * 书架密度 · 常量档（纯 JVM，零 Android / ui / 系统钟依赖）。
 * 为什么集中在本件：密度阈值、折算单位、容差都是可调口径，集中一处便于单测反例回源；
 * 本件只载不可变数值，不做密度计算。
 */
object DensityConstants {

    /** 折算单位宽度（像素）：密度按「每百像素书脊数」表达，避免条宽不同导致口径漂移。 */
    const val UNIT_WIDTH_PX: Int = 100

    /** 过密阈值：每单位宽度书脊数 ≥ 此值判 CROWDED，逐本书脊降级为色带。 */
    const val CROWD_PER_UNIT: Float = 6.0f

    /** 稀疏阈值：每单位宽度书脊数 < 此值判 SPARSE，剩余宽度补留白。 */
    const val SPARSE_PER_UNIT: Float = 1.5f

    /** 有效条宽下限：条宽 ≤ 此值说明布局尚未就绪，按数据不足处理，不做除法兜底。 */
    const val MIN_STRIP_PX: Int = 1

    /** 浮点比较容差：密度由 count/width 折算，存在除法舍入；断言与阈值判定用此容差。 */
    const val DENSITY_EPS: Float = 1e-6f
}
