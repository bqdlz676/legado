package io.legado.app.core.port

/**
 * 版面避让 / 主题令牌 / 图像解码三端口契约（core 纯 JVM 副作用端口，实现可换）。
 *
 * 〔分工·冻结〕[ImageMeasurePort] 只测原图宽高，本件 [ImageDecodePort] 管按目标尺寸采样解码与失败分类；
 * `core/theme` 派生契约由种子色派生令牌表，本件 [ThemeTokenPort] 只按规格名查表取值、不做派生、不存用户偏好。
 * 避让数值单位 px，坐标系原点左上、x 右 y 下，与 `core/sheet/SheetHeightSnapper.kt` 对齐；字号 sp、
 * 行距倍数、圆角 / 模糊半径 dp。越界 / 未知 / 失败一律 sealed 分型，禁 `null`、禁静默兜底、禁抛异常穿透。
 */

// ============================== 一、版面避让端口 ==============================

/**
 * 版面安全区与键盘避让端口。消费方：`core/sheet/SheetHeightSnapper.kt`（底边 / 键盘避让，同一 px 口径）、
 * `core/card/CardSizeNegotiator.kt`（扣安全区算可用宽高）、`core/compute/PageTrimBleed.kt`（关键内容不越安全框）。
 * 异常入参落分型，不抛异常、不返回 `null`。
 */
interface InsetsPort {

    /** 取当前避让快照；合法 / 键盘超屏 / 输入非法三态见 [InsetsOutcome]。 */
    fun currentSnapshot(): InsetsOutcome

    /** 订阅快照变化：安全区、键盘高度、系统栏或朝向变化时回调新快照；返回撤订句柄。 */
    fun observeSnapshot(listener: (InsetsSnapshot) -> Unit): InsetsSubscription

    /** 按句柄撤订；已撤订 / 句柄不属于本实例时静默空操作。 */
    fun cancelSubscription(subscription: InsetsSubscription)
}

/** 系统栏可见性：可见 / 隐藏 / 未知；探测不到回未知，不猜可见。 */
enum class SystemBars { VISIBLE, HIDDEN, UNKNOWN }

/** 版面朝向：竖屏 / 横屏；切换后宽高边与安全区随新朝向重算。 */
enum class Orientation { PORTRAIT, LANDSCAPE }

/**
 * 避让快照纯数据（不可变，不携平台窗口句柄）；单位全部 px。[keyboardHeightPx] 为键盘可见高度，
 * `0` 表示未弹出；[screenWidthPx]/[screenHeightPx] 供键盘超屏比对。
 */
data class InsetsSnapshot(
    val leftPx: Int,
    val topPx: Int,
    val rightPx: Int,
    val bottomPx: Int,
    val keyboardHeightPx: Int,
    val systemBars: SystemBars,
    val orientation: Orientation,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
)

/** 避让订阅句柄纯数据标识；token 同实例内唯一，消费方不解析内部结构。 */
data class InsetsSubscription(val token: String)

/** 避让结果封闭集合：合法快照与两类异常态一一对应；禁 `null` 兜底、禁静默降级。 */
sealed interface InsetsOutcome {

    /** 合法快照：四边 / 键盘 / 朝向齐备，可直接参与避让计算。 */
    data class Valid(val snapshot: InsetsSnapshot) : InsetsOutcome

    /** 键盘超屏：键盘高度大于屏高；core 不裁切、不钳位，交接线层兜底并提示异常。 */
    data class KeyboardExceedsScreen(
        val keyboardHeightPx: Int,
        val screenHeightPx: Int,
        val reason: String,
    ) : InsetsOutcome

    /** 输入非法：负边距 / 非正屏宽高；[raw] 保留原始快照供回源核对。 */
    data class Invalid(val reason: String, val raw: InsetsSnapshot?) : InsetsOutcome
}

/**
 * 内存假实现：快照由脚本切换，订阅者按登记顺序收回调；确定性推演，同状态两次读数逐字段一致。
 */
class FixedInsets(initial: InsetsSnapshot) : InsetsPort {

    private var snapshot: InsetsSnapshot = initial
    private val listeners: MutableMap<String, (InsetsSnapshot) -> Unit> = LinkedHashMap()
    private var nextToken: Long = 0

    override fun currentSnapshot(): InsetsOutcome {
        val s = snapshot
        if (s.leftPx < 0 || s.topPx < 0 || s.rightPx < 0 || s.bottomPx < 0 ||
            s.keyboardHeightPx < 0 || s.screenWidthPx <= 0 || s.screenHeightPx <= 0
        ) {
            return InsetsOutcome.Invalid(
                reason = "避让快照含负值或屏宽高非正：边 ${s.leftPx}/${s.topPx}/${s.rightPx}/${s.bottomPx}，" +
                    "键盘 ${s.keyboardHeightPx}，屏 ${s.screenWidthPx}×${s.screenHeightPx}",
                raw = s,
            )
        }
        if (s.keyboardHeightPx > s.screenHeightPx) {
            return InsetsOutcome.KeyboardExceedsScreen(
                keyboardHeightPx = s.keyboardHeightPx,
                screenHeightPx = s.screenHeightPx,
                reason = "键盘高度 ${s.keyboardHeightPx}px 大于屏高 ${s.screenHeightPx}px；不就近钳位",
            )
        }
        return InsetsOutcome.Valid(s)
    }

    override fun observeSnapshot(listener: (InsetsSnapshot) -> Unit): InsetsSubscription {
        val token = "insets-${nextToken++}"
        listeners[token] = listener
        return InsetsSubscription(token)
    }

    override fun cancelSubscription(subscription: InsetsSubscription) {
        listeners.remove(subscription.token)
    }

    /** 脚本切换键盘高度（px）；`0` 收起键盘；切换后通知在册订阅者。 */
    fun setKeyboardHeightPx(heightPx: Int) {
        snapshot = snapshot.copy(keyboardHeightPx = heightPx)
        notifyListeners()
    }

    /** 脚本切换朝向；切换后通知在册订阅者，供横竖屏重排口径推演。 */
    fun setOrientation(orientation: Orientation) {
        snapshot = snapshot.copy(orientation = orientation)
        notifyListeners()
    }

    /** 脚本切换系统栏可见性；切换后通知在册订阅者。 */
    fun setSystemBars(bars: SystemBars) {
        snapshot = snapshot.copy(systemBars = bars)
        notifyListeners()
    }

    /** 当前在册订阅者数；撤订后不计入。 */
    fun subscriberCount(): Int = listeners.size

    private fun notifyListeners() {
        listeners.values.toList().forEach { it(snapshot) }
    }
}

// ============================== 二、主题令牌端口 ==============================

/**
 * 主题令牌查表端口。消费方：`core/preset/TypesetPresetResolver.kt`（字号 / 行距 / 纸色）、
 * `core/render/FrostedBlurSpec.kt`（模糊半径）、`core/card/CardSizeNegotiator.kt`（圆角 / 内边距）、
 * `core/render/FrostedGlassContract.kt` 与 `core/render/GlowHaloProfile.kt`（叠色 / 辉光色）。
 * 令牌集合只来自规格色板与 `core/theme` 既有档位；未知令牌拒绝并留痕，不兜底成黑色。
 */
interface ThemeTokenPort {

    /** 按令牌名取一枚令牌值；未命中走 [ThemeTokenOutcome.UnknownToken]，不返回 `null`、不猜色。 */
    fun resolve(tokenName: String): ThemeTokenOutcome

    /** 批量查表：逐枚分型为命中与未知；未知项逐条留名与理由，不整批拒绝。 */
    fun resolveAll(names: List<String>): ThemeTokenBatchOutcome
}

/** 令牌值封闭族：色值 / 字号 / 行距倍数 / 圆角 dp / 模糊半径 dp 五类各自成支，不共用可变字段。 */
sealed interface ThemeTokenValue {

    /** 色值：打包 ARGB，不绑定平台 Color 类型。 */
    data class ColorToken(val argb: Int) : ThemeTokenValue

    /** 字号（sp）；登记表内令牌已过 > 0 合法闸。 */
    data class FontSizeToken(val sp: Double) : ThemeTokenValue

    /** 行距倍数（相对字号，无量纲，如 1.8）。 */
    data class LineHeightRatioToken(val ratio: Double) : ThemeTokenValue

    /** 圆角半径（dp）。 */
    data class RadiusToken(val dp: Double) : ThemeTokenValue

    /** 模糊半径（dp），供磨砂 / 辉光口径取用。 */
    data class BlurRadiusToken(val dp: Double) : ThemeTokenValue
}

/** 单枚查表结果封闭态：命中 / 未知；未知项带拒绝留痕供审计回源。 */
sealed interface ThemeTokenOutcome {

    /** 命中：令牌名与登记表逐字符一致。 */
    data class Resolved(
        val tokenName: String,
        val value: ThemeTokenValue,
    ) : ThemeTokenOutcome

    /** 未知令牌：[priorRejections] 为本实例此前被拒名留痕；精确匹配口径，不就近猜色。 */
    data class UnknownToken(
        val rawName: String,
        val reason: String,
        val priorRejections: List<String>,
    ) : ThemeTokenOutcome
}

/** 批量查表结果封闭态：逐项分型集合 / 空批量；禁 `null` 兜底。 */
sealed interface ThemeTokenBatchOutcome {

    /** 批量完成：命中与未知各自成表，顺序与输入名序一致。 */
    data class BatchResolved(
        val resolved: List<ThemeTokenOutcome.Resolved>,
        val unknown: List<ThemeTokenOutcome.UnknownToken>,
    ) : ThemeTokenBatchOutcome

    /** 空批量：输入名集合为空；不按默认令牌表凑结果。 */
    data class BatchEmpty(val reason: String) : ThemeTokenBatchOutcome
}

/**
 * 内存假实现：令牌表构造时登记，查表精确匹配；未知名追加到拒绝留痕表。
 *
 * @param registry 令牌名 → 令牌值；默认取 [specRegistry] 规格基线表
 */
class StaticThemeTokens(
    private val registry: Map<String, ThemeTokenValue> = specRegistry(),
) : ThemeTokenPort {

    private val rejectedLog: MutableList<String> = mutableListOf()

    override fun resolve(tokenName: String): ThemeTokenOutcome {
        val hit = registry[tokenName]
        if (hit != null) return ThemeTokenOutcome.Resolved(tokenName, hit)
        rejectedLog.add(tokenName)
        return ThemeTokenOutcome.UnknownToken(
            rawName = tokenName,
            reason = "令牌名「$tokenName」不在规格色板 / 既有档位表内；精确匹配（大小写敏感），" +
                "不就近猜色、不兜底成黑色",
            priorRejections = rejectedLog.toList(),
        )
    }

    override fun resolveAll(names: List<String>): ThemeTokenBatchOutcome {
        if (names.isEmpty()) return ThemeTokenBatchOutcome.BatchEmpty("令牌名集合为空；无可查表项")
        val resolved = ArrayList<ThemeTokenOutcome.Resolved>()
        val unknown = ArrayList<ThemeTokenOutcome.UnknownToken>()
        names.forEach { name ->
            when (val outcome = resolve(name)) {
                is ThemeTokenOutcome.Resolved -> resolved += outcome
                is ThemeTokenOutcome.UnknownToken -> unknown += outcome
            }
        }
        return ThemeTokenBatchOutcome.BatchResolved(resolved = resolved, unknown = unknown)
    }

    /** 已被拒绝令牌名留痕（发生序）；只读快照。 */
    fun rejectedNames(): List<String> = rejectedLog.toList()

    companion object {

        /**
         * 规格基线表：色值出自切片-03 颜色 Token 段；字号 / 行距出自切片-09（正文 18sp、注音
         * 10sp、行距 ×1.8，分组标题 14sp 见切片-03）；圆角 16dp 与毛玻璃 8dp 出自切片-25。
         */
        fun specRegistry(): Map<String, ThemeTokenValue> = mapOf(
            "color.page" to ThemeTokenValue.ColorToken(0xFFF7F1E6L.toInt()),
            "color.surface" to ThemeTokenValue.ColorToken(0xFFEFE8D8L.toInt()),
            "color.overlay" to ThemeTokenValue.ColorToken(packArgb(26, 20, 16, 0.45)),
            "color.text.primary" to ThemeTokenValue.ColorToken(0xFF1A1410L.toInt()),
            "color.text.secondary" to ThemeTokenValue.ColorToken(0xFF5C4F3AL.toInt()),
            "color.text.tertiary" to ThemeTokenValue.ColorToken(0xFF9B9687L.toInt()),
            "color.text.accent" to ThemeTokenValue.ColorToken(0xFFC23B2EL.toInt()),
            "brand.gold" to ThemeTokenValue.ColorToken(0xFFD4A54AL.toInt()),
            "brand.copper" to ThemeTokenValue.ColorToken(0xFF8B6914L.toInt()),
            "color.link" to ThemeTokenValue.ColorToken(0xFFC23B2EL.toInt()),
            "color.divider" to ThemeTokenValue.ColorToken(packArgb(26, 20, 16, 0.08)),
            "color.glow" to ThemeTokenValue.ColorToken(packArgb(212, 165, 74, 0.30)),
            "font.size.body" to ThemeTokenValue.FontSizeToken(18.0),
            "font.size.note" to ThemeTokenValue.FontSizeToken(10.0),
            "font.size.groupTitle" to ThemeTokenValue.FontSizeToken(14.0),
            "line.height.body" to ThemeTokenValue.LineHeightRatioToken(1.8),
            "radius.card" to ThemeTokenValue.RadiusToken(16.0),
            "blur.glass" to ThemeTokenValue.BlurRadiusToken(8.0),
        )

        /** 带透明度 ARGB 打包：alpha 按 [0,1] 折到 0–255 取整；不调平台 Color 类。 */
        private fun packArgb(r: Int, g: Int, b: Int, alpha: Double): Int {
            val a = Math.round(alpha.coerceIn(0.0, 1.0) * 255.0).toInt()
            return (a shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
}

// ============================== 三、图像解码端口 ==============================

/**
 * 图像解码端口。消费方：`core/thumb/CoverThumbPlanner.kt`（按槽位目标尺寸解码封面）、
 * `core/host/card/CardHostContract.kt`（封面引用按槽位解码，快照不持位图）、
 * `core/compute/SealStampLayout.kt` 与 `core/compute/ColophonLayout.kt`（印面 / 落款位图衔接）。
 * 返回纯数据描述，不持平台位图类型；重试次数由请求带入并在结果留痕，端口不自动重试。
 */
interface ImageDecodePort {

    /** 按目标尺寸与采样档解码一路图像；失败分类落 [ImageDecodeOutcome]，不抛异常。 */
    fun decode(request: ImageDecodeRequest): ImageDecodeOutcome

    /** 当前实现可受理格式标签表；未在表内的格式不解码。 */
    fun supportedFormats(): List<String>
}

/** 采样档：全分辨率 / 二分 / 四分 / 八分；档位越降，解码像素与内存压力越小。 */
enum class SampleTier { FULL, HALF, QUARTER, EIGHTH }

/**
 * 解码请求纯数据（不可变；源引用为标识串，不携平台句柄）。
 *
 * @param targetWidth 目标宽（px）；≤ 0 落 [ImageDecodeOutcome.InvalidTarget]
 * @param targetHeight 目标高（px）；≤ 0 同上
 * @param attempt 第几次解码尝试（从 1 起）；端口只留痕，重试节奏由上层调度
 */
data class ImageDecodeRequest(
    val sourceRef: String,
    val bytes: ByteArray,
    val targetWidth: Int,
    val targetHeight: Int,
    val sampleTier: SampleTier,
    val attempt: Int,
)

/** 已解码位图描述（纯数据，不是平台位图对象）。[pixelCount] 供内存预算对账；[payloadBytes] 不回传为 `null`。 */
data class DecodedImage(
    val width: Int,
    val height: Int,
    val formatLabel: String,
    val sampleApplied: SampleTier,
    val pixelCount: Long,
    val hasAlpha: Boolean,
    val payloadBytes: ByteArray?,
)

/** 解码结果封闭族：成功 + 四类边界各一支；每支带 [attempt] 留痕，禁 `null`、禁静默降级。 */
sealed interface ImageDecodeOutcome {

    /** 解码成功：位图描述见 [image]。 */
    data class Decoded(val image: DecodedImage, val attempt: Int) : ImageDecodeOutcome

    /** 字节损坏：头 / 体校验失败，解不出尺寸；不猜默认位图。 */
    data class Corrupt(
        val sourceRef: String,
        val attempt: Int,
        val reason: String,
    ) : ImageDecodeOutcome

    /** 超大图：源边长超上限；登记源宽高与像素上限，交上层降采样或拒载。 */
    data class TooLarge(
        val sourceRef: String,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val pixelLimit: Long,
        val attempt: Int,
        val reason: String,
    ) : ImageDecodeOutcome

    /** 格式不支持：格式标签不在可受理表内；不兜底成默认格式。 */
    data class UnsupportedFormat(
        val sourceRef: String,
        val formatLabel: String,
        val attempt: Int,
        val reason: String,
    ) : ImageDecodeOutcome

    /** 目标非法：目标宽或高 ≤ 0；不静默取源图尺寸兜底。 */
    data class InvalidTarget(
        val sourceRef: String,
        val targetWidth: Int,
        val targetHeight: Int,
        val attempt: Int,
        val reason: String,
    ) : ImageDecodeOutcome
}

/**
 * 脚本化内存假实现：按源引用前缀产出正常 / 损坏 / 超大 / 不支持四类结果，同请求两次结果一致。
 * `ok:`→Decoded；`corrupt:`→Corrupt；`oversize:`→TooLarge（边长取 [MAX_SIDE_PX]）；
 * `unsupported:`→UnsupportedFormat。目标尺寸 ≤ 0 先落 InvalidTarget；尝试记入 [attemptLog]。
 */
class ScriptedImageDecoder(
    private val formats: List<String> = listOf("jpeg", "png", "webp"),
) : ImageDecodePort {

    private val attemptLog: MutableList<Pair<String, Int>> = mutableListOf()

    override fun supportedFormats(): List<String> = formats.toList()

    override fun decode(request: ImageDecodeRequest): ImageDecodeOutcome {
        attemptLog += request.sourceRef to request.attempt

        if (request.targetWidth <= 0 || request.targetHeight <= 0) {
            return ImageDecodeOutcome.InvalidTarget(
                sourceRef = request.sourceRef,
                targetWidth = request.targetWidth,
                targetHeight = request.targetHeight,
                attempt = request.attempt,
                reason = "目标尺寸非正：${request.targetWidth}×${request.targetHeight}；不按源图尺寸兜底",
            )
        }

        return when {
            request.sourceRef.startsWith("ok:") -> {
                ImageDecodeOutcome.Decoded(
                    image = DecodedImage(
                        width = request.targetWidth,
                        height = request.targetHeight,
                        formatLabel = formats.firstOrNull() ?: "jpeg",
                        sampleApplied = request.sampleTier,
                        pixelCount = request.targetWidth.toLong() * request.targetHeight.toLong(),
                        hasAlpha = request.sourceRef.contains("alpha"),
                        payloadBytes = request.bytes,
                    ),
                    attempt = request.attempt,
                )
            }

            request.sourceRef.startsWith("corrupt:") -> ImageDecodeOutcome.Corrupt(
                sourceRef = request.sourceRef,
                attempt = request.attempt,
                reason = "字节头 / 体校验失败，无法解出图像尺寸；不猜默认位图",
            )

            request.sourceRef.startsWith("oversize:") -> ImageDecodeOutcome.TooLarge(
                sourceRef = request.sourceRef,
                sourceWidth = MAX_SIDE_PX,
                sourceHeight = MAX_SIDE_PX,
                pixelLimit = MAX_SIDE_PX.toLong() * MAX_SIDE_PX.toLong(),
                attempt = request.attempt,
                reason = "源边长 ${MAX_SIDE_PX}px 超上限；交上层降采样或拒载",
            )

            request.sourceRef.startsWith("unsupported:") -> ImageDecodeOutcome.UnsupportedFormat(
                sourceRef = request.sourceRef,
                formatLabel = "scripted-foreign",
                attempt = request.attempt,
                reason = "格式标签不在 ${formats.joinToString("/")} 表内；不兜底成默认格式",
            )

            else -> ImageDecodeOutcome.Corrupt(
                sourceRef = request.sourceRef,
                attempt = request.attempt,
                reason = "源引用未命中脚本口径（ok / corrupt / oversize / unsupported），按损坏收口",
            )
        }
    }

    /** 解码尝试留痕快照：`(源引用, 尝试序号)` 按发生序；只读。 */
    fun attemptLog(): List<Pair<String, Int>> = attemptLog.toList()

    companion object {
        /** 超大图边长上限（px）：规格未给像素上限，按封面 / 配图体量兜底；超过即判超大。 */
        const val MAX_SIDE_PX: Int = 100_000
    }
}
