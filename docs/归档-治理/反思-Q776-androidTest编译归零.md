# 反思-Q776 androidTest 编译归零

## 1. 做了什么

基线 HEAD `e44c83d7`（分支 `wip/q549-q553-20261129`）：清掉 androidTest 编译闸 393 条存量编译错——整删 2 个失效测试文件、方法级摘除 6 个混存活文件里的 11 个旧界面测试方法与配套死 import/辅助；`app/src/main` 零改动，6 个改动文件 lint PASS，编译真值待云端 CI 复核。

## 2. 踩的坑 / 教训（给下任避开）

- **CI 日志取证先核对分支**：`fetch-ci-log.sh latest-failure` 写死取 `main` 分支最近 failure，本单拉到的是单测闸红，不是 wip 分支的 androidTest 闸。正确做法是按分支查 runs、再下日志 zip 按 job 名筛分步日志；错误数要按 文件:行:列:消息 去重（主日志 + 分步日志各一份，原始行数正好 2 倍）。
- **方法摘除脚本要兼容 `@Test fun` 同行写法**：本仓一部分测试是 `@Test fun foo() {` 注解与 fun 同行，初版脚本按「上一行是 @Test」找起点导致 method not found；正则需允许行首可选 `@Test ` 前缀。
- **删方法必须连带清掉只被它使用的字段/辅助**：`BackupOptionsTest` 的 `scenario` 字段类型引用已删的 `ConfigActivity`，只删方法不清字段会留下新的 unresolved；摘除后要回扫字段、私有辅助、import 三类残留。

## 3. 我可能判断错的地方

- 8 个旧类「main 零声明」是 grep `class`/`object` 口径；若存在类型别名、Kotlin 顶层函数或 Manifest 注册同名入口未被该正则覆盖，结论可能漏判——需 CI 编译真值复核。
- 保留方法所依赖的 Adapter 方法签名（`getItems` / `setItem` / `dragSelectCallback` / `selection` 等）本单未逐一比对 main 现行签名，只依据「CI 既有错误清单未列这些符号」推断存活；若这些宿主后续又改过签名，保留方法可能在 CI 露出新错。
- 未使用 import 是否真的仅告警，取决于 CI 编译器参数；本仓 grep 未见 `-Werror`，但 gradle 脚本或依赖插件可能在别处收紧，未验证。

## 4. 遗留未决项

- `:app:compileAppDebugAndroidTestKotlin` 零错结论未由 CI 证实；保留测试的运行期通过性完全未验证。
- 残留未使用 import 未剪枝；旧界面 Compose 覆盖缺口未补；批注弹窗测试标签缺失待裁。

## 5. 给下任的一句话提醒

- 复核本单任何「已删 / 已存活」结论时，先回仓库 `grep -rn "class <X>" app/src/main` 重新命中，不要照抄本反思；CI 复跑后若仍有 androidTest 编译错，先按日志 `e:` 行号定位到保留方法，再判断是签名漂移还是摘除不彻底。
