#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
图标 13 域命名契约校验器（纯 Python3 标准库，无三方依赖，可在 CI 中运行）。

本校验只判命名与数量，不做重命名，重命名需配套引用替换：
  本脚本不会改名、删除、移动任何图标；发现违规后，由后续专门批次连同
  源码 / 布局 / 菜单 / 清单中的引用一起替换，严禁在未改引用的前提下单独改名。

扫描范围：app/src/main/res 下七个 density drawable 目录中的全部 `ic_*.xml`：
  drawable / drawable-hdpi / drawable-mdpi / drawable-nodpi /
  drawable-xhdpi / drawable-xxhdpi / drawable-xxxhdpi
  （mipmap 下的启动器图标受 Android 平台命名约定约束，不在本校验范围，
    契约文档中将其登记为 brand 域豁免项。）

命名契约：`ic_<域>_<语义>[_<变体>].xml`
  - 域（domain）：必须落在下方 DOMAINS 的 13 个语义域内；
  - 语义（semantic）：小写字母 / 数字 / 下划线，见名知义；
  - 变体（variant）：只允许 `fill`（实心）、`off`（关闭态）、`sm`（小尺寸）。

输出三类：
  ERR  命名不符合 `ic_<13域>_...` 契约（域非法 / 变体非法 / 命名片段缺失）；
  WARN 数量超契约基线（总量 > 77）、或疑似重复语义（同语义不同名）；
  INFO 扫描统计（总量、分域计数、分目录计数）。

退出码：有任意 ERR 返回 1，否则返回 0；WARN 不影响退出码。

用法：
  python3 data_scripts/check-icon-domains.py             # 校验仓库本体
  python3 data_scripts/check-icon-domains.py --root DIR # 指定资源根（selftest 用）
  python3 data_scripts/check-icon-domains.py --selftest# 临时目录造样本自证三态
"""

import argparse
import os
import re
import shutil
import sys
import tempfile

# 契约基线：受控图标集数量上限。存量为历史盘点值，超限时新图标必须先归域、
# 优先复用同域已有图标，不得直接新增。
QUOTA_TOTAL = 77

# 七个被扫描的 drawable 目录（相对 res 根）。
RES_DIRS = (
    "drawable",
    "drawable-hdpi",
    "drawable-mdpi",
    "drawable-nodpi",
    "drawable-xhdpi",
    "drawable-xxhdpi",
    "drawable-xxxhdpi",
)

# 13 个语义域：键为前缀，值为域中文名与职责说明（与 docs/契约-图标13域-20261209.md 对齐）。
DOMAINS = {
    "nav":     "导航与通用控件",
    "shelf":   "书架与书目",
    "read":    "阅读与批注",
    "search":  "搜索与查找替换",
    "map":     "地图与地球",
    "sand":    "沙盘与模拟回放",
    "astro":   "天象星宿（预留域）",
    "data":    "数据与传输",
    "audio":   "朗读与音频",
    "setting": "设置与偏好",
    "state":   "状态反馈",
    "brand":   "品牌与启动器",
    "misc":    "杂项与通用工具",
}

# 允许的命名变体后缀。
VARIANTS = ("fill", "off", "sm")

# 文件名：ic_<域>_<语义>[_<变体>].xml。
# 语义片段允许小写字母 / 数字 / 下划线；变体只能取白名单三者之一。
_NAME_RE = re.compile(
    r"^ic_(?P<domain>[a-z][a-z0-9]*)_(?P<sem>[a-z0-9_]+?)"
    r"(?:_(?P<variant>fill|off|sm))?\.xml$"
)

# 语义内部归一化：压缩连续下划线、去掉尾部状态类词，供重复语义比对。
_VARIANT_TOKENS = {"fill", "off", "sm"}


def parse_name(filename):
    """解析图标文件名。

    返回 (domain, semantic, variant, error)；error 为 None 表示命名合规，
    否则为中文违规原因。domain/semantic/variant 在不合规时可能为 None。
    """
    match = _NAME_RE.match(filename)
    if not match:
        # 区分常见错因，给出可读 ERR 原因。
        if not filename.startswith("ic_"):
            return None, None, None, "缺少 ic_ 前缀"
        if not filename.endswith(".xml"):
            return None, None, None, "非 xml 矢量资源（本契约仅覆盖 vector xml）"
        body = filename[:-4]
        parts = body.split("_")
        if len(parts) < 3:
            return None, None, None, "命名片段不足，应为 ic_<域>_<语义>[_<变体>].xml"
        return None, None, None, "域 / 语义 / 变体片段不符合契约"

    domain = match.group("domain")
    sem = match.group("sem")
    variant = match.group("variant")

    if domain not in DOMAINS:
        return domain, sem, variant, "域前缀 `%s` 不在 13 域清单内" % domain
    if not sem.strip("_"):
        return domain, sem, variant, "语义片段为空"
    if variant is not None and variant not in _VARIANT_TOKENS:
        return domain, sem, variant, "变体 `%s` 不在白名单 %s 内" % (variant, VARIANTS)
    return domain, sem, variant, None


def semantic_key(semantic, variant):
    """归一化语义键：去掉变体后缀，折叠重复下划线，用于跨名重复语义比对。"""
    tokens = [t for t in semantic.split("_") if t]
    tokens = [t for t in tokens if t not in _VARIANT_TOKENS]
    return "_".join(tokens)


def scan(res_root):
    """扫描 res 根下七个 drawable 目录，返回 (errors, warnings, info)。"""
    errors = []
    warnings = []
    infos = []

    files_by_dir = {}
    all_files = []
    for dir_name in RES_DIRS:
        dir_path = os.path.join(res_root, dir_name)
        if not os.path.isdir(dir_path):
            continue
        names = sorted(
            n for n in os.listdir(dir_path)
            if n.startswith("ic_") and n.endswith(".xml")
        )
        files_by_dir[dir_name] = names
        all_files.extend(os.path.join(dir_name, n) for n in names)

    total = len(all_files)
    infos.append("扫描图标总数：%d（七个 drawable 目录）" % total)
    for dir_name, names in files_by_dir.items():
        infos.append("  %s：%d" % (dir_name, len(names)))

    by_domain = {d: 0 for d in DOMAINS}
    sem_groups = {}  # 归一化语义键 -> [文件名]

    for rel_path in all_files:
        dir_name, filename = os.path.split(rel_path)
        domain, sem, variant, err = parse_name(filename)
        if err is not None:
            errors.append("%s :: %s" % (rel_path, err))
            continue
        by_domain[domain] += 1
        key = semantic_key(sem, variant)
        sem_groups.setdefault(key, []).append(filename)

    for domain, count in by_domain.items():
        infos.append("  域 %s（%s）：%d" % (domain, DOMAINS[domain], count))

    # WARN 1：总量超契约基线。
    if total > QUOTA_TOTAL:
        warnings.append("图标总量 %d 超契约基线 %d；新增前必须先归域、复用同域已有图标"
                        % (total, QUOTA_TOTAL))

    # WARN 2：疑似重复语义——同一归一化语义键对应多个不同文件名。
    for key, names in sorted(sem_groups.items()):
        distinct = sorted(set(names))
        if len(distinct) > 1:
            warnings.append("疑似重复语义 `%s`：%s" % (key, "、".join(distinct)))

    return errors, warnings, infos


def run(res_root):
    errors, warnings, infos = scan(res_root)
    for info in infos:
        print("INFO: " + info)
    for warn in warnings:
        print("WARN: " + warn)
    for err in errors:
        print("ERR: " + err)
    return 1 if errors else 0


def _write_dummy_icon(dir_path, filename, body=b"<vector />"):
    with open(os.path.join(dir_path, filename), "wb") as f:
        f.write(body)


def selftest():
    """临时目录造三组样本，自证三态：全合规 0 / 域非法 1 / 超基线 0 且 WARN。"""
    tmp = tempfile.mkdtemp(prefix="icon-domains-selftest-")
    failures = []
    try:
        # 样本 A：全合规三枚图标，期望退出码 0、无 ERR。
        root_a = os.path.join(tmp, "a")
        dir_a = os.path.join(root_a, "drawable")
        os.makedirs(dir_a)
        for name in ("ic_nav_back.xml", "ic_shelf_book.xml", "ic_search_query.xml"):
            _write_dummy_icon(dir_a, name)
        code_a = run(root_a)
        if code_a != 0:
            failures.append("样本 A 期望退出码 0，实际 %d" % code_a)

        # 样本 B：域外前缀一枚，期望退出码 1、出现 ERR。
        root_b = os.path.join(tmp, "b")
        dir_b = os.path.join(root_b, "drawable")
        os.makedirs(dir_b)
        _write_dummy_icon(dir_b, "ic_nav_back.xml")
        _write_dummy_icon(dir_b, "ic_foo_bar.xml")
        code_b = run(root_b)
        if code_b != 1:
            failures.append("样本 B 期望退出码 1，实际 %d" % code_b)

        # 样本 C：78 枚合规图标超基线，期望退出码 0、打印超限 WARN。
        root_c = os.path.join(tmp, "c")
        dir_c = os.path.join(root_c, "drawable")
        os.makedirs(dir_c)
        for i in range(QUOTA_TOTAL + 1):
            _write_dummy_icon(dir_c, "ic_misc_tool_%02d.xml" % i)
        warnings_c = []
        old_stdout = sys.stdout

        class _Capture:
            def write(self, text):
                warnings_c.append(text)

            def flush(self):
                pass

        sys.stdout = _Capture()
        try:
            code_c = run(root_c)
        finally:
            sys.stdout = old_stdout
        if code_c != 0:
            failures.append("样本 C 期望退出码 0，实际 %d" % code_c)
        if not any("超契约基线" in line for line in warnings_c):
            failures.append("样本 C 未打印超基线 WARN")

        if failures:
            for item in failures:
                print("SELFTEST FAIL: " + item)
            return 1
        print("SELFTEST PASS：全合规 0 / 域非法 1 / 超基线 0 且 WARN，三态自证通过")
        return 0
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv=None):
    parser = argparse.ArgumentParser(description="图标 13 域命名契约校验器")
    parser.add_argument("--root", help="res 所在仓库根目录（默认取脚本上级目录）")
    parser.add_argument("--selftest", action="store_true", help="临时目录造样本自证三态")
    args = parser.parse_args(argv)

    if args.selftest:
        return selftest()

    if args.root:
        res_root = os.path.join(args.root, "app", "src", "main", "res")
    else:
        script_dir = os.path.dirname(os.path.abspath(__file__))
        repo_root = os.path.dirname(script_dir)
        res_root = os.path.join(repo_root, "app", "src", "main", "res")
    if not os.path.isdir(res_root):
        print("ERR: 找不到资源目录 %s" % res_root)
        return 1
    return run(res_root)


if __name__ == "__main__":
    sys.exit(main())
