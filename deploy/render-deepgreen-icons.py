#!/usr/bin/env python3
"""四端 App 图标深绿高对比重制（#0B6E60 深绿底 + 白色字形/图形）。

背景与缺陷（2026-12-31 图标修复）：
  - deploy/render-gemini-icons.py 把接近纯白的像素替换成背景色，而 Gemini 定版图里
    字形本身是白色，结果把「安伴健康」「安伴管家」的白色字形抹掉，只剩 1.18:1 的淡轮廓。
  - deploy/render-anban-icon.mjs 对自适应前景做了同样的白色→背景色替换，安伴自适应
    前景 432px 也变成青绿底淡轮廓（实测 1.22:1），且背景仍是亮青绿 #14A288。
  - 健康 mipmap-anydpi-v26 为空目录、管家没有 anydpi 目录，均缺少 Android 8+ 自适应图标。
  - 官网 favicon 与下载页 192 图标仍是亮青绿原图（白字对比 3.0:1）。

本脚本以 Gemini 定版原图（1024×1024，不作修改）为来源，按亮度把青绿底映射到深绿
#0B6E60、白色字形保持白色，圆角外透明；输出母版（1024/512/192）、各密度 mipmap、
品牌图、Android 自适应图标前景/背景与 XML、官网与下载页 192 图标与 favicon。
安伴固定使用 Gemini 横排屋檐定版 anban-icon-gemini-horizontal-eave.jpg，不触碰旧 Grok 竖排版。

用法：python3 deploy/render-deepgreen-icons.py
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

REPO = Path(__file__).resolve().parent.parent
DESIGN = REPO / "docs/design"

DEEPGREEN = (11, 110, 96)      # #0B6E60
WHITE = (255, 255, 255)
DENSITIES = [("mipmap-mdpi", 48), ("mipmap-hdpi", 72), ("mipmap-xhdpi", 96),
             ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)]

# 源图四角白底圆角半径（1024 画布实测：y=0 处首个非白像素 x≈182，拟合半径≈210）
RADIUS = 210
SS = 4  # 圆角遮罩超采样倍数

ICON_BG_XML = (
    '<?xml version="1.0" encoding="utf-8"?>\n'
    '<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">\n'
    '    <solid android:color="#0B6E60" />\n'
    '</shape>\n'
)
ICON_FG_XML = (
    '<?xml version="1.0" encoding="utf-8"?>\n'
    '<bitmap xmlns:android="http://schemas.android.com/apk/res/android"\n'
    '    android:src="@drawable/anban_icon_foreground"\n'
    '    android:gravity="center" />\n'
)
ADAPTIVE_XML = (
    '<?xml version="1.0" encoding="utf-8"?>\n'
    '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
    '    <background android:drawable="@drawable/ic_launcher_background" />\n'
    '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
    '</adaptive-icon>\n'
)

APPS = [
    dict(key="anban", src="anban-icon-gemini-horizontal-eave.jpg", prefix="anban-icon",
         res="android-robot/app/src/main/res", download="deploy/download/anban-icon.png",
         brand=True, foreground=True, web_favicon=True),
    dict(key="health", src="anban-health-icon-gemini.jpg", prefix="anban-health-icon",
         res="android-bp-simulator/app/src/main/res", download="deploy/download/anban-health-icon.png",
         brand=True, foreground=True, web_favicon=False),
    dict(key="admin", src="anban-guanjia-icon-gemini.jpg", prefix="anban-guanjia-icon",
         res="android-admin/app/src/main/res", download="deploy/download/anban-guanjia-icon.png",
         brand=True, foreground=True, web_favicon=False),
]


def rounded_mask(size: int, radius: int) -> Image.Image:
    """超采样圆角矩形 alpha 遮罩（圆角外透明，边缘平滑）。"""
    w = size * SS
    r = radius * SS
    m = Image.new("L", (w, w), 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, w - 1, w - 1), radius=r, fill=255)
    return m.resize((size, size), Image.LANCZOS)


def derive_deepgreen(src: Path, radius: int = RADIUS) -> Image.Image:
    """亮度映射：青绿底→#0B6E60，白色字形保持白色，圆角外透明。"""
    orig = Image.open(src).convert("RGB")
    assert orig.size == (1024, 1024), (src, orig.size)
    arr = np.asarray(orig).astype(np.float32)
    lum = 0.2126 * arr[:, :, 0] + 0.7152 * arr[:, :, 1] + 0.0722 * arr[:, :, 2]
    # 背景亮度取非白像素（白字形/白角之外）的中位数，源图存在轻微 JPEG 噪声与渐变
    nonwhite = lum[lum < 230]
    bg_lum = float(np.median(nonwhite))
    t = (lum - bg_lum) / (255.0 - bg_lum)
    # 抑制背景噪声（±3 亮度），保留字形抗锯齿过渡
    t = np.clip((t - 0.06) / 0.94, 0.0, 1.0)
    t = t[:, :, None]
    bg = np.array(DEEPGREEN, dtype=np.float32)[None, None, :]
    fg = np.array(WHITE, dtype=np.float32)[None, None, :]
    out_rgb = (bg * (1.0 - t) + fg * t).round().clip(0, 255).astype(np.uint8)
    rgba = Image.fromarray(out_rgb, "RGB").convert("RGBA")
    rgba.putalpha(rounded_mask(1024, radius))
    return rgba


def save_png(img: Image.Image, path: Path, size: int):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.resize((size, size), Image.LANCZOS).save(path, optimize=True)


def write_text(path: Path, text: str):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")


def foreground_canvas(master: Image.Image) -> Image.Image:
    """自适应前景：1024 画布，中央 683×683 图标（2/3，落在 66dp 安全区），四角透明。"""
    canvas = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
    inner = master.resize((683, 683), Image.LANCZOS)
    canvas.alpha_composite(inner, (170, 170))
    return canvas


def build():
    report = []
    for app in APPS:
        src = DESIGN / app["src"]
        master = derive_deepgreen(src)
        prefix = app["prefix"]
        # 设计母版（源 >= 1024px）
        save_png(master, DESIGN / f"{prefix}-deepgreen-1024.png", 1024)
        save_png(master, DESIGN / f"{prefix}-deepgreen-512.png", 512)
        save_png(master, DESIGN / f"{prefix}-deepgreen-192.png", 192)
        if app["key"] == "anban":
            # 官网 /design/ 直接引用的定版派生图同步为深绿版
            save_png(master, DESIGN / "anban-icon-512.png", 512)
            save_png(master, DESIGN / "anban-icon-192.png", 192)
        res = REPO / app["res"]
        # 传统各密度 mipmap（Android 8 以下及旧启动器）
        for folder, size in DENSITIES:
            save_png(master, res / folder / "ic_launcher.png", size)
        # 屏幕内品牌图
        if app["brand"]:
            save_png(master, res / "drawable-nodpi" / "anban_brand_mark.png", 192)
        # Android 8+ 自适应图标
        if app["foreground"]:
            write_text(res / "drawable" / "ic_launcher_background.xml", ICON_BG_XML)
            write_text(res / "drawable" / "ic_launcher_foreground.xml", ICON_FG_XML)
            write_text(res / "mipmap-anydpi-v26" / "ic_launcher.xml", ADAPTIVE_XML)
            foreground_canvas(master).save(res / "drawable-nodpi" / "anban_icon_foreground.png", optimize=True)
        # 下载页 192 图标
        save_png(master, REPO / app["download"], 192)
        if app["web_favicon"]:
            # 官网 favicon（192 PNG）+ 多尺寸 ICO
            save_png(master, REPO / "deploy/www/site/favicon.png", 192)
            ico_sizes = [16, 32, 48, 64, 128]
            ico = master.resize((128, 128), Image.LANCZOS)
            for target in [DESIGN / "anban-icon-favicon.ico", REPO / "deploy/www/site/favicon.ico",
                           REPO / "deploy/download/favicon.ico"]:
                target.parent.mkdir(parents=True, exist_ok=True)
                ico.save(target, format="ICO", sizes=[(s, s) for s in ico_sizes])
            # H5 / uni-app 网页品牌图同步深绿版
            save_png(master, REPO / "frontend-uniapp/src/static/anban-icon.png", 192)
        report.append(f"{app['key']}: src={app['src']} -> deepgreen #0B6E60 / white, master 1024px")

    # 安伴服务：沿用已定版深绿对比版（1024 母版），刷新下载页 192 及旧名 family 图标
    svc = Image.open(DESIGN / "anban-service-icon-contrast-1024.png").convert("RGBA")
    assert svc.size == (1024, 1024)
    save_png(svc, REPO / "deploy/download/anban-service-icon.png", 192)
    save_png(svc, REPO / "deploy/download/anban-family-icon.png", 192)
    save_png(svc, REPO / "frontend-uniapp/src/static/anban-service-icon.png", 192)
    report.append("service: src=anban-service-icon-contrast-1024.png (reference #0B6E60 deep green)")

    for line in report:
        print(line)


if __name__ == "__main__":
    build()
