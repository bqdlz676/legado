package io.legado.app.ui.book.read.ink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Choreographer
import android.view.View
import androidx.compose.ui.graphics.toArgb
import io.legado.app.ui.book.read.vertical.CharCell
import io.legado.app.ui.book.read.vertical.VerticalPage
import io.legado.app.ui.book.read.vertical.VerticalTokens
import io.legado.app.utils.dpToPx
import io.legado.app.utils.spToPx
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * 竖排正文自绘 View（U5-A 渲染层，规格切片-09 §3.1~3.3）。
 *
 * 只吃分页引擎产出的 [VerticalPage]：逐字按 [CharCell] 的 x / y / 宽高绘制，
 * 列从右到左、列内字从上到下；拉丁字母 / 数字 / 年份 90° 侧排。
 * 本 View 不做测量与分页——几何全部来自引擎，渲染层只负责把字画到字位上。
 *
 * 纸面质感（§3.2）：宣纸底 #F7F1E6 + 2px 级噪点颗粒；左上 2800K 烛光暖光渐变，
 * 右下略暗；章节氛围粒子极缓漂移 + 明灭（固定种子可复现，低端机减半并静止）。
 * 切片-03 约束：用户静置 [InkTokens.PARTICLE_IDLE_PAUSE_MS] 后粒子自动暂停，不白烧 GPU。
 * 点字墨爆（§4 交互铁律）：独立 100ms 字面冲击环 + 飞散墨点，不挂气泡入场动画。
 * 翻页（§3.3）：右下角掀起纸角，真 spring 物理（刚度 / 阻尼比见 [InkTokens]），
 * 整定 400ms 量级；背面墨色透印 alpha 15%，翻角带物理阴影。
 *
 * 帧预算守卫：连续若干帧超预算即按 [OpenBudget] 阶梯逐级剥装饰（粒子点云 → 颗粒 → 烛光 → 纯文字），
 * 判定单源在本 View 采样耗时、交 [OpenBudget.decide] 出档，Compose 叠层只读镜像；
 * 兜底：空页 / 空文本只画宣纸底与光影，不崩、不空白态报错。
 */
class VerticalPageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    /** 当前要画的页；null 表示尚未排版（只画纸面）。 */
    var page: VerticalPage? = null
        private set

    /** 尺寸变化回调：宿主据此重排分页引擎（宽高 px）。 */
    var onSizeChanged: ((widthPx: Int, heightPx: Int) -> Unit)? = null

    /** 翻页动画结束回调：宿主据此复位动画中屏蔽位。 */
    var onTurnAnimEnd: (() -> Unit)? = null

    /** 正文宋体；null 时取 [InkFonts] 注入值，再兜底系统 serif。U9 字体系统收口注入。 */
    var typeface: Typeface? = null
        set(value) {
            field = value
            textPaint.typeface = effectiveTypeface
            invalidate()
        }

    private val effectiveTypeface: Typeface
        get() = typeface ?: InkFonts.viewTypeface

    /** 正文字号 px；标题字号 px；标题判定由 [InkSpec.isTitleCellSize] 按二者中点阈值完成。 */
    private val bodySizePx: Float by lazy { VerticalTokens.BODY_SP.spToPx() }
    private val titleSizePx: Float by lazy {
        (VerticalTokens.BODY_SP + VerticalTokens.TITLE_SIZE_OFFSET_SP).spToPx()
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = effectiveTypeface
        color = InkTokens.TEXT_PRIMARY.toArgb()
    }

    /**
     * 纸面底色（ARGB）。由主题决定：`ReaderTheme.backgroundArgb` 经 `InkReaderBook` 写入，
     * 缺省仍是既有宣纸底 —— 不写就与改前完全一致。
     */
    var paperArgb: Int = InkTokens.BG_PAGE.toArgb()
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 正文墨色（ARGB）。暗色 / 纯黑主题要换亮墨，否则黑底黑字。 */
    var inkArgb: Int = InkTokens.TEXT_PRIMARY.toArgb()
        set(value) {
            if (field == value) return
            field = value
            textPaint.color = value
            invalidate()
        }

    /**
     * X63 应用 D20 底色预设：纸 / 墨一次写入；只换色板不重建引擎（排版几何与颜色无关）。
     * 次阶色 / 颗粒强度随预设落在渲染通道；强调朱砂功能色不被预设覆盖。
     */
    fun applyD20Preset(preset: D20ThemePreset) {
        paperArgb = preset.paper.toArgbInt()
        inkArgb = preset.ink.toArgbInt()
        invalidate()
    }

    private val noisePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    /** 翻角三角形路径复用：单 UI 线程绘制，reset 后重建，避免每次掀角新建 Path。 */
    private val peelPath = Path()
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val peelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val burstPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 噪点瓦片（48dp 见方，跨屏平铺），尺寸 / 密度变化时重建。 */
    private var noiseTile: Bitmap? = null
    private var noiseTileSizePx: Int = 0

    /** 瓦片平铺 shader；瓦片重建或回收后随之失效，避免 shader 持有已回收位图。 */
    private var noiseShader: BitmapShader? = null

    /** 单字直绘复用缓冲：避免逐字分配一个 String。 */
    private val singleChar = CharArray(1)

    /**
     * 渲染层字测量缓存：键含字号、字族实例对象与加粗状态，换字号 / 换字体 / 标题正文不串口径；超容量整表清空，防长章节无界增长。
     * 只缓存测量结果，advance / 基线口径与原逐次 measureText 完全一致。
     */
    private val advanceCache = HashMap<AdvanceKey, Float>()
    private val metricsCache = HashMap<MetricsKey, Paint.FontMetrics>()

    /** 氛围粒子（归一化坐标 + 漂移速度比 + 明灭相位），种子固定。 */
    private var particles: List<Particle> = emptyList()

    /** 粒子半径 px 缓存：dpToPx 只在尺寸回填时算一次，避免每帧重复换算。 */
    private var minRadiusPx: Float = 0f
    private var maxRadiusPx: Float = 0f

    /** 粒子表是否含运动分量；重建时算出，避免每帧 O(n) 遍历 any。 */
    private var particlesHaveMotion: Boolean = false

    /** 墨爆 / 翻角 / 进度线几何 px 缓存：dpToPx 只在尺寸回填时算一次，避免每帧重复换算；未就位（极端首帧）才现算兜底。 */
    private var glowRadiusBasePx: Float = 0f
    private var ringRadiusBasePx: Float = 0f
    private var fleckMinPx: Float = 0f
    private var fleckMaxPx: Float = 0f
    private var progressLineWidthPx: Float = 0f
    private var peelStrokeWidthPx: Float = 0f

    /** 墨爆辉光两停色数组复用：每帧只覆写停色，不再新建 intArrayOf。 */
    private val burstGlowColors = IntArray(2)

    /** 章节氛围轮廓粒子层（§3.2）：按章节主题勾勒水墨轮廓；无主题数据时空层静默。 */
    private val atmosphereLayer = ChapterAtmosphereLayer(ATMOSPHERE_SEED)

    // ── 掀角 spring 翻页状态 ──────────────────────────────────────────

    private var peelSpring = PeelSpring(
        stiffness = InkTurnMotion.PEEL_SPEC.stiffness,
        dampingRatio = InkTurnMotion.PEEL_SPEC.dampingRatio,
    )
    private var peelProgress = 0f
    private var turnAnimating = false

    // ── 横排滑动翻页状态（R17：横排侧出口；竖排掀角走上方 peel 通道） ──

    /** 当前翻页形态；竖排掀角 / 横排滑动由控制器按排版方向分派。 */
    private var turnStyle: PageTurnStyle = PageTurnStyle.PeelCorner

    /** 滑动进度 0f..1f；弹簧积分与掀角共用同一 [peelSpring]。 */
    private var slideProgress = 0f

    /** 滑动方向符号：Next 当前页向左滑出为 -1，Prev 向右滑入为 +1。 */
    private var slideSign = 1f

    /** 本次翻页方向；辉光据此落左缘（Prev）/ 右缘（Next）。 */
    private var turnDirection: EdgeDirection = EdgeDirection.Next

    // ── 点字墨爆状态（独立 100ms，不挂气泡入场） ──────────────────────

    private var burstActive = false
    private var burstStartMs = 0L
    private var burstCenterX = 0f
    private var burstCenterY = 0f
    private var burstFlecks: List<Fleck> = emptyList()

    // ── 帧循环 / 帧预算守卫 / 静置暂停 ────────────────────────────────

    private val choreographer = Choreographer.getInstance()
    private var frameCallback: Choreographer.FrameCallback? = null
    private var lastFrameMs = 0L

    /**
     * 连续超预算帧数（OpenBudget 阶梯的防抖输入）：仅喂给 [OpenBudget.decide]，不单独产出降级标志。
     * 为什么留 streak 状态：单帧尖刺不该剥层（阶梯只升不降、误降回不来），连续 N 帧超预算才推进一档。
     */
    private var budgetStreak = 0

    /**
     * 首屏/稳态降级档位（[OpenBudget] 唯一决策源）：只升不降，且永不改翻页时长。
     * 合并口径：旧的 degraded 二元布尔已删，粒子 / 颗粒 / 烛光 / 氛围点云全部只按本档裁剪。
     */
    private var openStage = OpenBudget.Stage.Full

    /**
     * 首屏宽容预算剩余帧数。
     *
     * 两段帧预算口径：首帧（含紧随的暖机帧）要付类加载、着色器初始化、噪点瓦片 / 粒子表
     * 重建、字体暖机等一次性成本，单帧天然偏高；这几帧用 [OpenBudget.FIRST_SCREEN_BUDGET_MS]
     * （300ms）作宽容预算。暖机完成后的稳态帧才回到 [InkTokens.FRAME_BUDGET_MS]（16ms）。
     * 若首屏就按 16ms 判，类加载那一帧必超时，一进阅读就误降到底、且阶梯只升不降回不来。
     */
    private var firstScreenFramesLeft = FIRST_SCREEN_FRAMES

    /** 最近一次用户交互（点字 / 翻页）时间戳；静置超时后氛围粒子暂停。 */
    private var lastInteractionMs: Long = System.currentTimeMillis()

    private data class Particle(
        val xRatio: Float,
        val yRatio: Float,
        val radiusRatio: Float,
        val baseAlpha: Float,
        val vxRatioPerSec: Float,
        val vyRatioPerSec: Float,
        val phase: Float,
        val twinkleSpeed: Float,
    )

    private data class Fleck(
        val angle: Float,
        val distanceRatio: Float,
        val radiusRatio: Float,
        /** 暖金粉为 true，墨色点为 false；金粉随辉光一起淡出。 */
        val gold: Boolean,
    )

    /** 引擎翻页 / 重排后回填当前页并触发重绘。 */
    fun render(page: VerticalPage?) {
        this.page = page
        invalidate()
    }

    /**
     * 绑定章节标题 → 解析章节氛围主题（§3.2）。
     *
     * 无主题数据（标题为空 / 未收录）时解析为 null，氛围层清空点云、静默不显示；
     * 接口保留：后续主题档扩列只需改 [ChapterAtmosphereResolver]。
     */
    fun bindChapter(title: String?) {
        atmosphereLayer.bind(ChapterAtmosphereResolver.resolve(title))
        invalidate()
    }

    /**
     * 触发翻页；弹簧积分在帧回调里推进，整定后复位屏蔽位。
     *
     * @param direction 翻页方向；[style] 决定掀角还是滑动：竖排 [PageTurnStyle.PeelCorner]
     *   自右下掀起，横排 [PageTurnStyle.Slide] 整页横向滑出。形态由控制器按排版方向分派（R17），
     *   本 View 不读书类型、不自判方向。
     */
    fun startPageTurn(direction: EdgeDirection, style: PageTurnStyle = PageTurnStyle.PeelCorner) {
        notifyInteraction()
        // 弹簧档位按形态取：PeelCorner / Slide 各一档（阻尼 / 刚度见 InkTurnMotion），
        // 每次翻页重建积分器，初值进度 0、初速 0，与既有 reset 口径等价。
        val spec = InkTurnMotion.spec(style)
        peelSpring = PeelSpring(stiffness = spec.stiffness, dampingRatio = spec.dampingRatio)
        peelProgress = 0f
        slideProgress = 0f
        turnStyle = style
        turnDirection = direction
        slideSign = if (direction == EdgeDirection.Next) -1f else 1f
        turnAnimating = true
        ensureFrameLoop()
    }

    /** 点字墨爆：在字心 (cx, cy) 起独立 100ms 冲击，与气泡 250ms 入场互不挂接。 */
    fun burstAt(cx: Float, cy: Float) {
        notifyInteraction()
        burstCenterX = cx
        burstCenterY = cy
        burstStartMs = nowMillis()
        burstActive = true
        val rand = Random(BURST_SEED xor (cx.roundToInt() * 31L) xor (cy.roundToInt() * 17L))
        burstFlecks = List(InkTokens.BURST_FLECK_COUNT) {
            Fleck(
                angle = rand.nextFloat() * (2f * Math.PI.toFloat()),
                distanceRatio = 0.03f + rand.nextFloat() * 0.05f,
                radiusRatio = rand.nextFloat(),
                gold = rand.nextFloat() < InkTokens.BURST_GOLD_RATIO,
            )
        }
        ensureFrameLoop()
    }

    /** 翻页动画是否进行中（进行中屏蔽新气泡与边缘翻页，避免动画打架）。 */
    fun isTurnAnimating(): Boolean = turnAnimating

    /** 外部交互回调：刷新静置计时，氛围粒子恢复运动（滑动 / 点字 / 翻页都会经过）。 */
    fun notifyInteraction() {
        lastInteractionMs = nowMillis()
        ensureFrameLoop()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // 新阅读会话复位档位与 streak：上一会话卡顿不该把低档 / 连续超支计数带进本会话；
        // 首屏宽容帧计数一并重新给足，跨会话不继承上一段的「只升不降」。
        openStage = OpenBudget.Stage.Full
        budgetStreak = 0
        firstScreenFramesLeft = FIRST_SCREEN_FRAMES
        OpenBudgetStage.reset()
    }

    override fun onDetachedFromWindow() {
        // 摘窗摘除帧回调，避免 Choreographer 持有已脱离 View 造成泄漏；瓦片回收、shader 引用断开。
        frameCallback?.let { choreographer.removeFrameCallback(it) }
        frameCallback = null
        noiseTile?.recycle()
        noiseTile = null
        noiseShader = null
        noiseTileSizePx = 0
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            rebuildNoiseTile(w, h)
            // 半径 px 随尺寸回填重算；密度进程内不变，缓存后不再每帧走 dpToPx。
            minRadiusPx = InkTokens.PARTICLE_RADIUS_MIN_DP.value.dpToPx()
            maxRadiusPx = InkTokens.PARTICLE_RADIUS_MAX_DP.value.dpToPx()
            glowRadiusBasePx = InkTokens.BURST_GLOW_RADIUS_DP.value.dpToPx()
            ringRadiusBasePx = InkTokens.BURST_RING_RADIUS_DP.value.dpToPx()
            fleckMinPx = InkTokens.BURST_FLECK_MIN_DP.value.dpToPx()
            fleckMaxPx = InkTokens.BURST_FLECK_MAX_DP.value.dpToPx()
            progressLineWidthPx = InkTokens.PROGRESS_LINE_WIDTH.value.dpToPx()
            peelStrokeWidthPx = 2f.dpToPx()
            rebuildParticles()
            atmosphereLayer.onSizeChanged(w, h)
            onSizeChanged?.invoke(w, h)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val drawStart = System.nanoTime()
        super.onDraw(canvas)
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        // §3.2 纸面底：按主题走（缺省仍为宣纸底，与改前一致）
        canvas.drawColor(paperArgb)

        // 颗粒瓦片：只认档位 showGrain 单门禁（旧 degraded 布尔已并入阶梯，不再双判）；NoGrain 档及以后不铺噪点。
        if (OpenBudget.showGrain(openStage)) drawNoise(canvas, w, h)
        drawParticles(canvas, w, h)
        // §3.2 章节氛围轮廓粒子层：与墨爆粒子同属装饰点云，NoParticles 档及以后一并停绘，
        // 不再只靠「自身空层静默」兜底；无主题数据时层内 dots 为空，仍是第二道零绘制防线。
        if (OpenBudget.showParticles(openStage)) {
            val atmosphereNow = nowMillis()
            atmosphereLayer.draw(
                canvas = canvas,
                widthPx = w,
                heightPx = h,
                nowMs = atmosphereNow,
                motionActive = ambientMotionActive(atmosphereNow),
                paint = particlePaint,
            )
        }

        val current = page
        // 横排滑动：当前页整页随进度横向滑出；掀角形态不做整页平移，纸角掀起在下方 peel 层。
        val sliding = turnStyle == PageTurnStyle.Slide && turnAnimating
        canvas.save()
        if (sliding) {
            canvas.translate(slideOffsetPx(w.toFloat()), 0f)
        }
        if (current != null) {
            for (column in current.columns) {
                for (cell in column.cells) {
                    drawCell(canvas, cell)
                }
            }
            drawProgressLine(canvas, w, h, current.progress)
        }
        canvas.restore()

        drawBurst(canvas)
        if (turnStyle == PageTurnStyle.PeelCorner) {
            drawPeel(canvas, w, h)
        }

        // X56 页缘暖金辉光：强度随进度起落、方向换缘；静止（进度 0 / 整定复位）辉光恒 0。
        val activeProgress = if (turnStyle == PageTurnStyle.Slide) slideProgress else peelProgress
        InkTurnGlow.drawEdgeGlow(
            canvas = canvas,
            widthPx = w,
            heightPx = h,
            direction = turnDirection,
            progress = activeProgress,
            style = turnStyle,
            glowPaint = glowPaint,
        )

        noteFrameBudget(drawStart)
    }

    /** 横排滑动当前页横向位移（px）；Next 向左、Prev 向右。 */
    private fun slideOffsetPx(widthPx: Float): Float = slideProgress * slideSign * widthPx

    // ── §3.2 光影 / 颗粒 / 粒子 ──────────────────────────────────────

    private fun rebuildNoiseTile(w: Int, h: Int) {
        val tilePx = 48f.dpToPx().toInt().coerceAtMost(min(w, h) / 2)
        if (tilePx <= 0) return
        if (noiseTile != null && noiseTileSizePx == tilePx) return
        noiseTile?.recycle()
        noiseShader = null
        val tile = Bitmap.createBitmap(tilePx, tilePx, Bitmap.Config.ALPHA_8)
        val rand = Random(NOISE_SEED)
        val grid = InkTokens.NOISE_GRID_DP.dpToPx().toInt().coerceAtLeast(1)
        for (y in 0 until tilePx step grid) {
            for (x in 0 until tilePx step grid) {
                // 每格约三成概率落一颗 2px 见方颗粒，alpha 按噪点阈值抖动。
                if (rand.nextFloat() < 0.3f) {
                    val v = (rand.nextFloat() * 255 * InkTokens.NOISE_ALPHA / NOISE_ALPHA_MAX).roundToInt()
                    tile.setPixel(x, y, v)
                    if (x + 1 < tilePx) tile.setPixel(x + 1, y, v)
                }
            }
        }
        noiseTile = tile
        noiseTileSizePx = tilePx
    }

    private fun drawNoise(canvas: Canvas, w: Int, h: Int) {
        // 摘窗会回收瓦片，同实例重附着时 onSizeChanged 未必再回调；此处按当前尺寸懒重建，
        // 否则颗粒层会静默缺失直到下次 resize。
        if (noiseTile == null && w > 0 && h > 0) rebuildNoiseTile(w, h)
        val tile = noiseTile ?: return
        // REPEAT 平铺相位自原点起，与原逐格循环一致；一次整屏 drawRect 合批，不再逐格 drawBitmap。
        val shader = noiseShader ?: BitmapShader(
            tile,
            Shader.TileMode.REPEAT,
            Shader.TileMode.REPEAT,
        ).also { noiseShader = it }
        noisePaint.color = inkArgb
        noisePaint.colorFilter = null
        noisePaint.shader = shader
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), noisePaint)
        noisePaint.shader = null
    }

    private fun rebuildParticles() {
        // 硬件低端才减半；预算驱动的粒子削减归阶梯 NoParticles 整层停绘（见 drawParticles），
        // 旧 degraded 标志不再参与颗数判定，避免「硬件启发式」与「帧耗时」两个信号混在一个布尔里。
        val lowSpec = InkSpec.isLowSpec()
        val count = InkSpec.particleCount(
            full = InkTokens.PARTICLE_COUNT,
            low = InkTokens.PARTICLE_COUNT_LOW_SPEC,
            lowSpec = lowSpec,
        )
        val rand = Random(PARTICLE_SEED)
        particles = List(count) {
            val drift = if (lowSpec) 0f else InkTokens.PARTICLE_DRIFT_RATIO_PER_SEC
            Particle(
                xRatio = rand.nextFloat(),
                yRatio = rand.nextFloat(),
                radiusRatio = rand.nextFloat(),
                baseAlpha = InkTokens.PARTICLE_ALPHA * (0.5f + rand.nextFloat() * 0.5f),
                vxRatioPerSec = (rand.nextFloat() - 0.5f) * drift,
                vyRatioPerSec = (rand.nextFloat() - 0.5f) * drift,
                phase = rand.nextFloat() * (2f * Math.PI.toFloat()),
                twinkleSpeed = 0.6f + rand.nextFloat() * 0.8f,
            )
        }
        // 运动分量在重建时算一次：帧循环与绘制不再每帧 O(n) 遍历 any。
        particlesHaveMotion = particles.any { it.vxRatioPerSec != 0f || it.vyRatioPerSec != 0f }
    }

    private fun drawParticles(canvas: Canvas, w: Int, h: Int) {
        // NoParticles 档及以后粒子整层不画：运动门禁在 ambientMotionActive，这里是绘制层早退，
        // 避免静止粒子点仍铺在纸上（只关运动、不关点，等于最贵的一层没剥掉）。
        if (!OpenBudget.showParticles(openStage)) return
        if (particles.isEmpty()) return
        // 半径 px 走 onSizeChanged 回填的缓存；缓存未就位（极端首帧）才现算兜底。
        val minRadius = if (minRadiusPx > 0f) minRadiusPx else InkTokens.PARTICLE_RADIUS_MIN_DP.value.dpToPx()
        val maxRadius = if (maxRadiusPx > 0f) maxRadiusPx else InkTokens.PARTICLE_RADIUS_MAX_DP.value.dpToPx()
        particlePaint.color = inkArgb
        val now = nowMillis()
        val motionActive = ambientMotionActive(now)
        // 时间差整轮算一次，避免每个粒子重复 elapsedSec 换算。
        val sec = elapsedSec(now)
        for (p in particles) {
            val xRatio = if (motionActive) wrap01(p.xRatio + p.vxRatioPerSec * sec) else p.xRatio
            val yRatio = if (motionActive) wrap01(p.yRatio + p.vyRatioPerSec * sec) else p.yRatio
            val twinkle = if (motionActive) {
                val cycle = (now % InkTokens.PARTICLE_TWINKLE_PERIOD_MS) /
                    InkTokens.PARTICLE_TWINKLE_PERIOD_MS.toFloat()
                0.55f + 0.45f * sin(2f * Math.PI.toFloat() * cycle * p.twinkleSpeed + p.phase)
            } else 1f
            val radius = minRadius + (maxRadius - minRadius) * p.radiusRatio
            particlePaint.alpha = (p.baseAlpha * twinkle * 255).roundToInt().coerceIn(0, 255)
            canvas.drawCircle(xRatio * w, yRatio * h, radius, particlePaint)
        }
        particlePaint.alpha = 255
    }

    // ── 点字墨爆（独立 100ms） ────────────────────────────────────────

    private fun drawBurst(canvas: Canvas) {
        if (!burstActive) return
        val t = ((nowMillis() - burstStartMs).toFloat() / InkTokens.BURST_DURATION_MS)
            .coerceIn(0f, 1f)
        if (t >= 1f) {
            burstActive = false
            return
        }
        val ease = 1f - (1f - t) * (1f - t)
        val fade = 1f - t

        // 暖金辉光：字心径向金晕，随扩散半径与透明度一起淡出；独立于墨色冲击环。
        // 辉光半径 / 峰值透明度收口 InkTokens，不取裸色。
        // shader 不做档位缓存：半径随 ease、透明度随 fade 连续变化，量化档位会改动平滑淡出的像素结果；
        // 像素等价前提下只复用停色数组，shader 仍按帧重建。
        val glowRadius = (if (glowRadiusBasePx > 0f) glowRadiusBasePx else InkTokens.BURST_GLOW_RADIUS_DP.value.dpToPx()) * ease
        val glowAlpha = (InkTokens.BURST_GLOW_ALPHA * fade).coerceIn(0f, 1f)
        if (glowRadius > 0f) {
            burstGlowColors[0] = InkTokens.BRAND_GOLD.copy(alpha = glowAlpha).toArgb()
            burstGlowColors[1] = InkTokens.BRAND_GOLD.copy(alpha = 0f).toArgb()
            glowPaint.shader = RadialGradient(
                burstCenterX, burstCenterY, glowRadius,
                burstGlowColors,
                null,
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(burstCenterX, burstCenterY, glowRadius, glowPaint)
            glowPaint.shader = null
        }

        val ringRadius = (if (ringRadiusBasePx > 0f) ringRadiusBasePx else InkTokens.BURST_RING_RADIUS_DP.value.dpToPx()) * ease
        burstPaint.color = inkArgb
        burstPaint.alpha = ((fade) * 0.18f * 255).roundToInt().coerceIn(0, 255)
        canvas.drawCircle(burstCenterX, burstCenterY, ringRadius, burstPaint)

        val minSide = min(width, height).toFloat()
        val minFleck = if (fleckMinPx > 0f) fleckMinPx else InkTokens.BURST_FLECK_MIN_DP.value.dpToPx()
        val maxFleck = if (fleckMaxPx > 0f) fleckMaxPx else InkTokens.BURST_FLECK_MAX_DP.value.dpToPx()
        val goldArgb = InkTokens.BRAND_GOLD.toArgb()
        for (fleck in burstFlecks) {
            val dist = fleck.distanceRatio * minSide * ease
            val fx = burstCenterX + cos(fleck.angle) * dist
            val fy = burstCenterY + sin(fleck.angle) * dist
            val radius = minFleck + (maxFleck - minFleck) * fleck.radiusRatio
            burstPaint.color = if (fleck.gold) goldArgb else inkArgb
            burstPaint.alpha = ((fade) * 0.22f * 255).roundToInt().coerceIn(0, 255)
            canvas.drawCircle(fx, fy, radius, burstPaint)
        }
        burstPaint.alpha = 255
    }

    // ── §3.1 右缘进度线 ──────────────────────────────────────────────

    private fun drawProgressLine(canvas: Canvas, w: Int, h: Int, progress: Float) {
        val lineWidth = if (progressLineWidthPx > 0f) progressLineWidthPx else InkTokens.PROGRESS_LINE_WIDTH.value.dpToPx()
        val x = w - lineWidth / 2f
        val clamped = progress.coerceIn(0f, 1f)
        // 未读：云灰（textTertiary）通底
        linePaint.color = InkTokens.TEXT_TERTIARY.toArgb()
        canvas.drawLine(x, 0f, x, h.toFloat(), linePaint)
        // 已读：朱砂，自顶向下覆盖
        if (clamped > 0f) {
            linePaint.color = InkTokens.TEXT_ACCENT.toArgb()
            canvas.drawLine(x, 0f, x, h * clamped, linePaint)
        }
    }

    // ── §3.3 掀角 spring 翻页 ────────────────────────────────────────

    /** 主题墨色叠指定 alpha 的 ARGB 直算：避开 Compose Color 包装分配；alpha 四舍五入对齐 Compose toArgb 的 (a*255+0.5) 口径，避免 1/255 偏差。 */
    private fun inkArgbWithAlpha(alphaToken: Float): Int =
        (inkArgb and 0xFFFFFF) or ((alphaToken.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255) shl 24)

    private fun drawPeel(canvas: Canvas, w: Int, h: Int) {
        val progress = peelProgress.coerceIn(0f, 1f)
        if (progress <= 0f) return
        val corner = w * InkTokens.PEEL_CORNER_FRACTION
        // 折起量：角点沿对角线缩回；背面透印 15% 墨色（§3.3）。
        val peel = corner * progress
        peelPath.reset()
        peelPath.moveTo(w.toFloat(), h.toFloat())
        peelPath.lineTo(w - peel, h.toFloat())
        peelPath.lineTo(w.toFloat(), h - peel)
        peelPath.close()
        // 透印墨色跟随主题墨色：暗色主题下若仍用深墨，翻角会在深底上看不见。
        peelPaint.color = inkArgbWithAlpha(InkTokens.BACK_TRANSMISSION_ALPHA)
        canvas.drawPath(peelPath, peelPaint)

        // 翻角物理阴影：掀起的纸角在静止纸面上投下柔影，沿折痕由深到浅两层叠画；
        // 宽层淡、窄层深，模拟软边投影，随掀角幅度增强。
        shadowPaint.style = Paint.Style.FILL
        shadowPaint.color = inkArgbWithAlpha(InkTokens.PEEL_SHADOW_ALPHA * 0.6f * progress)
        canvas.drawPath(peelPath, shadowPaint)

        // 折痕发丝线：标出纸角折起的棱边。
        shadowPaint.style = Paint.Style.STROKE
        shadowPaint.strokeWidth = if (peelStrokeWidthPx > 0f) peelStrokeWidthPx else 2f.dpToPx()
        shadowPaint.color = inkArgbWithAlpha(InkTokens.PEEL_SHADOW_ALPHA * progress)
        canvas.drawLine(
            w - peel, h.toFloat(),
            w.toFloat(), h - peel,
            shadowPaint,
        )
    }

    private fun drawCell(canvas: Canvas, cell: CharCell) {
        // 字身方框边长即字号；标题列字号更大（正文 18sp / 标题 20sp），按尺寸阈值识别后上加粗宋体。
        val isTitle = InkSpec.isTitleCellSize(cell.height, bodySizePx, titleSizePx)
        // 标题走 SemiBold 宋体；数字 / 年份走等宽数字角色；其余正文走正文宋体。
        val cellTypeface = when {
            isTitle -> InkFonts.viewTypefaceBold
            cell.char.isDigit() -> InkFonts.viewNumberTypeface
            else -> InkFonts.viewTypeface
        }
        textPaint.typeface = cellTypeface
        textPaint.isFakeBoldText = isTitle
        val sizePx = cell.height.coerceAtLeast(1f)
        textPaint.textSize = sizePx

        val cx = cell.x + cell.width / 2f
        val cy = cell.y + cell.height / 2f
        singleChar[0] = cell.char

        if (isInlineScript(cell.char)) {
            // 拉丁 / 数字 / 年份：绕字心 90° 侧排。
            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(90f)
            drawCentered(canvas, 0f, 0f, sizePx, cellTypeface, isTitle)
            canvas.restore()
        } else {
            drawCentered(canvas, cx, cy, sizePx, cellTypeface, isTitle)
        }
    }

    private fun drawCentered(canvas: Canvas, cx: Float, cy: Float, sizePx: Float, cellTypeface: Typeface?, fakeBold: Boolean) {
        val fm = metricsFor(sizePx, cellTypeface, fakeBold)
        val advance = advanceFor(singleChar[0], sizePx, cellTypeface, fakeBold)
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(singleChar, 0, 1, cx - advance / 2f, baseline, textPaint)
    }

    /** 取当前字号 / 字族 / 加粗状态对应的字度量；命中缓存不再新建 fontMetrics 对象。 */
    private fun metricsFor(sizePx: Float, cellTypeface: Typeface?, fakeBold: Boolean): Paint.FontMetrics {
        val key = MetricsKey(sizePx, cellTypeface, fakeBold)
        metricsCache[key]?.let { return it }
        // 测量前把加粗口径对齐绘制处，避免标题 / 正文交替测量串口径；测量后在 finally 复位原状态，
        // 不再依赖绘制入口每格先复位，防止脱离 drawCell 的新测量调用点残留加粗状态。
        val prevBold = textPaint.isFakeBoldText
        textPaint.isFakeBoldText = fakeBold
        val fm = try {
            textPaint.fontMetrics
        } finally {
            textPaint.isFakeBoldText = prevBold
        }
        if (metricsCache.size >= MEASURE_CACHE_CAPACITY) metricsCache.clear()
        metricsCache[key] = fm
        return fm
    }

    /** 取单字 advance；命中缓存不再跑 measureText。口径与逐次 measureText 一致。 */
    private fun advanceFor(ch: Char, sizePx: Float, cellTypeface: Typeface?, fakeBold: Boolean): Float {
        val key = AdvanceKey(sizePx, cellTypeface, ch.code, fakeBold)
        advanceCache[key]?.let { return it }
        val prevBold = textPaint.isFakeBoldText
        textPaint.isFakeBoldText = fakeBold
        val advance = try {
            textPaint.measureText(singleChar, 0, 1)
        } finally {
            textPaint.isFakeBoldText = prevBold
        }
        if (advanceCache.size >= MEASURE_CACHE_CAPACITY) advanceCache.clear()
        advanceCache[key] = advance
        return advance
    }

    /** 与引擎分类口径一致：拉丁字母 / 数字走侧排；CJK、标点、空白保持竖排正字。 */
    private fun isInlineScript(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9'

    // ── 帧循环 / 预算守卫 / 静置暂停内部 ──────────────────────────────

    private fun ensureFrameLoop() {
        if (frameCallback != null) return
        lastFrameMs = nowMillis()
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val now = nowMillis()
                val dtSec = ((now - lastFrameMs).coerceAtLeast(1L)) / 1000f
                lastFrameMs = now

                var keepAlive = false

                // 翻页弹簧推进：掀角 / 滑动共用同一弹簧积分，按形态写各自进度位。
                if (turnAnimating) {
                    val progress = peelSpring.update(dtSec)
                    if (turnStyle == PageTurnStyle.Slide) {
                        slideProgress = progress
                    } else {
                        peelProgress = progress
                    }
                    if (peelSpring.settled) {
                        turnAnimating = false
                        peelProgress = 0f
                        slideProgress = 0f
                        onTurnAnimEnd?.invoke()
                    } else {
                        keepAlive = true
                    }
                }

                // 墨爆到期由 drawBurst 自行收口；未到期保持帧循环
                if (burstActive) keepAlive = true

                // 氛围粒子运动档：持续帧循环；静置 / 静止档不挂循环
                if (ambientMotionActive(now)) keepAlive = true

                invalidate()
                if (keepAlive) {
                    frameCallback = this
                    choreographer.postFrameCallback(this)
                } else {
                    frameCallback = null
                }
            }
        }
        frameCallback = callback
        choreographer.postFrameCallback(callback)
    }

    /**
     * 氛围粒子是否需要运动帧：非低端、档位仍允许粒子、且距上次交互未超过静置暂停时长。
     * 超时后粒子停在当前位置，不再漂移 / 明灭，避免读古书盯页五分钟白烧 GPU。
     * 预算降级只认档位门禁（showParticles），旧 degraded 布尔已删，不在此另判。
     */
    private fun ambientMotionActive(nowMs: Long): Boolean =
        !InkSpec.isLowSpec() && OpenBudget.showParticles(openStage) &&
            nowMs - lastInteractionMs <= InkTokens.PARTICLE_IDLE_PAUSE_MS &&
            particlesHaveMotion

    private fun noteFrameBudget(drawStartNanos: Long) {
        val elapsedMs = (System.nanoTime() - drawStartNanos) / 1_000_000.0
        // 两段帧预算：首屏暖机帧用 300ms 宽容预算，稳态帧才用 16ms 单帧预算（理由见字段注释）。
        val budgetMs = if (firstScreenFramesLeft > 0) {
            firstScreenFramesLeft--
            OpenBudget.FIRST_SCREEN_BUDGET_MS
        } else {
            InkTokens.FRAME_BUDGET_MS
        }
        // 唯一降级源：streak 防抖 + 阶梯剥层（Full→无粒子→无颗粒→无烛光→纯文字），只升不降。
        // 暖机帧按宽容预算计 streak：类加载 / 着色器首编等一次性成本不该被记成连续卡顿。
        val prevStage = openStage
        val decision = OpenBudget.decide(
            stage = openStage,
            streak = budgetStreak,
            elapsedMs = elapsedMs,
            budgetMs = budgetMs,
            threshold = InkTokens.OVER_BUDGET_STREAK,
        )
        openStage = decision.stage
        budgetStreak = decision.streak
        // 档位镜像回写给 Compose 叠层（颗粒 / 烛光层）；判定单源仍在本 View，holder 只做单向通道。
        OpenBudgetStage.current = openStage
        // 档位确实推进才重建粒子表：预算降级后粒子整层由 drawParticles 早退，重建仅清旧点表；
        // 旧 degraded 标志触发的 rebuildParticles 收口到此，不再有第二套降级触发路径。
        if (decision.stage != prevStage) {
            rebuildParticles()
            invalidate()
        }
    }

    private fun elapsedSec(nowMs: Long): Float = (nowMs - PARTICLE_EPOCH) / 1000f

    private fun nowMillis(): Long = System.currentTimeMillis()

    private fun wrap01(v: Float): Float = ((v % 1f) + 1f) % 1f

    private data class AdvanceKey(val sizePx: Float, val typeface: Typeface?, val codePoint: Int, val fakeBold: Boolean)

    private data class MetricsKey(val sizePx: Float, val typeface: Typeface?, val fakeBold: Boolean)

    private companion object {
        const val NOISE_SEED = 20261123L
        const val PARTICLE_SEED = 77440101L
        const val BURST_SEED = 51502027L
        const val ATMOSPHERE_SEED = 90210317L
        const val NOISE_ALPHA_MAX = 255f
        const val PARTICLE_EPOCH = 0L

        /** 首屏宽容预算帧数：前几帧暖机期用 FIRST_SCREEN_BUDGET_MS，之后回到稳态帧预算。 */
        const val FIRST_SCREEN_FRAMES = 3

        /** 字测量缓存上限；超出整表清空，防长章节无界增长。 */
        const val MEASURE_CACHE_CAPACITY = 4096
    }
}
