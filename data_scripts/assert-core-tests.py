#!/usr/bin/env python3
# core 模块单测结果的硬断言。
#
# 为什么需要独立脚本而不是内联在 workflow 里：
#   1) YAML 的 `run: |` 块标量要求内容比 key 缩进更深，多行 python -c 顶格写法会把 workflow 写坏
#      （2026-11-30 首次插入 core-unit-tests job 时就踩了这一脚，YAML 解析在 run: | 处直接失败）；
#   2) 断言逻辑要能本地复跑 —— CI 里 core 假绿过一次，判据本身必须可离线验证。
#
# 判据三件（任何一条不满足即非零退出）：
#   a) 必须有 XML —— 没有报告说明测试根本没执行（这是 2026-11-30 之前 157 条 core 测试的真实状态）；
#   b) total > 0 —— 空源集也会产出 0 条，不能让「0 条」冒充绿；
#   c) failures + errors + skipped 全为 0 —— skipped 同样不允许，跳过等于没测。
#
# 适用范围：只读 core/build/test-results/testDebugUnitTest/*.xml，不碰 app 结果。
import glob
import sys
import xml.etree.ElementTree as ET

RESULT_GLOB = 'core/build/test-results/testDebugUnitTest/*.xml'


def main() -> int:
    xmls = sorted(glob.glob(RESULT_GLOB))
    if not xmls:
        print(f'::error::未找到 core JUnit XML 报告（{RESULT_GLOB}），core 测试可能未执行')
        return 1

    total = failures = errors = skipped = 0
    for x in xmls:
        root = ET.parse(x).getroot()
        suites = [root] if root.tag == 'testsuite' else root.findall('testsuite')
        for s in suites:
            total += int(s.get('tests', 0))
            failures += int(s.get('failures', 0))
            errors += int(s.get('errors', 0))
            skipped += int(s.get('skipped', 0))

    print(f'core 测试总条数={total} failures={failures} errors={errors} skipped={skipped} XML={len(xmls)}')

    if total == 0:
        print('::error::core 测试总条数为 0（测试源集为空或未编译）')
        return 1
    if failures + errors > 0:
        print(f'::error::core 单测失败 failures={failures} errors={errors}')
        return 1
    if skipped > 0:
        print(f'::error::core 测试 skipped={skipped}（不允许跳过任何测试）')
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
