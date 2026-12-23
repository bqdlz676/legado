package io.legado.app.core.map3ddeepen.heightfield

/**
 * 高度场采样 / 建场留痕封闭族：每条边界处置都落一条明确原因，不出现「静默吞掉」的非法输入。
 *
 * 为什么五类分开留痕：坐标非有限是调用方输入问题，越界钳边是范围换算问题，网格点置换与
 * 行宽裁剪是数据本身不齐，网格退化是构不成四边形；回查路径不同，混记一条会让接线层
 * 分不清该修输入、修投影还是修高程数据。纯 JVM，无日志无 IO，留痕交给调用方归集。
 */
sealed interface HeightFieldTrace {

    /** 采样坐标非有限（NaN / 无穷）：结果给 0.0，不把非有限值带进插值。axis 取 "u"/"v"。 */
    data class CoordNonFinite(val axis: String, val value: Double) : HeightFieldTrace

    /** 采样坐标越出 [0,1]：钳到对应边缘取值，不外推补高。edge 取 LEFT/RIGHT/TOP/BOTTOM。 */
    data class ClampedToEdge(val edge: String) : HeightFieldTrace

    /** 网格点原值非有限：建场时置换为 0.0，行列位置留痕供数据层清洗，不把 NaN 带入双线性。 */
    data class KnotReplaced(val row: Int, val col: Int, val original: Double) : HeightFieldTrace

    /** 行宽不齐：按最小行宽裁剪多出的格（取小者），不补零扩列伪装成高程洼地。 */
    data class RaggedRowTrimmed(val row: Int, val kept: Int, val dropped: Int) : HeightFieldTrace

    /** 网格退化（空表 / 行数<2 / 列数<2）：构不成双线性四边形，采样给 0.0 并记原因。 */
    data class DegenerateGrid(val reason: String) : HeightFieldTrace
}
