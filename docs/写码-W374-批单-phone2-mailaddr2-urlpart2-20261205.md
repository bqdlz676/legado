# 写码 W374 · 批单三包：phone2 / mailaddr2 / urlpart2

- 单号：W374（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有 URL / 主机 / 端口同域实现并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 15 个 `.kt`：main 12、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（精确归一串、精确下标、精确计数、三态分桶）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 可变全局（累加器私有字段为画像件既定口径，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`Phone2Mark2` / `Mail2Mark2` / `UrlPart2Mark2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 未引正则、未引三方库；urlpart2 未引 `java.net`，scheme / host / port / path / query 全部字符扫描自实现；判废 0，与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'phone|mail|url|uri|link2'
```

原文输出：

```
core/src/main/java/io/legado/app/core/a2/urix2
core/src/test/java/io/legado/app/core/a2/urix2
app/src/test/java/io/legado/app/security
```

`security` 为词面 `uri` 子串命中、语义无关不收；开写前源码树无 `phone2` / `mailaddr2` / `urlpart2` 命名目录。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Phone|Mail|Url|Uri|Link)' core app
```

原文输出共 109 行。词面撞名但语义无关者不收：`FrostedBlurSpec.Curl*`、`PageCurlGeometry.*`、`CurlSegment*` 是渲染翻页几何；`CooccurIndex`、`NavKind.LINK`、`AuditRole.LINK`、`ForceLink` 是索引 / 导航 / 归因枚举；`LegadoDataUrlLoader` / `LegadoDataUrlFetcher` 是 `data:` 图片加载；`ReadAloudPhoneStateListener` 是电话状态监听而非号码归一；`SourceUrls` / `BookUrl` 等是模型字段名。同域语义邻近命中列于本节末「对照组」。本单三包自身符号（`PhoneOut2` / `MailOut2` / `UrlParts2` 等）为开写后新增，不参与对照。

### ③ 函数名层

命令：

```
grep -rn --include=*.kt -iE 'fun .*(normalizePhone|parseUrl|parseMail)' core app
```

原文输出：无命中，`exit=1`。仓内无同名归一 / 解析函数。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(phone|mailaddr|urlpart)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 源码目录无本单三包命名；② 类名邻近命中既有 URL 解析 / 主机 / 端口实现；③ 函数名干净；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**，判废恒 0。
- 对照组 10 项：
  1. `core/src/main/java/io/legado/app/core/a2/urix2/Parse.kt`（URI 部件解析与留痕分支对照）
  2. `core/src/main/java/io/legado/app/core/a2/urix2/Normalize.kt`（URL 归一形态对照）
  3. `core/src/main/java/io/legado/app/core/a2/urix2/UriStats.kt`（URL 画像快照对照）
  4. `core/src/main/java/io/legado/app/core/a2/host2/Allow.kt`（主机名允许族对照）
  5. `core/src/main/java/io/legado/app/core/a2/port2/Bind.kt`（端口绑定口径对照）
  6. `core/src/main/java/io/legado/app/core/a2/port2/Mapping.kt`（端口映射对照）
  7. `app/src/main/java/io/legado/app/utils/JsURL.kt`（JS 侧 URL 解析对照）
  8. `app/src/main/java/io/legado/app/model/analyzeRule/AnalyzeUrl.kt`（规则链路 URL 解析对照）
  9. `app/src/main/java/io/legado/app/model/analyzeRule/CustomUrl.kt`（自定义 URL 包装对照）
  10. `app/src/main/java/io/legado/app/help/http/ObsoleteUrlFactory.kt`（HTTP URL 工厂对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/phone2/`

辅助件 `Model.kt`：

- `enum class Phone2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class PhoneIllegalChar2(val index: Int, val ch: Char)`
- `data class PhoneOut2(raw, countryCode: String?, nationalNumber: String?, extension: String?, masked: String?, illegalChars: List<PhoneIllegalChar2>, mark: Phone2Mark2, issue: String?)`

辅助件 `PhoneDigits2.kt`：

- `val COUNTRY_PREFIXES: List<String>` —— 已知国家 / 地区码前缀表（长前缀在前）
- `const val MIN_NATIONAL_DIGITS = 5` / `const val MAX_DIGITS = 15`
- `fun extract(raw: String): DigitExtract` —— 数字抽取 + 非法字符留痕 + 加号标记
- `fun splitCountry(digits: String): Pair<String?, String>` —— 前缀最长匹配分隔
- `fun splitExtension(body: String): Pair<String, String?>` —— 分机标记优先级切分
- `fun mask(national: String): String` —— 前 3 后 4 尾号掩码
- `internal fun digitsOnly(text: String): String?`

核心件 `PhoneKernel2.kt`：

- `fun parse(text: String): PhoneOut2` —— 分机切出 → 数字抽取 → 超长收口 → 国家码分隔 → 长度校验 → 掩码；非法字母符号、无数字、国内号过短判 INVALID；00 前缀 / 未识别加号前缀记 ASSUMED；总位数越 15 记 CLAMPED

统计画像件 `Phone2Stats2.kt`：

- `data class Phone2Stats2(rounds, validCount, countryCodeCount, extensionCount, maskedCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Phone2Stats2 }`
- `class Phone2Stats2Recorder { fun record(out: PhoneOut2); fun snapshot(): Phone2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/mailaddr2/`

辅助件 `Model.kt`：

- `enum class Mail2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class MailIllegalChar2(val index: Int, val ch: Char)`
- `data class MailOut2(raw, displayName: String?, localPart: String?, domain: String?, lowerDomain: String?, plusTag: Boolean, punycode: Boolean, illegalChars: List<MailIllegalChar2>, mark: Mail2Mark2, issue: String?)`

辅助件 `MailSyntax2.kt`：

- `const val MAX_LOCAL_LEN = 64` / `const val MAX_DOMAIN_LEN = 253`
- `fun localAllowed(ch: Char): Boolean` / `fun domainAllowed(ch: Char): Boolean`
- `data class DisplaySplit(val displayName: String?, val addr: String, val addrOffset: Int)`
- `fun splitDisplay(raw: String): DisplaySplit` —— 尖括号 / 引号显示名剥离
- `fun countAt(addr: String): Int` / `fun splitAt(addr: String): Pair<String, String>?`
- `fun lower(domain: String): String` / `fun splitLabels(domain: String): List<String>`
- `fun isPunycode(domain: String): Boolean` —— `xn--` 形态识别，不解码不查 DNS
- `fun domainFormError(domain: String): String?` —— 总长 / 空标签 / 首尾连字符 / 非法字符形态校验

核心件 `MailKernel2.kt`：

- `fun parse(text: String): MailOut2` —— 显示名剥离 → 单 `@` 校验 → 本地部 / 域名字符扫描 → 域名形态校验；缺 @、多 @、非法字符、点号形态非法判 INVALID；本地部超 64 / 域名超 253 记 CLAMPED；空白剥离与显示名推定记 ASSUMED

统计画像件 `Mail2Stats2.kt`：

- `data class Mail2Stats2(rounds, validCount, displayNameCount, plusTagCount, punycodeCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Mail2Stats2 }`
- `class Mail2Stats2Recorder { fun record(out: MailOut2); fun snapshot(): Mail2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/urlpart2/`

辅助件 `Model.kt`：

- `enum class UrlPart2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class UrlIllegalChar2(val index: Int, val ch: Char)`
- `data class UrlParts2(raw, scheme: String?, host: String?, port: Int?, portOmitted: Boolean, path: String, query: String?, fragment: String?, decodedPath: String?, reencoded: String?, illegalChars: List<UrlIllegalChar2>, mark: UrlPart2Mark2, issue: String?)`

辅助件 `UrlEncode2.kt`：

- `fun hexValue(ch: Char): Int`
- `data class DecodeOut(val decoded: String, val malformed: Boolean)`
- `fun decode(segment: String): DecodeOut` —— `%XX` 还原，残缺百分号字面保留
- `fun encode(text: String): String` —— 规范再编码
- `fun defaultPort(scheme: String): Int?` —— http/ws 80、https/wss 443、ftp 21

核心件 `UrlPartKernel2.kt`：

- `fun parse(text: String): UrlParts2` —— scheme 字符族校验 → authority 切分 → userinfo 剥离 → host / port 分隔 → path / query / fragment 切分 → 路径还原与再编码；缺 scheme、scheme 非法、主机为空、端口非数字判 INVALID；端口越 65535 收口记 CLAMPED；空白剥离与残缺编码推定记 ASSUMED；默认端口省略态标注。全程不引 `java.net`

统计画像件 `UrlPart2Stats2.kt`：

- `data class UrlPart2Stats2(rounds, parsedCount, defaultPortCount, queryCount, decodedCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: UrlPart2Stats2 }`
- `class UrlPart2Stats2Recorder { fun record(out: UrlParts2); fun snapshot(): UrlPart2Stats2 }`

## §45 条测试清单

### phone2 · `Phone2Test.kt`（15）

1. `plainMobile` —— 正常：11 位国内手机号直出，国家码 / 分机为空，掩码 `138****5678`，PLAIN。
2. `countryCodePlus` —— 正常：`+86 138-1234-5678` 分隔出国家码 86 与国内号 13812345678。
3. `countryCodeZeroZero` —— 推定：`0086` 国际前缀推定，国家码 86 落位，记 ASSUMED。
4. `extensionSemicolon` —— 正常：分号后分机号 1234 切出。
5. `extensionChinese` —— 正常：中文「分机」后 22 切出。
6. `extensionExtMarker` —— 正常：`ext` 标记后 9 切出。
7. `maskedTailFormat` —— 边界：掩码前 3 后 4、中间 4 星号格式精确落位。
8. `boundaryShortLocal` —— 边界：7 位本地号在合法区间内，PLAIN。
9. `parenthesisFormatting` —— 正常：括号与空格剥离后 `01012345678` 落位。
10. `trimmedInputAssumed` —— 推定：首尾空白剥离后成功，记 ASSUMED。
11. `clampedOverlongDigits` —— 钳制：18 位收口到 15 位 `123456789012345`，记 CLAMPED。
12. `blankInvalid` —— 非法：空串判 INVALID，国内号为 null。
13. `illegalLettersInvalid` —— 非法：字母 `abc` 精确下标 4 / 5 / 6 留痕，判 INVALID。
14. `noDigitsInvalid` —— 非法：整串仅分隔符无数字，判 INVALID。
15. `statsRecorderSnapshot` —— 计数：轮次 4 / 有效 3 / 国家码 1 / 分机 1 / 掩码 3 / 非法 1；Empty 全零。

### mailaddr2 · `Mail2Test.kt`（15）

1. `plainAddress` —— 正常：`user@example.com` 本地部 / 域名 / 小写形态落位，无加标签无 Punycode，PLAIN。
2. `displayNameAngle` —— 正常：尖括号显示名「张三」剥离，地址段落位。
3. `quotedDisplayName` —— 正常：引号显示名剥引号为「张三」。
4. `plusTag` —— 正常：`user+news` 本地部原样保留，加标签识别为真。
5. `domainLowercase` —— 边界：域名 `EXAMPLE.COM` 转小写 `example.com`，本地部大小写保留。
6. `subdomain` —— 正常：多级域名 `b.c.example.com` 完整保留。
7. `localAllowedChars` —— 正常：点 / 下划线 / 连字符本地部合法，PLAIN。
8. `singleCharLocal` —— 边界：单字符本地部 `x` 合法。
9. `punycodeForm` —— 正常：`xn--fsq.com` 识别为 Punycode 形态，不查 DNS。
10. `trimmedAssumed` —— 推定：首尾空白剥离后成功，记 ASSUMED。
11. `clampedLocalTooLong` —— 钳制：本地部 65 字符收口到 64，记 CLAMPED。
12. `invalidNoAt` —— 非法：缺 `@` 判 INVALID。
13. `invalidMultipleAt` —— 非法：两个 `@` 精确下标 1 / 3 留痕，判 INVALID。
14. `invalidIllegalChar` —— 非法：本地部 `#` 精确下标 1 留痕，判 INVALID。
15. `statsRecorderSnapshot` —— 计数：轮次 4 / 有效 3 / 显示名 1 / 加标签 1 / Punycode 0 / 非法 1；Empty 全零。

### urlpart2 · `UrlPart2Test.kt`（15）

1. `plainHttp` —— 正常：scheme http、host example.com、path `/path`、query `q=1` 落位，PLAIN。
2. `httpsDefaultPortOmitted` —— 正常：https 无显式端口，省略态成立。
3. `explicitNonDefaultPort` —— 正常：8080 显式保留，省略态不成立。
4. `explicitDefaultPort` —— 正常：显式 http 默认端口 80，仍记省略态。
5. `schemeHostLowercase` —— 边界：scheme 与主机名归一为小写。
6. `fragmentSplit` —— 正常：fragment `frag` 与 path `/p` 切分，query 为空。
7. `queryMultiple` —— 正常：多参数 query `a=1&b=2` 整体保留。
8. `percentDecodeSpace` —— 边界：`%20` 还原为空格，再编码回 `%20`。
9. `percentDecodeHexUpper` —— 边界：`%41` 还原为 A，再编码形态不变。
10. `userinfoStripped` —— 正常：userinfo 段剥离，主机 example.com 落位。
11. `rootPathEmpty` —— 边界：根路径为空串。
12. `trimmedAssumed` —— 推定：首尾空白剥离后成功，记 ASSUMED。
13. `clampedPortOverflow` —— 钳制：端口 99999 收口到 65535，记 CLAMPED。
14. `invalidNoSchemeAndBadPort` —— 非法：无 scheme 分隔、端口非数字均判 INVALID。
15. `statsRecorderSnapshot` —— 计数：轮次 4 / 有效 3 / 默认端口 1 / query 2 / 解码 3 / 非法 1；Empty 全零。

## §四闸末行原文

```
KOTLIN-LINT: PASS（15 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：12 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明符号 0 孤儿；新包未向既有注册位挂接）
LINE-BUDGET: DONE（15 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包各包内自声明同一套四值枚举（不跨包引用；PLAIN 为正常态，ASSUMED / CLAMPED / INVALID 为三态收口）：

- `PLAIN`：正常命中。phone2 数字抽取、国家码与分机切分、长度校验直出；mailaddr2 本地部 / 域名拆分与形态校验直出；urlpart2 各部件切分与编码还原直出。
- `ASSUMED`：兜底 / 推定。phone2 首尾空白剥离、`00` 前缀或未识别加号前缀按国家码推定；mailaddr2 首尾空白剥离、尖括号显示名推定剥离；urlpart2 首尾空白剥离、残缺百分号编码按字面保留。
- `CLAMPED`：越界收口。phone2 总位数越 15 上限收口到 15 位；mailaddr2 本地部越 64 / 域名越 253 上限收口；urlpart2 端口越 65535 收口到上界。
- `INVALID`：非法输入 / 不可解析口径。phone2 空串、无数字、含非法字母符号、国内号过短；mailaddr2 空串、缺 @、多 @、本地部 / 域名非法字符与点号 / 连字符形态非法；urlpart2 缺 scheme、scheme 字符族非法、主机为空、端口非数字。非法回执占位（空列表 / 空串 / 原文留痕），不进正式渲染口径。

体例枚举与三态标记正交：`PhoneOut2.extension`、`MailOut2.plusTag` / `punycode`、`UrlParts2.portOmitted` 是结构布尔，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参有序字符串、出参只读回执；上层书目元数据抽取、目录链接归集、联系方式清洗只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `a2/urix2` URI 解析、`a2/host2` 主机名校验、`a2/port2` 端口绑定、`app/utils/JsURL`、`AnalyzeUrl` 规则链路无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：URL 规则拼装与网络请求归上层链路，urlpart2 只做部件级切分与编码形态校验；主机名速率 / 端口绑定映射归 host2 / port2；号码归属地与实名信息不在本层，phone2 只做归一与掩码。
- 三阶（长期维护）：国家码前缀表、允许字符族、长度上限、默认端口表、编码字符族均为显式常量与流程，策略调参不改内核；三态枚举把「正常 / 推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空白剥离、加号 / 00 前缀、分机三种标记、括号短横点号分隔、超长收口、无数字、非法字母下标、显示名尖括号 / 引号、`+` 子标签、多级域名、单字符本地部、Punycode 形态、多 `@`、首尾 / 连续点、标签首尾连字符、userinfo 剥离、默认端口省略、多参数 query、fragment 切分、百分号还原 / 再编码、残缺编码、端口越界、端口非数字、根路径空段均有显式口径，不留空白态与崩溃路径；除空除零与越界取值在计算前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- phone2 未挂归属地号段库（不判运营商 / 省份），国家码表为有限前缀集；mailaddr2 未做 RFC 5321 全量 quoted-string 本地部语法、未校验域名义名（MX / A 记录，只做形态不查 DNS）；urlpart2 未做 IPv6 字面量括号解析、未做 userinfo 密码段拆分留痕、百分号还原按单字节落地，未处理多字节 UTF-8 百分号序列的码点重组。

---

域: core/a2/phone2,core/a2/mailaddr2,core/a2/urlpart2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W374 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 10
