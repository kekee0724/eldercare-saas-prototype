#!/usr/bin/env python3
"""从 Gemini 定版图标派生各密度 mipmap 与下载页展示图（安伴健康 / 安伴管家）。"""
import os
from PIL import Image

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

APPS = [
    ("anban-health-icon-gemini.jpg", "android-bp-simulator/app/src/main/res", "anban-health-icon.png"),
    ("anban-guanjia-icon-gemini.jpg", "android-admin/app/src/main/res", "anban-guanjia-icon.png"),
]
DENSITIES = [("mipmap-mdpi", 48), ("mipmap-hdpi", 72), ("mipmap-xhdpi", 96),
             ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)]

for src_name, res_rel, download_name in APPS:
    src = os.path.join(REPO, "docs/design", src_name)
    orig = Image.open(src).convert("RGB")
    assert orig.size == (1024, 1024), (src, orig.size)
    bg = orig.getpixel((100, 100))
    flat = orig.copy()
    px = flat.load()
    for y in range(1024):
        for x in range(1024):
            r, g, b = px[x, y]
            if r > 235 and g > 235 and b > 235:
                px[x, y] = bg
    for folder, size in DENSITIES:
        out = os.path.join(REPO, res_rel, folder, "ic_launcher.png")
        os.makedirs(os.path.dirname(out), exist_ok=True)
        flat.resize((size, size), Image.LANCZOS).save(out)
        print("生成:", out, size)
    # drawable-nodpi 品牌图（屏幕内页头使用）
    brand = os.path.join(REPO, res_rel, "drawable-nodpi", "anban_brand_mark.png")
    os.makedirs(os.path.dirname(brand), exist_ok=True)
    flat.resize((192, 192), Image.LANCZOS).save(brand)
    print("生成:", brand)
    # 下载页展示图
    dl = os.path.join(REPO, "deploy/download", download_name)
    flat.resize((192, 192), Image.LANCZOS).save(dl)
    print("生成:", dl, "bg=", bg)
