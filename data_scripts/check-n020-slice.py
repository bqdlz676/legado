#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""N-020 切片-27 只读静态验收闸（预制；切片未落盘前跑本闸即红）。

为什么需要它：切片-27 转写前先把验收判据固化成机器可查的静态项。本闸只做
文本层面的存在性 / 计数 / 关键词 / 语境闸；代码侧单测、bench、真机观感归各
写码单与 CI 验收，不在本闸口径内（口径见 docs/机制-验收代理必读.md）。

检查项（对应 docs/验收-N020切片-判据表.md）：
  1. 切片文件存在；缺失即列「切片未落盘」。
  2. C-01 … C-37 共 37 条编号齐全。
  3. 46 条分组计数 A 27 / B 12 / C 4 / D 3，合计 46。
  4. 五帝五神 10 名在列（大皞/太皞、炎帝、黄帝、少皞/少昊、颛顼、句芒、
     祝融、后土、蓐收、玄冥）。
  5. 选型三项条件闸门 G1（规则变更单列）/ G2（派单硬门禁）/ G3（待定项保留）。
  6. 双向闭环：正向锚点 → 神仙卡；反向 phase=cosmo + deityId 回道相。
  7. 唯一映射源：神名等字段仅 deity 表一份，cosmo 侧按 id 只读引用。
  8. 三类消歧：后土 / 土地 / 东君 分立互参。
  9. 禁灵验红线：禁令句在列；禁词只允许出现在禁令 / 扫描语境。
 10. 未验证项不写成已实现：未验证 / 待核 / 🟢黄 标注在列；无混写断言。

口径：只读，不写、不改任何文件。退出码 0 = PASS；1 = FAIL（附缺项清单）。
用法：
  python3 data_scripts/check-n020-slice.py             # 扫仓内默认切片路径
  python3 data_scripts/check-n020-slice.py --root DIR  # 夹具根目录（自测用，不写 docs）
  python3 data_scripts/check-n020-slice.py --slice PATH
  python3 data_scripts/check-n020-slice.py --selftest # 内存夹具自测
"""
import argparse
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
DEFAULT_REL = pathlib.Path('docs') / '落文-规格切片' / '切片-27-国学宇宙观层.md'

CRITERIA = [f'C-{i:02d}' for i in range(1, 38)]

# 五帝五神 10 名；大皞 / 少皞 允许通行字太皞 / 少昊（候选 A 卷九 §四 18、21）。
DEITY_NAMES = [
    ('大皞（通行字太皞）', r'大皞|太皞'),
    ('炎帝', r'炎帝'),
    ('黄帝', r'黄帝'),
    ('少皞（通行字少昊）', r'少皞|少昊'),
    ('颛顼', r'颛顼'),
    ('句芒', r'句芒'),
    ('祝融', r'祝融'),
    ('后土', r'后土'),
    ('蓐收', r'蓐收'),
    ('玄冥', r'玄冥'),
]

# C-36 禁表述红线词表（候选 A 卷七 C-36 命令逐字）。
FORBIDDEN_WORDS = [
    '吉凶', '祈福', '保佑', '灵验', '应验', '禳祷', '签运',
    '赐福', '禁忌', '供奉', '香火', '显灵', '降祸',
]
# 禁令 / 扫描语境：禁词出现在这类行内属红线声明本身，不算正文断言。
SAFE_CONTEXT = re.compile(
    r'禁|不|无|不得|零命中|grep|扫描|词汇|红线|清单|禁用|未设|排除|剔除|排查'
)

GROUP_COUNTS = [
    ('A 27', r'A\s*27'),
    ('B 12', r'B\s*12'),
    ('C 4', r'C\s*4'),
    ('D 3', r'D\s*3'),
]


def check_text(text: str) -> list[str]:
    """对切片文本跑全部静态闸，返回缺项清单（空 = PASS）。"""
    missing: list[str] = []

    # 2. 37 条判据编号
    for code in CRITERIA:
        if not re.search(rf'\b{re.escape(code)}\b', text):
            missing.append(f'判据编号缺失：{code}')

    # 3. 46 条分组计数
    for label, pat in GROUP_COUNTS:
        if not re.search(pat, text):
            missing.append(f'分组计数缺失：{label}')
    if '46' not in text:
        missing.append('分组总数缺失：46')

    # 4. 五帝五神 10 名
    for name, pat in DEITY_NAMES:
        if not re.search(pat, text):
            missing.append(f'五帝五神名缺失：{name}')

    # 5. 三项条件闸门（选型 §1.3）
    g1 = ('规则变更' in text and ('deity' in text or '18 类' in text or '第 18' in text))
    if not g1:
        missing.append('G1 闸门缺失：deity 第 18 类作为已登记规则变更单列')

    g2 = (
        'F-74' in text
        and ('冻结契约裁决' in text or '契约裁决' in text)
        and 'D16-名物库' in text
        and '判据三-1' in text
        and ('不得擅加' in text or '未裁决' in text or '擅加枚举' in text)
    )
    if not g2:
        missing.append('G2 闸门缺失：冻结契约裁决 + D16 锚点卡 + 判据三-1 + 未裁决禁擅加枚举')

    g3 = (
        '待拍板' in text
        and ('回填' in text or '不擅定' in text)
        and ('类别名' in text or 'schema' in text or 'wire' in text)
    )
    if not g3:
        missing.append('G3 闸门缺失：wire 类别名 / schema 终名待拍板回填，不擅定终名')

    # 6. 双向闭环
    if not ('正向' in text and '神仙卡' in text):
        missing.append('正向闭环缺失：锚点 → 神仙卡')
    if not ('反向' in text and 'phase=cosmo' in text and 'deityId' in text):
        missing.append('反向闭环缺失：phase=cosmo + deityId 回道相')

    # 7. 唯一映射源
    unique = (
        '唯一映射源' in text
        and ('双表' in text or '双轨' in text or '按 id 引用' in text
             or '只读引用' in text or '一份' in text)
    )
    if not unique:
        missing.append('唯一映射源缺失：字段仅 deity 表一份，cosmo 侧按 id 只读引用')

    # 8. 三类消歧
    if not all(k in text for k in ['后土', '土地', '东君', '消歧']):
        missing.append('三类消歧缺失：后土 / 土地 / 东君 分立互参')

    # 9. 禁灵验红线
    if not re.search(r'禁表述红线|红线|禁词|不占验|不占卦|占验', text):
        missing.append('禁灵验红线句缺失')
    for lineno, line in enumerate(text.splitlines(), 1):
        for word in FORBIDDEN_WORDS:
            if word in line and not SAFE_CONTEXT.search(line):
                missing.append(
                    f'禁词「{word}」出现在非禁令语境（第 {lineno} 行）：{line.strip()[:40]}'
                )
                break

    # 10. 未验证项不写成已实现（否定规则句本身不算混写）
    unverified_mark = re.compile(r'未验证|待核|🟢黄')
    done_mark = re.compile(r'已实现|已验证通过|已完成')
    # 安全否定短语：规则声明「不写成已实现」一类，禁止据此判红。
    safe_done = re.compile(
        r'不写成已实现|未写成已实现|不得写成已实现|不记为已实现|不标为已实现'
        r'|非已实现|不写成已验证|不得记为已实现'
    )
    if not unverified_mark.search(text):
        missing.append('未验证项标注缺失：未验证 / 待核 / 🟢黄')
    for lineno, line in enumerate(text.splitlines(), 1):
        if (unverified_mark.search(line) and done_mark.search(line)
                and not safe_done.search(line)):
            missing.append(f'未验证项被写成已实现（第 {lineno} 行）：{line.strip()[:40]}')

    return missing


def resolve_slice(root: pathlib.Path, explicit: str | None) -> pathlib.Path:
    if explicit:
        return pathlib.Path(explicit)
    return root / DEFAULT_REL


def selftest() -> int:
    """内存夹具自测：全齐 → 无缺项；空文本 → 有缺项。不写任何文件。"""
    ok = True
    fixture = build_fixture()
    missing = check_text(fixture)
    if missing:
        ok = False
        print('  SELFTEST FAIL 全齐夹具仍报缺项：')
        for item in missing:
            print('    - ' + item)
    if not check_text(''):
        ok = False
        print('  SELFTEST FAIL 空文本未报缺项')
    print('SELFTEST: ' + ('PASS（全齐夹具绿 / 空文本红）' if ok else 'FAIL'))
    return 0 if ok else 1


def build_fixture() -> str:
    """构造一份覆盖全部静态闸的切片文本（仅自测用，不落 docs）。"""
    codes = '\n'.join(f'- {code}：夹具断言。' for code in CRITERIA)
    return f"""# 切片-27 · 国学宇宙观层（夹具）

## 判据
{codes}

## 神仙体系入库
一期 46 条：A 27 / B 12 / C 4 / D 3。
五帝五神：大皞、炎帝、黄帝、少皞、颛顼、句芒、祝融、后土、蓐收、玄冥。

## 三项条件闸门
G1：词条侧 17 类不动；deity 第 18 类作为已登记规则变更单列。
G2：派单硬门禁——先过 F-74 冻结契约裁决，同步 docs/锚点/D16-名物库.md 与判据三-1；未裁决前不得擅加枚举。
G3：wire 类别名 / schema 终名待拍板回填，不擅定终名。

## 双向闭环
正向：锚点 → 神仙卡。
反向：神仙卡「观」带 phase=cosmo + deityId 回道相。

## 唯一映射源
神名 / 体系 / 职司 / 出处 / 从属仅 deity 表一份，cosmo 侧按 id 只读引用，禁双表双轨。

## 三类消歧
后土、土地、东君三组同名分立互参，消歧标注非空。

## 禁表述红线
禁词扫描：吉凶、祈福、保佑、灵验、应验、禳祷、签运、赐福、禁忌、供奉、香火、显灵、降祸，正文零命中。

## 未验证项
附录二未验证项保持 🟢黄 / 待核 标注，回填前不写成已实现。
"""


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description='N-020 切片-27 只读静态验收闸')
    parser.add_argument('--root', default=str(ROOT), help='夹具 / 仓库根目录')
    parser.add_argument('--slice', default=None, help='切片文件显式路径')
    parser.add_argument('--selftest', action='store_true', help='内存夹具自测')
    args = parser.parse_args(argv)

    if args.selftest:
        return selftest()

    root = pathlib.Path(args.root)
    slice_path = resolve_slice(root, args.slice)

    if not slice_path.is_file():
        try:
            rel = slice_path.relative_to(root)
        except ValueError:
            rel = slice_path
        print(f'N020-SLICE: FAIL（切片未落盘：{rel}）')
        return 1

    text = slice_path.read_text(encoding='utf-8')
    missing = check_text(text)
    if missing:
        print(f'N020-SLICE: FAIL（缺项 {len(missing)} 条）')
        for item in missing:
            print('  - ' + item)
        return 1

    print('N020-SLICE: PASS（37 判据 / 46 分组 A27·B12·C4·D3 / 五帝五神 10 名 / '
          '三闸门 / 双向闭环 / 唯一映射源 / 三类消歧 / 禁灵验红线 / 未验证标注 齐）')
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
