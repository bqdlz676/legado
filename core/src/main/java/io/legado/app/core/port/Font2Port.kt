package io.legado.app.core.port

/**
 * 字体加载与回落端口（FU-222：按名取字体句柄；回落链在端口内定义）。
 *
 * 为什么需要它：字体子集命中 / 缺失 / 超体积 / 损坏的判定与回落此前散在视觉层装载件里，
 * 取用方各自 try-catch 再挑系统字体；功能编排一旦直调平台 `Typeface` 构造 API，
 * 纯 JVM 单测无法断言「首选缺失时沿哪条链兜底、兜底句柄是否恒非空」。本端口把
 * 「按名构造句柄 + 端口内回落兜底」抽象出去：生产实现桥到仓内既有装载件，测试实现落
 * 内存登记表，调用方只认本接口。
 *
 * 并存关系（R5 对照组，同域已有四个端口，不判废、不删不改，本件挂 `2` 后缀并存）：
 *  - [FontSourcePort] 回答「字体从哪来、字节能不能拿到」（列举 / 判可用 / 体积 / 字节），
 *    不构造句柄；
 *  - [FontParsePort] 回答「字节是什么字体、多重、是否斜体」，只回元数据；
 *  - `FontLoadPolicy` 是纯函数判型策略（成功 / 超体积 / 三类损坏），不构造句柄；
 *  - `FontResolvePolicy` 是纯函数候选链解析（去重保序、链尾带系统兜底标识），不带句柄；
 *  - 本端口只做句柄构造与回落兜底：取字节 / 解析 / 链序解析都归上列四件，本层不补第二套。
 *
 * 回落口径（契约钉死）：回落链 [FontFallbackChain] 在端口内定义；首选缺失 / 损坏由实现
 * 沿链退到链尾系统兜底，**调用方不许各自 try-catch 再挑字体**；[fallback] 恒返非空句柄。
 *
 * 参数顺序与单位：
 *  - [load] 入参只有一个 [name]，为字体稳定标识（子集名 / 族名，原样保留大小写）；
 *  - 返回 [FontHandle] 为纯数据句柄，不携带平台 `Typeface` / `FontFamily` 句柄；
 *  - 取不到 / 损坏返回 `null`；[fallback] 不返 `null`、不抛异常。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface Font2Port {

    /**
     * 按标识取字体句柄；未就位 / 超体积 / 损坏返回 `null`，不抛异常。
     *
     * @param name 字体稳定标识；空白名按未就位处理，返回 `null`。
     */
    fun load(name: String): FontHandle?

    /** 端口内回落链的兜底句柄；恒非空，调用方无需 try-catch。 */
    fun fallback(): FontHandle
}

/**
 * 字体句柄（纯 DTO；不携带平台类型）。
 *
 * @param identity 稳定标识（子集名 / 族名 / 系统兜底标识）；与装载请求名同口径。
 * @param tag 可选附加标记（如角色 / 字重）；缺省为 `null`，不参与相等性之外的判定。
 */
data class FontHandle(
    val identity: String,
    val tag: String? = null,
)

/**
 * 端口内回落链（FU-222：链序由本端口定义，调用方不得另写一套 try-catch 回落）。
 *
 * 角色回源 `app/src/main/java/io/legado/app/ui/font/FontRole.kt`：
 * `BODY_SERIF` / `TITLE_SERIF` / `LABEL_SANS` / `NUMBER_TABULAR` / `MONO` 五角色；
 * 链尾恒为系统兜底标识，与 `FontResolvePolicy.SYSTEM_FALLBACK` 同文案口径。
 */
object FontFallbackChain {

    /** 系统兜底标识：任何链解析结果末尾恒带此项；视觉侧映射到平台系统字体族。 */
    const val SYSTEM_FALLBACK: String = "system-serif"

    /** 回落有序标识表：首选缺失沿表序后退，链尾必为 [SYSTEM_FALLBACK]。 */
    val ordered: List<String> = listOf(
        "body-serif",
        "title-serif",
        "label-sans",
        "number-tabular",
        "mono",
        SYSTEM_FALLBACK,
    )
}
