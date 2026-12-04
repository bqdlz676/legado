package io.legado.app.core.render

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import io.legado.app.core.render.MetalSheenProfileContract.MetalKind
import io.legado.app.core.render.MetalSheenProfileContract.Vec3D
import kotlin.math.pow

/**
 * 铜镜鎏金表面反光口径契约（功能侧冻结项，规则收口在 core，纯 JVM 无绘制）。
 *
 * 本契约只做「金属表面反光参数求解」：输入入射光方向、视角倾角、表面粗糙度、锈斑比例、
 * 材质预设与拉丝丝纹方向，输出每个采样点的反光强度、菲涅尔边缘增亮、金属基色与环境色
 * 混合比例、高光椭圆长短轴比与方向、反射向量对齐度与高光归一化位置；Compose / Canvas
 * 着色、高光贴图、法线贴图与实际帧采集归视觉层另单，core 零 `android.*` /
 * `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔与 W89 烫金压印分工〕[FoilEmbossProfileContract]（W89 烫金压印）管金箔材质与压印
 * 明暗分界：凸起 / 凹陷左右亮暗、明暗分界位置、扫光通过时的时间序列采样；本件不算压印
 * 左右明暗、不算扫光时序包络，只在给定一块已成型金属面上推演各向异性高光、菲涅尔边缘
 * 增亮、基色 / 环境混合与锈斑高光衰减。压痕哪边明哪边暗归 W89，表面怎么反光归本件。
 *
 * 〔与 W137 磨砂模糊分工〕[FrostedBlurSpecContract]（W137 磨砂模糊）管毛玻璃的降采样
 * 倍率、核形取舍、tap 权重表与叠层不透明度衰减；本件不产模糊核、不排 tap 表，只给金属
 * 反光本身的几何与强度参数。背景被糊到什么程度归 W137，金属面怎么亮归本件。
 *
 * 〔边界口径·冻结〕非有限输入（NaN / ±Infinity）、光源方向为零向量落
 * [MetalSheenOutcome.InsufficientData]；视角越界、粗糙度越界、材质未知、锈斑比例越界落
 * [MetalSheenOutcome.Degraded]，带可读理由，不猜默认值、不就近截断、不抛运行时异常；
 * 锈斑比例达到氧化阈值落 [MetalSheenOutcome.Patina]，仍回传可算的采样点并标注锈斑；
 * 有效粗糙度高到镜面被漫反射抹平落 [MetalSheenOutcome.Degraded]，基础参数仍随快照回传。
 * 本函数纯：不读时钟、不读平台状态、不持有可变池、不分配绘制对象；同输入两次求解逐项相等。
 */
interface MetalSheenProfileContract {

    /**
     * 金属材质预设三档：铜绿 / 铁锈 / 鎏金。三档的基色增益、菲涅尔基线、镜面峰值与各向异性
     * 强度分表取值，不共用一套反光系数；合并成单一「金属」会把鎏金的强镜面错判成铁锈的哑光。
     */
    enum class MetalKind {
        /** 铜绿：青铜氧化后的青绿表层，镜面弱、各向异性低，基色偏青绿。 */
        VERDIGRIS,

        /** 铁锈：铁面锈蚀，表面最哑，镜面峰值最低，基色偏赭褐。 */
        IRON_RUST,

        /** 鎏金：铜胎鎏金的暖金表层，镜面强、高光聚、各向异性沿丝纹拉长最明显。 */
        GILDED_GOLD,
    }

    /**
     * 三维方向向量（纯数据，不绑定平台 Vector 类型）。
     *
     * @param x 横向分量；x < 0 指向左侧，x > 0 指向右侧
     * @param y 纵向分量；y < 0 指向上方，y > 0 指向下方
     * @param z 纵深分量；z > 0 指向观察者一侧，z < 0 指向背面
     */
    data class Vec3D(val x: Double, val y: Double, val z: Double) {

        /** 点积：两向量夹角余弦的计算基础，供反射对齐度取用。 */
        fun dot(other: Vec3D): Double = x * other.x + y * other.y + z * other.z

        /** 向量模长；零向量判定与归一化都以它为准。 */
        fun length(): Double = sqrt(x * x + y * y + z * z)

        /** 归一化到单位向量；调用方须先保证模长非零，零向量在入口闸已拦截。 */
        fun normalized(): Vec3D {
            val len = length()
            return Vec3D(x / len, y / len, z / len)
        }
    }

    /**
     * 金属基色三通道增益（不可变纯数据；通道增益为乘数口径，供接线层与基色相乘）。
     *
     * @param red 红通道增益；闭区间 [0, 1]
     * @param green 绿通道增益；闭区间 [0, 1]
     * @param blue 蓝通道增益；闭区间 [0, 1]
     */
    data class MetalTint(val red: Double, val green: Double, val blue: Double)

    /**
     * 单点金属反光采样快照（不可变；上层渲染层逐点读取，拿不到内核可变状态）。
     *
     * @param reflectance 反光强度，闭区间 [0, 1]；0 表示无镜面反射，1 表示满反射
     * @param alignment 反射向量与光源方向的对齐度余弦，闭区间 [0, 1]；越接近 1 高光越正
     * @param alignmentAngleRad 反射向量与光源方向夹角（弧度）；0 为正对反射，π/2 为失配
     * @param fresnel 菲涅尔边缘增亮系数，闭区间 [0, 1]；视线越斜（贴近掠射）数值越高
     * @param ambientMix 金属基色与环境色混合比例，闭区间 [0, 1]；0 为纯金属基色，
     *   1 为完全被环境色覆盖，越糙混入环境越多
     * @param effectiveRoughness 氧化锈斑抬升后的有效粗糙度，闭区间 [0, 1]；0 为镜面，1 为哑面
     * @param axisRatio 高光椭圆长短轴比（长轴 / 短轴）；1.0 为正圆，大于 1 沿丝纹方向拉长
     * @param grainAngleRad 高光椭圆长轴方向角（弧度）；与拉丝丝纹方向一致
     * @param highlightX 高光中心归一化横向位置，闭区间 [0, 1]；0.5 为水平居中
     * @param highlightY 高光中心归一化纵向位置，闭区间 [0, 1]；0.5 为垂直居中
     * @param tint 该材质预设的基色三通道增益
     * @param nominalRoughness 入口传入的名义粗糙度（未含锈斑抬升），留痕供上层对照
     * @param rustRatio 入口传入的锈斑比例，闭区间 [0, 1]；0 为全新金属面
     */
    data class SheenSample(
        val reflectance: Double,
        val alignment: Double,
        val alignmentAngleRad: Double,
        val fresnel: Double,
        val ambientMix: Double,
        val effectiveRoughness: Double,
        val axisRatio: Double,
        val grainAngleRad: Double,
        val highlightX: Double,
        val highlightY: Double,
        val tint: MetalTint,
        val nominalRoughness: Double,
        val rustRatio: Double,
    )

    /**
     * 材质镜面基调快照（不可变；与逐点采样分开，基调随材质预设定，采样随几何推演定）。
     *
     * @param kind 材质预设档位
     * @param basePeak 该材质镜面基准峰值，闭区间 [0, 1]；粗糙度 0、正面视角时的基调
     * @param anisotropy 拉丝各向异性强度，闭区间 [0, 1]；越高高光椭圆沿丝纹拉得越长
     * @param fresnelBase 菲涅尔基线 F0：正视角下的基础边缘反射占比
     */
    data class MetalGloss(
        val kind: MetalKind,
        val basePeak: Double,
        val anisotropy: Double,
        val fresnelBase: Double,
        val tint: MetalTint,
    )

    /**
     * 金属反光求解封闭结果四态，禁 null 兜底；每个边界态都带可读理由。
     * [Sheened] 求解成功：净金属面；[Patina] 氧化锈斑态：粗糙度抬升、高光衰减；
     * [Degraded] 规格外输入 / 镜面被抹平；[InsufficientData] 非有限值或方向信息量不足。
     */
    sealed interface MetalSheenOutcome {

        /**
         * 求解成功：净金属面参数落在可达区间，[sample] 为逐点反光快照，[gloss] 为材质基调。
         *
         * @param sample 单点反光采样快照
         * @param gloss 材质镜面基调（峰值 / 各向异性 / 菲涅尔基线）
         */
        data class Sheened(
            val sample: SheenSample,
            val gloss: MetalGloss,
        ) : MetalSheenOutcome

        /**
         * 氧化锈斑态：锈斑比例达到氧化阈值，锈斑处粗糙度抬升、镜面高光被衰减；仍回传可算的
         * [sample]，[rust] 为锈斑比例，[reason] 留痕抬升与衰减口径。上层不得把本态解释为
         * 金属面不可用，锈斑区域之外仍按镜面口径取值。
         *
         * @param sample 氧化后的反光采样快照（有效粗糙度已含锈斑抬升）
         * @param rust 锈斑比例，闭区间 [0, 1]
         * @param reason 氧化原因与粗糙度抬升 / 高光衰减口径
         */
        data class Patina(
            val sample: SheenSample,
            val rust: Double,
            val reason: String,
        ) : MetalSheenOutcome

        /**
         * 不可受理 / 降级态：视角越界、粗糙度越界、材质未知、锈斑比例越界，或有效粗糙度高到
         * 镜面被漫反射抹平；[sample] 在物理抹平情形下回传基础参数，规格外拒绝情形为 null，
         * [reason] 带数值与处置方向，不猜默认参数、不就近截断到端点。
         */
        data class Degraded(
            val sample: SheenSample?,
            val reason: String,
        ) : MetalSheenOutcome

        /**
         * 数据不足：输入含 NaN / ±Infinity，或光源方向为零向量无有效入射方向；[reason] 说明
         * 缺哪一项，core 不抛运行时异常、不按默认方向兜底。
         */
        data class InsufficientData(val reason: String) : MetalSheenOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 视角倾角下限（弧度）：−60°；超出即侧到镜面几何不可按平面推演，落 Degraded。 */
        const val MIN_VIEW_TILT_RAD: Double = -PI / 3.0

        /** 视角倾角上限（弧度）：+60°；与下限对称，越界不就近夹取到 ±60°。 */
        const val MAX_VIEW_TILT_RAD: Double = PI / 3.0

        /** 粗糙度下限：0.0 为镜面；低于 0 属物理无意义，落 Degraded。 */
        const val MIN_ROUGHNESS: Double = 0.0

        /** 粗糙度上限：1.0 为哑面；高于 1 超出材质模型口径，落 Degraded。 */
        const val MAX_ROUGHNESS: Double = 1.0

        /** 锈斑比例下限：0.0 为全新金属面；负值无物理意义，落 Degraded。 */
        const val MIN_RUST_RATIO: Double = 0.0

        /** 锈斑比例上限：1.0 为整面锈蚀；高于 1 超出比例口径，落 Degraded。 */
        const val MAX_RUST_RATIO: Double = 1.0

        /** 氧化锈斑阈值：锈斑比例 ≥ 此值落 [MetalSheenOutcome.Patina]，粗糙度抬升、高光衰减。 */
        const val PATINA_RUST_MIN: Double = 0.25

        /** 镜面抹平粗糙度阈值：有效粗糙度 ≥ 此值，镜面聚光被漫反射抹平，落 Degraded。 */
        const val DEGRADE_ROUGHNESS: Double = 0.85

        /** 锈斑粗糙度抬升系数：锈斑比例每占满 1 份，有效粗糙度抬升的量；锈斑处表面更哑。 */
        const val RUST_ROUGHNESS_LIFT: Double = 0.45

        /** 锈斑高光衰减系数：锈斑比例每占满 1 份，镜面峰值被扣减的比例；锈斑不聚亮斑。 */
        const val RUST_SPECULAR_LOSS: Double = 0.50

        /** 粗糙度镜面损失：名义粗糙度每升高 1，镜面峰值被扣减的比例；哑面不聚镜面亮斑。 */
        const val ROUGHNESS_MIRROR_LOSS: Double = 0.55

        /** 高光扩散各向异性增益：各向异性强度 × (1 − 有效粗糙度) × 本系数，叠到轴比基线 1.0 上。 */
        const val ANISO_GAIN: Double = 1.6

        /** 环境色混合基线：粗糙度 0 时基色仍预留的环境混入比例，防纯镜面完全不反环境。 */
        const val AMBIENT_BASE: Double = 0.15

        /** 环境色混合增益：有效粗糙度每升高 1，混入环境色比例增加的量；越糙越像环境。 */
        const val AMBIENT_GAIN: Double = 0.55

        /** 菲涅尔幂次：(1 − cosθ) 的五次方口径，掠射角附近边缘增亮迅速抬升。 */
        const val FRESNEL_POWER: Double = 5.0

        /** 高光位置随反射向量偏移的增益：归一化偏移量 = 反射分量 × 本系数。 */
        const val HIGHLIGHT_SHIFT_GAIN: Double = 0.25

        /** 镜面对齐度指数：对齐余弦的幂次；越高高光越聚在反射方向正前方。 */
        const val SPECULAR_ALIGN_POWER: Double = 6.0

        /** 铜绿基准三通道增益：青绿表层，红通道压低、绿通道抬升。 */
        private val VERDIGRIS_TINT: MetalTint = MetalTint(red = 0.55, green = 0.78, blue = 0.70)

        /** 铁锈基准三通道增益：赭褐表层，蓝通道压低，红通道略高于绿通道。 */
        private val IRON_RUST_TINT: MetalTint = MetalTint(red = 0.62, green = 0.42, blue = 0.30)

        /** 鎏金基准三通道增益：暖金表层，红通道抬升、蓝通道压低。 */
        private val GILDED_GOLD_TINT: MetalTint = MetalTint(red = 1.08, green = 0.95, blue = 0.62)

        /** 材质基调剖面：镜面基准峰值、各向异性强度、菲涅尔基线与基色增益集中一处，函数体不散落魔法数。 */
        private data class GlossProfile(
            val basePeak: Double,
            val anisotropy: Double,
            val fresnelBase: Double,
            val tint: MetalTint,
        )

        /**
         * 三档材质剖面表（铜绿 / 铁锈 / 鎏金）：
         * - VERDIGRIS：镜面偏弱 0.55，各向异性 0.20，菲涅尔基线 0.35；
         * - IRON_RUST：镜面最哑 0.40，各向异性 0.10，菲涅尔基线 0.25；
         * - GILDED_GOLD：镜面最强 0.90，各向异性 0.35，菲涅尔基线 0.55。
         */
        private val PROFILES: Map<MetalKind, GlossProfile> = mapOf(
            MetalKind.VERDIGRIS to GlossProfile(
                basePeak = 0.55,
                anisotropy = 0.20,
                fresnelBase = 0.35,
                tint = VERDIGRIS_TINT,
            ),
            MetalKind.IRON_RUST to GlossProfile(
                basePeak = 0.40,
                anisotropy = 0.10,
                fresnelBase = 0.25,
                tint = IRON_RUST_TINT,
            ),
            MetalKind.GILDED_GOLD to GlossProfile(
                basePeak = 0.90,
                anisotropy = 0.35,
                fresnelBase = 0.55,
                tint = GILDED_GOLD_TINT,
            ),
        )

        /** 平面法线（纯二维平面口径）：z 轴正向指向观察者，反射推演以此为轴。 */
        private val SURFACE_NORMAL: Vec3D = Vec3D(0.0, 0.0, 1.0)

        /**
         * 一次金属反光求解：吃入光源方向、视角倾角、名义粗糙度、锈斑比例、材质与丝纹方向角，
         * 输出逐点反光快照与材质基调。
         *
         * 校验顺序：非有限闸 → 材质未知闸 → 零向量闸 → 视角闸 → 粗糙度闸 → 锈斑比例闸；
         * 任一不合法直接返回对应边界态，不推进反射与高光求解。
         *
         * @param light 入射光三维方向；零向量落 [MetalSheenOutcome.InsufficientData]
         * @param viewTiltRad 视角倾角（弧度）；闭区间 [−60°, +60°]，越界落 Degraded
         * @param roughness 表面名义粗糙度，闭区间 [0, 1]；越界落 Degraded
         * @param rustRatio 锈斑比例，闭区间 [0, 1]；越界落 Degraded，≥ [PATINA_RUST_MIN] 落 Patina
         * @param metal 材质预设；null 表示未知，落 Degraded
         * @param grainAngleRad 拉丝丝纹方向角（弧度）；高光椭圆长轴沿此方向，入口按 2π 归约
         */
        fun resolve(
            light: Vec3D,
            viewTiltRad: Double,
            roughness: Double,
            rustRatio: Double,
            metal: MetalKind?,
            grainAngleRad: Double,
        ): MetalSheenOutcome {
            // ① 非有限闸：NaN / ±Infinity 参与几何与反射推演无意义，先于一切数值比较拦截。
            if (!light.x.isFinite() || !light.y.isFinite() || !light.z.isFinite() ||
                !viewTiltRad.isFinite() || !roughness.isFinite() ||
                !rustRatio.isFinite() || !grainAngleRad.isFinite()
            ) {
                return MetalSheenOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity）：光向 ${light.x},${light.y},${light.z} " +
                        "倾角 $viewTiltRad 粗糙度 $roughness 锈斑比例 $rustRatio 丝纹角 $grainAngleRad；" +
                        "须上层补有效数值后重算",
                )
            }
            if (metal == null) {
                return MetalSheenOutcome.Degraded(
                    sample = null,
                    reason = "材质未知：null；不猜铜绿 / 铁锈 / 鎏金兜底，须上层显式传入材质枚举",
                )
            }
            // ② 零向量闸：方向长度为 0 时归一化会除零，且无入射方向可推反射对齐度，按数据不足处理。
            val lightLen = light.length()
            if (lightLen == 0.0) {
                return MetalSheenOutcome.InsufficientData(
                    "入射光方向为零向量：(${light.x}, ${light.y}, ${light.z})；无有效入射方向，" +
                        "反射对齐度与高光位置无从推演，须上层回传非零方向后重算",
                )
            }
            if (viewTiltRad < MIN_VIEW_TILT_RAD || viewTiltRad > MAX_VIEW_TILT_RAD) {
                return MetalSheenOutcome.Degraded(
                    sample = null,
                    reason = "视角倾角越界：$viewTiltRad rad（须 ∈ [${MIN_VIEW_TILT_RAD}, " +
                        "${MAX_VIEW_TILT_RAD}]，即 ±60°）；不就近夹取到端点",
                )
            }
            if (roughness < MIN_ROUGHNESS || roughness > MAX_ROUGHNESS) {
                return MetalSheenOutcome.Degraded(
                    sample = null,
                    reason = "粗糙度越界：$roughness（须 ∈ [0, 1]）；负值 / 超 1 超出材质模型口径，不夹取",
                )
            }
            if (rustRatio < MIN_RUST_RATIO || rustRatio > MAX_RUST_RATIO) {
                return MetalSheenOutcome.Degraded(
                    sample = null,
                    reason = "锈斑比例越界：$rustRatio（须 ∈ [0, 1]）；负值 / 超 1 超出锈蚀口径，不夹取",
                )
            }

            val profile = PROFILES.getValue(metal)
            val sample = buildSample(light, lightLen, viewTiltRad, roughness, rustRatio,
                grainAngleRad, profile)
            val gloss = MetalGloss(
                kind = metal,
                basePeak = profile.basePeak,
                anisotropy = profile.anisotropy,
                fresnelBase = profile.fresnelBase,
                tint = profile.tint,
            )

            // ③ 镜面抹平：有效粗糙度高于阈值，聚光被漫反射抹平；基础采样仍回传，不静默删除金属层。
            if (sample.effectiveRoughness >= DEGRADE_ROUGHNESS) {
                return MetalSheenOutcome.Degraded(
                    sample = sample,
                    reason = "有效粗糙度 ${sample.effectiveRoughness} ≥ 抹平阈值 $DEGRADE_ROUGHNESS，" +
                        "镜面聚光被表面漫反射抹平；基础反光参数仍回传，上层据此收窄高光",
                )
            }
            // ④ 氧化锈斑态：锈斑比例达阈值，粗糙度已抬升、高光已衰减，仍回传可算采样。
            if (rustRatio >= PATINA_RUST_MIN) {
                return MetalSheenOutcome.Patina(
                    sample = sample,
                    rust = rustRatio,
                    reason = "锈斑比例 $rustRatio ≥ 氧化阈值 $PATINA_RUST_MIN：锈斑处粗糙度抬升 " +
                        "×$RUST_ROUGHNESS_LIFT、高光衰减 ×$RUST_SPECULAR_LOSS；锈斑区外仍按镜面口径取值",
                )
            }
            return MetalSheenOutcome.Sheened(sample = sample, gloss = gloss)
        }

        /** 组装单点反光快照：反射对齐、菲涅尔、环境混合、椭圆轴比与高光位置全部在此求解。 */
        private fun buildSample(
            light: Vec3D,
            lightLen: Double,
            viewTiltRad: Double,
            roughness: Double,
            rustRatio: Double,
            grainAngleRad: Double,
            profile: GlossProfile,
        ): SheenSample {
            // 光源归一化：单位入射方向，供反射对齐度按夹角余弦取用。
            val lx = light.x / lightLen
            val ly = light.y / lightLen
            val lz = light.z / lightLen
            val lightDir = Vec3D(lx, ly, lz)

            // 视线方向：倾角绕 y 轴偏转，z 分量为正面正对，x 分量为侧视偏出；模长恒为 1。
            val viewDir = Vec3D(sin(viewTiltRad), 0.0, cos(viewTiltRad))

            // 反射向量：R = V − 2(V·N)N，视线经平面法线镜像；高光位置与对齐度都从 R 取分量。
            val viewDotNormal = viewDir.dot(SURFACE_NORMAL)
            val reflect = Vec3D(
                x = viewDir.x - 2.0 * viewDotNormal * SURFACE_NORMAL.x,
                y = viewDir.y - 2.0 * viewDotNormal * SURFACE_NORMAL.y,
                z = viewDir.z - 2.0 * viewDotNormal * SURFACE_NORMAL.z,
            )

            // 对齐度：反射向量与光源方向夹角余弦，负向失配按 0 截；夹角由反余弦回求。
            val alignment = max(reflect.dot(lightDir), 0.0)
            val alignmentAngleRad = acos(alignment.coerceIn(-1.0, 1.0))

            // 有效粗糙度：锈斑处抬升，夹回 [0,1]；抬升量与锈斑比例成正比。
            val effectiveRoughness = min(
                MAX_ROUGHNESS,
                roughness + rustRatio * RUST_ROUGHNESS_LIFT,
            )

            // 菲涅尔：cosθ = N·V；掠射（θ→90°）时 (1−cosθ) 趋 1，边缘反射迅速抬升。
            val cosTheta = max(SURFACE_NORMAL.dot(viewDir), 0.0)
            val fresnel = (profile.fresnelBase +
                (1.0 - profile.fresnelBase) * pow5(1.0 - cosTheta))
                .coerceIn(MIN_ROUGHNESS, MAX_ROUGHNESS)

            // 镜面峰值：基准 × 视角 / 粗糙度衰减 × 反射对齐度幂次 × 锈斑衰减；夹回 [0,1]。
            val roughnessLoss = 1.0 - effectiveRoughness * ROUGHNESS_MIRROR_LOSS
            val alignFactor = powAlign(alignment, SPECULAR_ALIGN_POWER)
            val rustLoss = 1.0 - rustRatio * RUST_SPECULAR_LOSS
            val reflectance = (profile.basePeak * roughnessLoss * alignFactor * rustLoss)
                .coerceIn(MIN_ROUGHNESS, MAX_ROUGHNESS)

            // 各向异性椭圆：轴比基线 1.0（正圆），沿丝纹方向拉长；越糙各向异性越被漫反射打散。
            val axisRatio = (1.0 +
                profile.anisotropy * (1.0 - effectiveRoughness) * ANISO_GAIN)
                .coerceIn(1.0, Double.MAX_VALUE)
            val grainAngle = wrapAngle(grainAngleRad)

            // 环境混合：粗糙度越高越像环境；基线防纯镜面完全不反环境。
            val ambientMix = (AMBIENT_BASE + effectiveRoughness * AMBIENT_GAIN)
                .coerceIn(MIN_ROUGHNESS, MAX_ROUGHNESS)

            // 高光归一化位置：反射向量平面分量沿偏移增益推出，夹回 [0,1]。
            val highlightX = (0.5 + reflect.x * HIGHLIGHT_SHIFT_GAIN).coerceIn(0.0, 1.0)
            val highlightY = (0.5 + reflect.y * HIGHLIGHT_SHIFT_GAIN).coerceIn(0.0, 1.0)

            return SheenSample(
                reflectance = reflectance,
                alignment = alignment,
                alignmentAngleRad = alignmentAngleRad,
                fresnel = fresnel,
                ambientMix = ambientMix,
                effectiveRoughness = effectiveRoughness,
                axisRatio = axisRatio,
                grainAngleRad = grainAngle,
                highlightX = highlightX,
                highlightY = highlightY,
                tint = profile.tint,
                nominalRoughness = roughness,
                rustRatio = rustRatio,
            )
        }

        /** 五次方口径：菲涅尔幂次集中一处，函数体不散落 `^5` 魔法数。 */
        private fun pow5(value: Double): Double = value * value * value * value * value

        /** 对齐度幂次：底数 ≤0 直接回 0，避免负对齐被幂次抬成假高光。 */
        private fun powAlign(base: Double, power: Double): Double =
            if (base <= 0.0) 0.0 else base.pow(power)

        /** 方向角归约到 [0, 2π)：丝纹角不做越界拒绝，只去周向重复，不改变方向语义。 */
        private fun wrapAngle(angleRad: Double): Double {
            val twoPi = 2.0 * PI
            val wrapped = angleRad % twoPi
            return if (wrapped < 0.0) wrapped + twoPi else wrapped
        }
    }
}

/**
 * 金属反光纯函数门面（归功能侧）：规则全部收口在
 * [MetalSheenProfileContract.Contract]，本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [MetalSheenProfileContract.MetalSheenOutcome]，不裸写嵌套类型。
 */
object MetalSheenProfile : MetalSheenProfileContract {

    /** 求解门面：委托 [MetalSheenProfileContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        light: MetalSheenProfileContract.Vec3D,
        viewTiltRad: Double,
        roughness: Double,
        rustRatio: Double,
        metal: MetalSheenProfileContract.MetalKind?,
        grainAngleRad: Double,
    ): MetalSheenProfileContract.MetalSheenOutcome =
        MetalSheenProfileContract.Contract.resolve(
            light,
            viewTiltRad,
            roughness,
            rustRatio,
            metal,
            grainAngleRad,
        )
}
