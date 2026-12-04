#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""器用类名物表回源 / 归类校验（只读、纯标准库、可复跑）。

口径见 verify_entity_common.py：锚点回源、name 子串、域内白名单、
主表无 other、无单字互训、规则归类一致。

用法：
  python3 data_scripts/verify-entity-implement.py
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from verify_entity_common import run  # noqa: E402

if __name__ == "__main__":
    sys.exit(run("implement", "器用类", 200))
