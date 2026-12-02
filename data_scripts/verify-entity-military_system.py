#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""兵制制度实体表回源 / 归类校验（只读、纯标准库、可复跑）。

口径见 verify_entity_common.py：锚点回源、name 子串、域内白名单、
主表无 other、规则归类一致。

用法：
  python3 data_scripts/verify-entity-military_system.py
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from verify_entity_common import run  # noqa: E402

if __name__ == "__main__":
    sys.exit(run("military_system", "兵制类", 250))
