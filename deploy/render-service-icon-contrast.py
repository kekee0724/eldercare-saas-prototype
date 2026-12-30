#!/usr/bin/env python3
"""安伴服务图标加深对比版：保留 Gemini 定版构图与屋檐+双人字形，加深主色、加粗笔画、圆角外浅描边。

输入：docs/design/anban-family-icon-gemini.jpg（小乐定版 Gemini 图，不作修改）
输出：
  docs/design/anban-service-icon-contrast-1024.png / -512.png / -192.png
  deploy/download/anban-service-icon.png（下载页展示图）
  frontend-uniapp/src/static/anban-service-icon.png（App 内与 H5 品牌图）
  frontend-uniapp/android-shell/app/src/main/res/mipmap-*dpi/ic_launcher.png
  frontend-uniapp/android-shell/app/src/main/res/drawable/anban_family_foreground.png
  docs/screenshots/service-icon-contrast-20261231/new-vs-old-icon.png（新旧图标对照图，渲染稿）
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

REPO = Path(__file__).resolve().parent.parent
DESIGN = REPO / "docs/design"
SHELL = REPO / "frontend-uniapp/android-shell/app/src/main/res"
SHOTS = REPO / "docs/screenshots/service-icon-contrast-20261231"
SRC = DESIGN / "anban-family-icon-gemini.jpg"

BG_TARGET = (11, 110, 96)       # #0B6E60 加深饱和主色
OUTLINE = (5, 62, 54)           # #053E36 暗青描边（浅色背景勾勒字形）
RIM = (207, 237, 230)           # #CFEDE6 圆角浅描边（深色桌面勾勒图标轮廓）
WHITE = (255, 255, 255)
LIGHT_BG = (244, 247, 246)
DARK_BG = (27, 43, 42)
FONT_ZH = "/System/Library/Fonts/STHeiti Medium.ttc"


def luminance(c):
    def ch(v):
        v = v / 255.0
        return v / 12.92 if v <= 0.03928 else ((v + 0.055) / 1.055) ** 2.4
    r, g, b = (ch(x) for x in c)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(a, b):
    x, y = sorted([luminance(a), luminance(b)], reverse=True)
    return (x + 0.05) / (y + 0.05)


def is_white_glyph(rgb):
    r, g, b = rgb
    return r > 205 and g > 205 and b > 205 and max(r, g, b) - min(r, g, b) < 45


def build():
    orig = Image.open(SRC).convert("RGB")
    assert orig.size == (1024, 1024), orig.size
    px = orig.load()
    bg_sample = px[100, 100]

    # 圆角几何 mask（与 Gemini 定版圆角一致），圆角外透明避免浅/深色桌面出现白角
    rounded = Image.new("L", (1024, 1024), 0)
    ImageDraw.Draw(rounded).rounded_rectangle((0, 0, 1023, 1023), radius=224, fill=255)
    rim = Image.new("L", (1024, 1024), 0)
    ImageDraw.Draw(rim).rounded_rectangle((0, 0, 1023, 1023), radius=224, outline=255, width=10)

    shaded = Image.new("RGB", (1024, 1024))
    sp = shaded.load()
    for y in range(1024):
        for x in range(1024):
            r, g, b = px[x, y]
            if is_white_glyph((r, g, b)):
                sp[x, y] = BG_TARGET
                continue
            delta = ((r - bg_sample[0]) * 0.45, (g - bg_sample[1]) * 0.45, (b - bg_sample[2]) * 0.45)
            sp[x, y] = tuple(max(0, min(255, int(BG_TARGET[i] + delta[i]))) for i in range(3))

    # 仅取圆角内的中央白色字形 → 膨胀加粗（+20px @1024，约 48px 密度 +1px）
    mask = Image.new("L", (1024, 1024), 0)
    mp = mask.load()
    for y in range(1024):
        for x in range(1024):
            if is_white_glyph(px[x, y]) and 180 < x < 844 and 150 < y < 900:
                mp[x, y] = 255
    thick = mask.filter(ImageFilter.MaxFilter(21))
    halo = thick.filter(ImageFilter.MaxFilter(17))

    out = shaded.copy()
    out.paste(OUTLINE, (0, 0), halo)
    out.paste(WHITE, (0, 0), thick)
    out.paste(RIM, (0, 0), rim)
    rgba = out.convert("RGBA")
    rgba.putalpha(rounded)

    def save(img, path, size):
        path.parent.mkdir(parents=True, exist_ok=True)
        img.resize((size, size), Image.LANCZOS).save(path)

    for size in (1024, 512, 192):
        save(rgba, DESIGN / f"anban-service-icon-contrast-{size}.png", size)
    save(rgba, REPO / "deploy/download/anban-service-icon.png", 192)
    save(rgba, REPO / "frontend-uniapp/src/static/anban-service-icon.png", 192)

    for folder, size in [("mipmap-mdpi", 48), ("mipmap-hdpi", 72), ("mipmap-xhdpi", 96),
                         ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)]:
        save(rgba, SHELL / folder / "ic_launcher.png", size)
    fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
    fg.paste(rgba.resize((288, 288), Image.LANCZOS), (72, 72))
    fg.save(SHELL / "drawable/anban_family_foreground.png")

    bg_xml = SHELL / "drawable/ic_launcher_background.xml"
    bg_xml.write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">\n'
        '    <solid android:color="#0B6E60" />\n'
        '</shape>\n', 'utf8')

    # 新旧图标对照图：中英分行，不混排；浅色/深色桌面背景 + 小尺寸可辨度
    SHOTS.mkdir(parents=True, exist_ok=True)
    canvas = Image.new("RGB", (1200, 920), LIGHT_BG)
    d = ImageDraw.Draw(canvas)
    f_title = ImageFont.truetype(FONT_ZH, 22)
    f_en = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 18)
    f_sub = ImageFont.truetype(FONT_ZH, 15)
    f_small = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 14)

    d.text((40, 20), "安伴服务图标 · 加深对比新旧对照（渲染稿）", font=f_title, fill="#0F172A")
    d.text((40, 48), "Anban Service Icon - Contrast Enhancement (rendered comparison)", font=f_en, fill="#475569")
    d.text((40, 74), "保留 Gemini 定版构图与屋檐双人字形；加深主色、加粗笔画、增加暗边与浅色圆角描边", font=f_sub, fill="#475569")
    d.text((40, 96), "Gemini composition and glyph preserved; deeper teal, bolder strokes, dark edge and light rim", font=f_small, fill="#475569")

    old_rgba = orig.convert("RGBA")
    old_rgba.putalpha(rounded)
    for rect, bg, label, tint in [
        ((40, 130, 320, 420), LIGHT_BG, "原版 / Before", "#0F172A"),
        ((360, 130, 640, 420), DARK_BG, "加深版 / After", "#FFFFFF"),
        ((680, 130, 1160, 420), (255, 255, 255), "主色与对比度 / Contrast", "#0F172A"),
    ]:
        d.rectangle(rect, fill=bg, outline="#CBD5E1", width=2)
        d.text((rect[0] + 20, rect[1] + 12), label, font=f_sub, fill=tint)
    canvas.paste(old_rgba.resize((220, 220), Image.LANCZOS), (70, 175))
    canvas.paste(rgba.resize((220, 220), Image.LANCZOS), (390, 175))
    d.text((70, 398), "Old #%02X%02X%02X · %.2f:1" % (*bg_sample, contrast(WHITE, bg_sample)), font=f_small, fill="#475569")
    d.text((390, 398), "New #%02X%02X%02X · %.2f:1" % (*BG_TARGET, contrast(WHITE, BG_TARGET)), font=f_small, fill="#5EEAD4")
    d.text((705, 190), "Glyph white vs background", font=f_en, fill="#0F172A")
    d.text((705, 220), "%.2f:1  →  %.2f:1" % (contrast(WHITE, bg_sample), contrast(WHITE, BG_TARGET)),
           font=f_title, fill="#0F766E")
    d.text((705, 270), "New teal vs light desktop: %.2f:1" % contrast(BG_TARGET, LIGHT_BG),
           font=f_small, fill="#475569")
    d.text((705, 296), "Light rim vs dark desktop: %.2f:1" % contrast(RIM, DARK_BG),
           font=f_small, fill="#475569")
    d.text((705, 336), "Bold stroke: +20px @1024 (+1px @48)", font=f_small, fill="#475569")

    d.text((40, 445), "小尺寸清晰度 / Small-size legibility (48 / 72 / 96 px)", font=f_sub, fill="#0F172A")
    for row, bg in enumerate((LIGHT_BG, DARK_BG)):
        y = 480 + row * 195
        d.rectangle((40, y, 1160, y + 175), fill=bg, outline="#CBD5E1", width=2)
        d.text((60, y + 12), "浅色桌面背景 / Light background" if row == 0 else "深色桌面背景 / Dark background",
               font=f_sub, fill="#0F172A" if row == 0 else "#FFFFFF")
        for i, s in enumerate((48, 72, 96)):
            x = 320 + i * 270
            canvas.paste(old_rgba.resize((s, s), Image.LANCZOS), (x, y + 46), old_rgba.resize((s, s), Image.LANCZOS))
            canvas.paste(rgba.resize((s, s), Image.LANCZOS), (x + 120, y + 46), rgba.resize((s, s), Image.LANCZOS))
            d.text((x, y + 150), f"Old {s}px", font=f_small, fill="#475569" if row == 0 else "#CBD5E1")
            d.text((x + 120, y + 150), f"New {s}px", font=f_small, fill="#0F766E" if row == 0 else "#5EEAD4")

    d.text((40, 878), "由 Gemini 定版图派生渲染对照，非真机实拍", font=f_sub, fill="#64748B")
    d.text((640, 880), "Rendered from Gemini final artwork, not a device capture", font=f_small, fill="#64748B")
    canvas.save(SHOTS / "new-vs-old-icon.png")
    print("原主色:", bg_sample, "新主色:", BG_TARGET)
    print("白色字形对主色对比度: %.2f:1 → %.2f:1" % (contrast(WHITE, bg_sample), contrast(WHITE, BG_TARGET)))
    print("新主色对浅色背景 %.2f:1 / 浅描边对深色背景 %.2f:1" % (contrast(BG_TARGET, LIGHT_BG), contrast(RIM, DARK_BG)))
    print("对照图:", SHOTS / "new-vs-old-icon.png")


if __name__ == "__main__":
    build()
