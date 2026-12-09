# core 主代码 import 未解析引用核查（2026-12-09）

## 核查口径

- 范围：仅 `core/src/main/java/io/legado/app/core/` 主代码树；未读、未改 test 树与 app 模块；未编译、未执行 git。
- 对象：所有 `import io.legado.app.core.*` 形式的导入（单类型导入、别名导入、通配导入）。
- 解析口径：先按最长包匹配定位目录，查顶层声明（class / object / interface / sealed / enum / typealias / fun / val / var），再按外层链查嵌套声明（object / class / interface 体内、companion 内、enum 枚举条目）；别名导入剥掉 `as 别名` 后按原 FQN 解析。
- 复核：用三套独立方法交叉验证（带括号栈的嵌套解析、行级声明正则、整包文本名存在性检索），三者结论一致。

## 统计

- import 总数：**4768**（单类型 4763、别名 5、通配 0）
- 命中（解析不到目标）：**0**
- 已修改名：**0**
- 需人工裁决：**0**
- 生产无此声明：**0**

## 一、已修改名

无。本次未发现「core 全树存在唯一同名声明、包路径只差大小写/拼写/漏数字」的导入，因此未改动任何 import 行与引用名。

## 二、需人工裁决

无。未发现「同名声明在多处、需人工选定归属」的导入。

## 三、生产无此声明

无。未发现「core 全树都找不到同名声明」的导入。

## 附：别名导入清单（5 条，目标声明均存在）

| 文件:行 | 导入 | 别名 |
| --- | --- | --- |
| host/bellsstep/BellsStepHost.kt:3 | io.legado.app.core.host.bellsstep.BellsStepCode | Code |
| host/bellsstep/BellsStepHost.kt:4 | io.legado.app.core.host.bellsstep.BellsStepBounds | B |
| host/dancesleeveform/DanceSleeveFormHost.kt:3 | io.legado.app.core.host.dancesleeveform.DanceSleeveFormCode | Code |
| host/dancesleeveform/DanceSleeveFormHost.kt:4 | io.legado.app.core.host.dancesleeveform.DanceSleeveFormBounds | Bounds |
| host/paibanblank/PaibanBlankHost.kt:3 | io.legado.app.core.host.paibanblank.PaibanBlankDefaults | D |

## 说明与边界

- 通配导入：0 条，故无「核对包是否存在、抽裸用名比对」的待办。
- 本次核查只覆盖「导入的类型/对象/常量是否在 core 主代码中有声明」。CI 上报的 `charCount` / `bitCount` 一类报错属于**成员级引用解析**（导入类型存在、但其成员/属性在该类型上不存在），不在本次 import 核查范围内；如需继续，应另起一轮成员级引用核查。
- 核查过程未修改 core 主代码任何文件，未触发本地编译，未触碰 test 与 app 目录。
