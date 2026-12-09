package io.legado.app.core.terrain

import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import kotlin.math.abs

/**
 * 高程瓦片层级：world 全球金字塔 / battle 战役局部。
 * 为什么分两层：全球片与战役片目录命名不同（战役片多一层 campaign 子目录），路径解析按层分流。
 */
enum class TerrariumLayer {
    /** 全球金字塔：`world/z{z}/{x}_{y}.png`。 */
    WORLD,

    /** 战役局部：`battle/z{z}/{campaign}/{x}_{y}.png`。 */
    BATTLE,
}

/**
 * 瓦片坐标引用（不可变快照）。
 * @param layer 层级（world / battle）
 * @param z 缩放层级；x 列东向递增；y 行南向递增（原点左上角）
 * @param campaign 战役 slug；battle 层必填，world 层忽略
 */
data class TerrariumTileRef(
    val layer: TerrariumLayer,
    val z: Int,
    val x: Int,
    val y: Int,
    val campaign: String? = null,
)

/** 瓦片地理边界（度；north/south 纬向上下边，west/east 经向左右边）。 */
data class TileBounds(
    val west: Double,
    val east: Double,
    val north: Double,
    val south: Double,
)

/**
 * Terrarium 高程瓦片：路径解析 + 纯 JVM PNG 解码 + RGB 三通道 → 米制高程。
 *
 * 归属理由：瓦片编号 → 资产相对路径、PNG 字节 → 高程栅格、Terrarium 公式换算，全是
 * 只吃字节与标量的纯函数；磁盘读取 / 缓存 / 贴图上传归上层注入，本件不读盘、不联网。
 *
 * 编码口径（对齐 `data_scripts/terrain_common.py` 与仓内 `_index.json`）：
 *  `elevation = R*256 + G + B/256 - 32768`（米，8-bit RGB，256×256）。
 *
 * 值域口径（规格与实测数据的取舍，见常量注释）：物理带 [-12000, 9000] 米为解码验收带
 * （深海沟至珠峰）；[-500, 9000] 为陆地展示带，低于 -500 的大洋盆不是坏点——实测 z5
 * 洋盆像素 -6014m，解码不按陆地带判废。
 */
object TerrariumTiles {

    /** 解码验收物理下限（米）：对齐 terrain_common.ELEV_MIN=-12000，海沟下界。 */
    const val ELEV_PHYSICAL_MIN: Float = -12000f

    /** 解码验收物理上限（米）：对齐 terrain_common.ELEV_MAX=9000，珠峰上界。 */
    const val ELEV_PHYSICAL_MAX: Float = 9000f

    /** 陆地展示下限（米）：岸线 / 陆面配色阈值；大洋盆低于此值不判坏。 */
    const val ELEV_LAND_MIN: Float = -500f

    /** 标准瓦片边长 px：对齐 XYZ 惯例与仓内实测 256。 */
    const val TILE_PX: Int = 256

    /** 安全层级上限：2^z 列数不溢出 Int；资产金字塔实际用到 z10，留余量到 20。 */
    private const val MAX_SAFE_ZOOM: Int = 20

    /** 单维硬上限 px：防畸形头声明天文尺寸导致 inflate / 栅格阶段 OOM。 */
    private const val HARD_DIMENSION: Int = 8192

    /** 像素总数硬上限：8MP，raw 缓冲与栅格峰值留内存余量。 */
    private const val HARD_PIXEL_CAP: Long = 8_000_000L

    /** PNG 签名八字节：89 50 4E 47 0D 0A 1A 0A。 */
    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
    )

    /**
     * 瓦片编号 → 资产相对路径（相对 `app/src/main/assets/` 根）。
     * world 平铺 `z{z}/{x}_{y}.png`；battle 多一层 campaign 子目录。
     */
    fun resolvePath(ref: TerrariumTileRef): String = when (ref.layer) {
        TerrariumLayer.WORLD -> "map/heightmaps/world/z${ref.z}/${ref.x}_${ref.y}.png"
        TerrariumLayer.BATTLE ->
            "map/heightmaps/battle/z${ref.z}/${ref.campaign ?: "_"}/${ref.x}_${ref.y}.png"
    }

    /** Terrarium 公式：RGB 三通道 → 米制高程；越物理带夹紧，不产 NaN / 无穷。 */
    fun elevation(r: Int, g: Int, b: Int): Float {
        val raw = r * 256 + g + b / 256.0 - 32768.0
        return raw.toFloat().coerceIn(ELEV_PHYSICAL_MIN, ELEV_PHYSICAL_MAX)
    }

    /** 瓦片编号 → 地理边界；z 越界（位运算溢出风险）或行列越界返回 null，上层落降级分支。 */
    fun boundsOf(z: Int, x: Int, y: Int): TileBounds? {
        if (z !in 0..MAX_SAFE_ZOOM) return null
        val cols = 1 shl z
        if (x < 0 || x >= cols || y < 0 || y >= cols) return null
        val tileW = 360.0 / cols
        val tileH = 180.0 / cols
        val west = x * tileW - 180.0
        val north = 90.0 - y * tileH
        return TileBounds(west, west + tileW, north, north - tileH)
    }

    /**
     * PNG 字节 → 高程瓦片；不可解（空字节 / 签名错 / 非 8-bit / Adam7 隔行 / 畸形尺寸 /
     * inflate 失败）返回 null，由调用方落缺瓦降级，不在解码本体抛异常穿透。
     *
     * 解码器为内核自包含最小实现：只依赖 JDK [Inflater]，不引 javax.imageio / Android
     * BitmapFactory；纯 JVM 单测与 Android 运行时同一通路。支持色彩类型 0 灰度、2 RGB、
     * 3 调色板、4 灰度+Alpha、6 RGBA；Alpha 不参与高程。16-bit 深不支持。
     *
     * @param bytes PNG 字节；null 或空串直接判不可解
     * @param z/x/y 回填到瓦片快照的编号；解码本体不解析编号，由装载方给定
     */
    fun decode(bytes: ByteArray?, z: Int = 0, x: Int = 0, y: Int = 0): TerrariumTile? {
        if (bytes == null || bytes.size < 8) return null
        for (i in 0..7) if (bytes[i] != PNG_SIGNATURE[i]) return null

        var offset = 8
        var width = 0
        var height = 0
        var bitDepth = 0
        var colorType = -1
        var interlace = 0
        val idat = ByteArrayOutputStream()
        val palette = ArrayList<IntArray>()

        while (offset + 8 <= bytes.size) {
            val length = readBE32(bytes, offset)
            val type = String(bytes, offset + 4, 4, Charsets.US_ASCII)
            val dataStart = offset + 8
            val dataEnd = dataStart + length
            // 畸形长度（负数 / 越界）直接判不可解，不让 chunk 边界在坏头上漂移。
            if (length < 0 || dataEnd > bytes.size || dataEnd + 4 > bytes.size) return null
            when (type) {
                "IHDR" -> {
                    if (length < 13) return null
                    width = readBE32(bytes, dataStart)
                    height = readBE32(bytes, dataStart + 4)
                    bitDepth = bytes[dataStart + 8].toInt() and 0xFF
                    colorType = bytes[dataStart + 9].toInt() and 0xFF
                    interlace = bytes[dataStart + 12].toInt() and 0xFF
                }
                "PLTE" -> {
                    palette.clear()
                    var p = dataStart
                    while (p + 3 <= dataEnd) {
                        palette.add(
                            intArrayOf(
                                bytes[p].toInt() and 0xFF,
                                bytes[p + 1].toInt() and 0xFF,
                                bytes[p + 2].toInt() and 0xFF,
                            ),
                        )
                        p += 3
                    }
                }
                "IDAT" -> idat.write(bytes, dataStart, length)
                "IEND" -> break
            }
            offset = dataEnd + 4 // 跳过 CRC；纯 JVM 通路不做完整性核验，坏像素由值域夹紧兜底。
        }

        if (width <= 0 || height <= 0) return null
        if (bitDepth != 8 || interlace != 0) return null
        if (width > HARD_DIMENSION || height > HARD_DIMENSION ||
            width.toLong() * height.toLong() > HARD_PIXEL_CAP
        ) return null
        val channels = channelsOf(colorType) ?: return null
        if (colorType == 3 && palette.isEmpty()) return null

        val expectedRaw = height * (1 + width * channels)
        val inflated = inflateIdat(idat.toByteArray(), expectedRaw) ?: return null

        val elevations = FloatArray(width * height)
        val stride = width * channels
        var prev = IntArray(stride)
        var curr = IntArray(stride)
        var rawOffset = 0
        for (row in 0 until height) {
            val filter = inflated[rawOffset].toInt() and 0xFF
            if (filter !in 0..4) return null
            rawOffset += 1
            for (i in 0 until stride) {
                val raw = inflated[rawOffset + i].toInt() and 0xFF
                curr[i] = reconstruct(filter, i, channels, raw, curr, prev)
            }
            for (col in 0 until width) {
                val rgb = rgbOf(colorType, col, channels, curr, palette)
                elevations[row * width + col] = elevation(rgb[0], rgb[1], rgb[2])
            }
            val swap = prev
            prev = curr
            curr = swap
            rawOffset += stride
        }
        return TerrariumTile(z, x, y, width, height, elevations, degraded = false)
    }

    // ─────────────────────────── 内部解码辅助 ───────────────────────────

    /** IDAT 充气：循环充气直到 finished；输入截断 / 解压长度不符期望返回 null。 */
    private fun inflateIdat(idat: ByteArray, expectedRaw: Int): ByteArray? {
        val inflater = Inflater(false)
        return try {
            inflater.setInput(idat)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(65536)
            // 不能单次 inflate：zlib 流可由多个 deflate 块拼接，单次调用会短读，循环到 finished。
            while (!inflater.finished()) {
                if (inflater.needsInput()) return null
                val n = inflater.inflate(buf)
                if (n <= 0) return null
                out.write(buf, 0, n)
            }
            if (out.size() != expectedRaw) return null
            out.toByteArray()
        } catch (_: Throwable) {
            null
        } finally {
            // 提前返 null（截断流 / 短读）与 catch 两条路径同样释放本地 inflater，对齐流 use 的 finally 收口口径。
            inflater.end()
        }
    }

    /** 色彩类型 → 通道数；不支持的类型返回 null。 */
    private fun channelsOf(colorType: Int): Int? = when (colorType) {
        0 -> 1
        2 -> 3
        3 -> 1
        4 -> 2
        6 -> 4
        else -> null
    }

    /** 像素 RGB 三元组；灰度 / 灰度+Alpha 三通道取同值，Alpha 丢弃。 */
    private fun rgbOf(
        colorType: Int,
        col: Int,
        channels: Int,
        line: IntArray,
        palette: List<IntArray>,
    ): IntArray = when (colorType) {
        0 -> intArrayOf(line[col], line[col], line[col])
        4 -> intArrayOf(line[col * 2], line[col * 2], line[col * 2])
        2 -> intArrayOf(line[col * 3], line[col * 3 + 1], line[col * 3 + 2])
        6 -> intArrayOf(line[col * 4], line[col * 4 + 1], line[col * 4 + 2])
        3 -> palette.getOrElse(line[col]) { intArrayOf(0, 0, 0) }
        else -> intArrayOf(0, 0, 0)
    }

    /** PNG 扫描线反滤波（filter 0..4）；bpp = 通道数（8-bit 深）。 */
    private fun reconstruct(
        filter: Int,
        i: Int,
        bpp: Int,
        raw: Int,
        curr: IntArray,
        prev: IntArray,
    ): Int {
        val left = if (i >= bpp) curr[i - bpp] else 0
        val up = prev[i]
        val upLeft = if (i >= bpp) prev[i - bpp] else 0
        val recon = when (filter) {
            0 -> raw
            1 -> raw + left
            2 -> raw + up
            3 -> raw + (left + up) / 2
            4 -> raw + paeth(left, up, upLeft)
            else -> return -1
        }
        return recon and 0xFF
    }

    /** Paeth 预测器：取 a / b / c 中距预测值最近者。 */
    private fun paeth(a: Int, b: Int, c: Int): Int {
        val p = a + b - c
        val pa = abs(p - a)
        val pb = abs(p - b)
        val pc = abs(p - c)
        return when {
            pa <= pb && pa <= pc -> a
            pb <= pc -> b
            else -> c
        }
    }

    /** 大端 32 位读 PN  chunk 长度 / IHDR 尺寸。 */
    private fun readBE32(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
}

/**
 * 解码后的不可变高程瓦片快照。
 *
 * 不可变口径：backing 数组私有，对外只走 [at] / [valueAt]（零拷贝标量）；自有副本走
 * [toFloatArray]，避免外部拿到数组句柄改写共享源栅格。
 *
 * @param elevations 行优先高程（米）；行 0 = 北缘、列 0 = 西缘，与瓦片经纬同向
 * @param degraded true = 合成 / 降级栅格；false = 真实 PNG 解码产物
 */
data class TerrariumTile(
    val z: Int,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    private val elevations: FloatArray,
    val degraded: Boolean,
) {

    /** 像素总数。 */
    val size: Int get() = width * height

    /** 格点是否在瓦片内。 */
    fun inBounds(col: Int, row: Int): Boolean = col in 0 until width && row in 0 until height

    /** 取高程；越界按边缘钳制返回，不抛。 */
    fun at(col: Int, row: Int): Float {
        val c = col.coerceIn(0, width - 1)
        val r = row.coerceIn(0, height - 1)
        return elevations[r * width + c]
    }

    /** 按扁平下标只读取一格高程；零拷贝，返回标量不携带数组句柄。 */
    fun valueAt(index: Int): Float = elevations[index]

    /** 导出一份防御性副本；调用方可自由改写自己的副本，不影响缓存内的源栅格。 */
    fun toFloatArray(): FloatArray = elevations.copyOf()

    /** 瓦片地理边界；编号越界返回 null（与 [TerrariumTiles.boundsOf] 同口径）。 */
    fun bounds(): TileBounds? = TerrariumTiles.boundsOf(z, x, y)
}
