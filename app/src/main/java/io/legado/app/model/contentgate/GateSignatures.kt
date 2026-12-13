package io.legado.app.model.contentgate

/**
 * 闸门规则静态特征表（R20）。
 *
 * 全部为本地静态常量 / 正则；规则判定只看已取回的文本、URL 与字节元信息，
 * 不发起任何网络请求，域名信誉也只查本表。新增广告域 / 关键词 / 横幅尺寸
 * 只改本表，不散落在判断逻辑中间，便于后续扩展。
 */
internal object GateSignatures {

    /**
     * 已知广告 / 投放域名（按主域后缀匹配，含子域）。
     * 收录公开主流广告网络与投放追踪域；未收录的新广告域走 Review 待复核，不误杀。
     */
    val adDomains: Set<String> = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "adnxs.com",
        "rubiconproject.com",
        "criteo.com",
        "adroll.com",
        "taboola.com",
        "outbrain.com",
        "mgid.com",
        "propellerads.com",
        "popads.net",
        "popcash.net",
        "adsterra.com",
        "hilltopads.net",
        "adskeeper.com",
        "adform.net",
        "smartadserver.com",
        "openx.net",
        "pubmatic.com",
        "casalemedia.com",
        "33across.com",
        "yieldmo.com",
        "revcontent.com",
        "zergnet.com",
        "amazon-adsystem.com",
        "adcolony.com",
        "applovin.com",
        "ironsrc.com",
        "vungle.com",
        "chartboost.com",
        "inmobi.com",
        "tapjoy.com",
        "fyber.com",
        "mintegral.com",
        "ads.tiktok.com",
        "adjust.com",
        "branch.io",
        "appsflyer.com",
    )

    /**
     * URL 路径 / 文件名 / 参数名里的广告位 token（小写整段匹配）。
     * 强 token 与尺寸 / 参数组合命中才 Drop，单独命中走 Review，避免误伤正常图片。
     */
    val strongAdTokens: Set<String> = setOf(
        "ad",
        "ads",
        "advert",
        "advertisement",
        "banner",
        "sponsor",
        "sponsored",
        "promo",
        "promotion",
        "adspace",
        "adslot",
        "adview",
    )

    /** IAB 常见横幅 / 穿插广告位像素尺寸（出现在 URL 文件名或参数里）。 */
    val adBannerSizes: Set<String> = setOf(
        "320x50",
        "320x100",
        "728x90",
        "970x250",
        "300x250",
        "300x600",
        "468x60",
        "250x250",
        "200x200",
        "336x280",
        "240x400",
        "120x600",
    )

    /** 占位图 / 空白图 URL 特征（小写包含匹配）。 */
    val placeholderMarkers: Set<String> = setOf(
        "placeholder",
        "placehold",
        "blank",
        "spacer",
        "empty",
        "1x1",
        "1px",
        "spacer.gif",
        "grey.gif",
        "gray.gif",
        "loading.gif",
        "blank.gif",
    )

    /** 可疑重定向参数名（URL query 里携带外链时）。 */
    val redirectParams: Set<String> = setOf(
        "url",
        "u",
        "redirect",
        "redirect_uri",
        "redirect_url",
        "next",
        "goto",
        "link",
        "target",
        "to",
        "return",
        "return_url",
        "dest",
        "destination",
    )

    /** 常见短链域名（静态表，不解析跳转目标）。 */
    val shortLinkHosts: Set<String> = setOf(
        "t.cn",
        "url.cn",
        "dwz.cn",
        "suo.im",
        "mrw.so",
        "985.so",
        "x.co",
        "bit.ly",
        "goo.gl",
        "tinyurl.com",
        "t.co",
        "c.toutiao.com",
    )

    /** 章节正文里的强推广 / 水印段特征（命中即广告段，Drop）。 */
    val promoParagraphRegexes: List<Regex> = listOf(
        Regex("本章由|本书由|本站由|本站首发|本书首发|本站提示|本站声明|转载请保留"),
        Regex("书友群|QQ群|微信群|微信扫码|扫码关注|扫码进群|关注公众号|微信公众号|加群交流|加我微信|加QQ群"),
        Regex("二维码|扫描二维码|长按识别二维码|扫一扫加"),
        Regex("QQ号[:：]?\\s*\\d{5,11}"),
        Regex("微信(号)?[:：]?\\s*[A-Za-z][A-Za-z0-9_-]{5,19}"),
        Regex("下载(APP|App|应用|客户端|软件)|阅读(APP|App|客户端)|手机(阅读|看)"),
        Regex("本书(最新|首发|独家|正版)|广告推广|广告位|本书来源|来源网站|首发网站|最新章节"),
        Regex("搜索(关注|公众号|微信|QQ)|百度搜索|搜索书名|官网地址|官方网站"),
    )

    /** 跳转中间页文案特征（弱特征，走 Review，不直接丢弃）。 */
    val jumpCopyRegexes: List<Regex> = listOf(
        Regex("正在跳转|即将跳转|安全跳转|跳转中|页面跳转"),
        Regex("点击(这里|此处|进入|查看|继续|前往|阅读)(继续|阅读|官网|地址)?"),
        Regex("如果你无法?跳转|若(未|没有)跳转|请点击(这里|链接)继续"),
        Regex("访问官网|进入官网|前往官网|点击进入|加载中，请稍候|页面加载中"),
    )

    /** 注入脚本 / 框架标签 / 事件属性特征。 */
    val injectedHtmlRegexes: List<Regex> = listOf(
        Regex("<script[\\s>]|<iframe[\\s>]|<object[\\s>]|<embed[\\s>]", RegexOption.IGNORE_CASE),
        Regex("javascript:|vbscript:|data:text/html", RegexOption.IGNORE_CASE),
        Regex("on(load|click|error|mouseover|mouseout|submit)\\s*=", RegexOption.IGNORE_CASE),
        Regex("<svg[\\s>][^>]*onload", RegexOption.IGNORE_CASE),
    )

    /** 正则炸弹 / 嵌套量词特征（注入脚本里的回溯爆炸模式）。 */
    val regexBombRegexes: List<Regex> = listOf(
        Regex("\\((?:[^()]*\\+)+\\)\\+"),
        Regex("\\(\\?\\:[^)]*\\)\\{\\d{3,}\\}"),
    )

    /** 媒体地址里的跳转中间页路径 / 域名 token（弱特征，走 Review）。 */
    val mediaJumpTokens: Set<String> = setOf(
        "jump",
        "redirect",
        "link",
        "click",
        "tap",
        "landing",
        "adfetch",
        "pop",
        "relay",
    )

    /** 明确禁止落库的注入协议前缀（小写）。 */
    val blockedSchemes: Set<String> = setOf(
        "javascript",
        "vbscript",
        "file",
        "about",
    )

    /**
     * 广告切片时长阈值（毫秒）。已采样媒体短于该时长且带广告信号（广告 token / 广告域 /
     * 跨域）判广告切片；时长未知（probe.durationMs 为 null）时本条规则不生效。
     */
    const val adClipMaxMs: Long = 15_000L

    /** 判定为多层跳转链的最少跳转参数层数（URL 静态解析，不发起连接）。 */
    const val deepRedirectHops: Int = 2
}
