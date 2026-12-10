package io.legado.app.core.host.nodejointblank

// 兜底夹取口径：有限值判定、区间夹取、默认值回落。
// 纯函数集合；任何分支都返回确定数值，不返回 null，也不抛异常。

/** 兜底指标计算器。 */
object BlankStats {

    /** 默认直径（毫米）：取常见把玩段量级，NaN 或缺值时回落到此代表值。 */
    const val DEFAULT_DIA = 30.0

    /** 默认壁厚（毫米）：与默认直径配套的常规壁厚。 */
    const val DEFAULT_WALL = 3.0

    /** 默认总长（毫米）：短料下限，保证回落对象仍可进入后续形制测算。 */
    val DEFAULT_LEN: Double = BlankBound.LEN_MIN

    /** 有限值判定：NaN 与正负无穷都视为不可用，先走默认值，再谈区间夹取。
     *  为什么先判有限再夹取：无穷大参与 clamp 虽不报错，但会掩盖缺值来源。 */
    fun isFinite(value: Double): Boolean = value.isFinite()

    /** 直径回落：非有限取默认值，有限则夹到 [下限, 上限]。
     *  返回值与是否被修正一并交给 Host，便于在 note 里说明。 */
    fun sanitizeDiameter(value: Double): Pair<Double, Boolean> {
        if (!isFinite(value)) return DEFAULT_DIA to true
        val clamped = value.coerceIn(BlankBound.DIA_MIN, BlankBound.DIA_MAX)
        return clamped to (clamped != value)
    }

    /** 壁厚回落：口径同直径；零壁厚由 Host 分派到专门兜底分支。 */
    fun sanitizeWall(value: Double): Pair<Double, Boolean> {
        if (!isFinite(value)) return DEFAULT_WALL to true
        val clamped = value.coerceIn(BlankBound.WALL_MIN, BlankBound.WALL_MAX)
        return clamped to (clamped != value)
    }

    /** 总长回落：口径同直径；负长由 Host 分派到专门兜底分支。 */
    fun sanitizeLength(value: Double): Pair<Double, Boolean> {
        if (!isFinite(value)) return DEFAULT_LEN to true
        val clamped = value.coerceIn(BlankBound.LEN_MIN, BlankBound.LEN_MAX)
        return clamped to (clamped != value)
    }

    /** 组合回落结果：三个字段的修正标记取或，任一被夹取即记 clamped。 */
    fun compose(
        diameter: Double,
        wall: Double,
        length: Double,
        diaClamped: Boolean,
        wallClamped: Boolean,
        lenClamped: Boolean,
        note: String
    ): BlankSafe = BlankSafe(
        safeDiameter = diameter,
        safeWall = wall,
        safeLength = length,
        clamped = diaClamped || wallClamped || lenClamped,
        note = note
    )

    /** 全默认安全对象：未识别类型与极端缺值的最终回落。 */
    fun defaultSafe(note: String): BlankSafe = BlankSafe(
        safeDiameter = DEFAULT_DIA,
        safeWall = DEFAULT_WALL,
        safeLength = DEFAULT_LEN,
        clamped = true,
        note = note
    )

    /** 按字段取上下限；新增字段必须在此补对应分支，否则回落全零区间。 */
    fun boundFor(field: BlankField): Pair<Double, Double> = when (field) {
        BlankField.DIAMETER -> BlankBound.DIA_MIN to BlankBound.DIA_MAX
        BlankField.WALL -> BlankBound.WALL_MIN to BlankBound.WALL_MAX
        BlankField.LENGTH -> BlankBound.LEN_MIN to BlankBound.LEN_MAX
    }

    /** 按字段取默认回落值；与全默认对象保持同一组数值。 */
    fun defaultFor(field: BlankField): Double = when (field) {
        BlankField.DIAMETER -> DEFAULT_DIA
        BlankField.WALL -> DEFAULT_WALL
        BlankField.LENGTH -> DEFAULT_LEN
    }

    /** 距区间边界的余量：值在区间内取距较近一端的距离，越界取负偏差。
     *  供复盘判断临界料是接近下限还是上限，不参与合法性拦截。 */
    fun marginToBound(value: Double, field: BlankField): Double {
        val (min, max) = boundFor(field)
        if (value < min) return value - min
        if (value > max) return value - max
        return minOf(value - min, max - value)
    }

    /** 安全对象是否等于全默认值：用于识别整段缺值 vs 仅单字段修正。 */
    fun isDefault(safe: BlankSafe): Boolean =
        safe.safeDiameter == DEFAULT_DIA &&
            safe.safeWall == DEFAULT_WALL &&
            safe.safeLength == DEFAULT_LEN

    /** 安全对象描述串：三字段取值加回落说明，供日志同源展示。 */
    fun describeSafe(safe: BlankSafe): String =
        "直径 ${"%.1f".format(safe.safeDiameter)}，" +
            "壁厚 ${"%.1f".format(safe.safeWall)}，" +
            "总长 ${"%.1f".format(safe.safeLength)}；${safe.note}"

    /** 字段中文标签只读口径：与 BlankField 枚举一一对应，供报表列名复用。 */
    fun fieldLabel(field: BlankField): String = field.label

    /** 兜底类型数量只读口径：当前六种，新增类型需同步枚举与 Host 分派。 */
    fun kindCount(): Int = BlankKind.values().size

    /** 被夹取到边界的字段清单：值等于对应字段下限或上限即记为被修正。
     *  供复盘定位是哪个字段触发了兜底，不靠 note 文本反推。 */
    fun clampedFields(safe: BlankSafe): List<BlankField> {
        val fields = mutableListOf<BlankField>()
        val (dMin, dMax) = boundFor(BlankField.DIAMETER)
        val (wMin, wMax) = boundFor(BlankField.WALL)
        val (lMin, lMax) = boundFor(BlankField.LENGTH)
        if (safe.safeDiameter == dMin || safe.safeDiameter == dMax) fields.add(BlankField.DIAMETER)
        if (safe.safeWall == wMin || safe.safeWall == wMax) fields.add(BlankField.WALL)
        if (safe.safeLength == lMin || safe.safeLength == lMax) fields.add(BlankField.LENGTH)
        return fields
    }
}
