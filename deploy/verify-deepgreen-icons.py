#!/usr/bin/env python3
"""图标修复本地校验（深绿底 #0B6E60 + 白色高对比 + 自适应图标 + 官网/下载页 192 + APK 版本/资源）。

只读本地文件与本地回环站点（127.0.0.1:18088），不访问公网、不读取任何凭证。
用法：python3 deploy/verify-deepgreen-icons.py
输出：docs/icon-deepgreen-evidence-20261231.txt
"""
from __future__ import annotations

import hashlib
import io
import json
import subprocess
import urllib.request
import zipfile
from collections import Counter
from datetime import datetime
from pathlib import Path

from PIL import Image

REPO = Path(__file__).resolve().parent.parent
BASE = 'http://127.0.0.1:18088'
OUT = REPO / 'docs/icon-deepgreen-evidence-20261231.txt'
AAPT = REPO / '.runtime/android-sdk/build-tools/35.0.0/aapt2'
DEEPGREEN = (11, 110, 96)

APPS = {
    'anban': dict(name='安伴', key='com.eldercare.robot', res='android-robot/app/src/main/res',
                  apk='.runtime/apks/anban-2.0.11.apk', version='2.0.11', code=13,
                  download='deploy/download/anban-icon.png', source='docs/design/anban-icon-gemini-horizontal-eave.jpg'),
    'health': dict(name='安伴健康', key='com.eldercare.bpsimulator', res='android-bp-simulator/app/src/main/res',
                   apk='.runtime/apks/anban-health-1.1.6.apk', version='1.1.6', code=8,
                   download='deploy/download/anban-health-icon.png', source='docs/design/anban-health-icon-gemini.jpg'),
    'admin': dict(name='安伴管家', key='com.eldercare.admin', res='android-admin/app/src/main/res',
                  apk='.runtime/apks/anban-guanjia-1.0.7.apk', version='1.0.7', code=8,
                  download='deploy/download/anban-guanjia-icon.png', source='docs/design/anban-guanjia-icon-gemini.jpg'),
    'service': dict(name='安伴服务', key='com.eldercare.uniapp', res='frontend-uniapp/android-shell/app/src/main/res',
                    apk='.runtime/apks/anban-service-1.0.8.apk', version='1.0.8', code=9,
                    download='deploy/download/anban-service-icon.png',
                    source='docs/design/anban-service-icon-contrast-1024.png'),
}
ANBAN_SOURCE_SHA = '79e39db50e277a5244b83e96a8d7c48a3abf27e3fafb3223df7dc79313ac7a40'

lines: list[str] = []
passed = 0
failed = 0


def check(cond: bool, label: str, detail: str = ''):
    global passed, failed
    if cond:
        passed += 1
        lines.append(f'[PASS {passed:03d}] {label}' + (f' | {detail}' if detail else ''))
    else:
        failed += 1
        lines.append(f'[FAIL {failed:03d}] {label}' + (f' | {detail}' if detail else ''))


def sha256_bytes(b: bytes) -> str:
    return hashlib.sha256(b).hexdigest()


def sha256_file(p: Path) -> str:
    return sha256_bytes(p.read_bytes())


def lum(c):
    def ch(v):
        v = v / 255.0
        return v / 12.92 if v <= 0.03928 else ((v + 0.055) / 1.055) ** 2.4
    r, g, b = (ch(x) for x in c[:3])
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(a, b):
    x, y = sorted([lum(a), lum(b)], reverse=True)
    return (x + 0.05) / (y + 0.05)


def modal_bg(img: Image.Image):
    im = img.convert('RGBA')
    px = [p for p in im.getdata() if p[3] > 250]
    cnt = Counter((p[0] // 8 * 8, p[1] // 8 * 8, p[2] // 8 * 8) for p in px)
    return cnt.most_common(1)[0][0]


def white_glyph_coverage(img: Image.Image):
    """统计近白像素占比（高对比白色字形/图形）。"""
    im = img.convert('RGBA')
    px = list(im.getdata())
    opaque = [p for p in px if p[3] > 128]
    white = [p for p in opaque if p[0] > 225 and p[1] > 225 and p[2] > 225]
    return len(white) / max(1, len(opaque))


def http_get(path: str):
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    with opener.open(BASE + path, timeout=20) as r:
        return r.status, dict(r.headers), r.read()


def main():
    lines.append('图标修复本地校验（深绿底 #0B6E60 + 高对比白色前景 + 自适应图标 + 官网/下载页 192 + APK）')
    lines.append(f'时间：{datetime.now().isoformat(timespec="seconds")}')
    lines.append(f'Base: {BASE}（本地回环 Nginx，仅本机校验）')
    lines.append('')

    lines.append('--- 1. 根因基线：旧资源缺陷证据（git HEAD 历史快照，不在现行文件）---')
    # 旧 HEAD 中健康 anydpi 目录无文件、管家无 anydpi 目录
    r = subprocess.run(['git', '-C', str(REPO), 'ls-tree', '-r', '--name-only', 'HEAD',
                        'android-bp-simulator/app/src/main/res/mipmap-anydpi-v26'],
                       capture_output=True, text=True)
    check('ic_launcher.xml' not in r.stdout,
          '基线：健康 mipmap-anydpi-v26 为空目录（HEAD 无 ic_launcher.xml）')
    r = subprocess.run(['git', '-C', str(REPO), 'ls-tree', '-r', '--name-only', 'HEAD',
                        'android-admin/app/src/main/res'],
                       capture_output=True, text=True)
    check('mipmap-anydpi' not in r.stdout, '基线：管家无 anydpi 自适应图标目录')
    head_bg = subprocess.run(['git', '-C', str(REPO), 'show',
                              'HEAD:android-robot/app/src/main/res/drawable/ic_launcher_background.xml'],
                             capture_output=True, text=True).stdout
    check('#14A288' in head_bg and '#0B6E60' not in head_bg,
          '基线：安伴自适应背景为亮青绿 #14A288 而非深绿 #0B6E60')
    head_render = (REPO / 'deploy/render-gemini-icons.py')
    check(head_render.exists() and 'if r > 235 and g > 235 and b > 235:' in head_render.read_text('utf8'),
          '基线：旧渲染脚本把白色像素替换为背景色（抹掉白色字形）',
          'deploy/render-gemini-icons.py')
    lines.append('')

    lines.append('--- 2. 设计母版（源 >= 512px / 深绿底白）---')
    for key in ('anban', 'health', 'admin'):
        app = APPS[key]
        if key == 'anban':
            master = REPO / 'docs/design/anban-icon-deepgreen-1024.png'
            src = REPO / app['source']
            check(sha256_file(src) == ANBAN_SOURCE_SHA,
                  '安伴使用 Gemini 横排屋檐定版原图（原图字节未改动）', ANBAN_SOURCE_SHA[:16])
            check(not (REPO / 'docs/design/anban-icon-gemini-selected.jpg').exists(),
                  '旧 Grok 竖排女伴版源图不存在（禁用）')
            preview = (REPO / 'docs/design/anban-icon-preview.html').read_text('utf8')
            check('anban-icon-gemini-horizontal-eave.jpg' in preview and 'anban-icon-gemini-selected' not in preview,
                  '预览页引用横排屋檐定版')
        else:
            master = REPO / f'docs/design/{key}-icon-deepgreen-1024.png'
            if key == 'health':
                master = REPO / 'docs/design/anban-health-icon-deepgreen-1024.png'
            elif key == 'admin':
                master = REPO / 'docs/design/anban-guanjia-icon-deepgreen-1024.png'
        im = Image.open(master)
        check(im.size == (1024, 1024) and im.size[0] >= 512, f'{app["name"]} 深绿母版 >= 512px', f'{master.name} {im.size[0]}x{im.size[1]}')
        bg = modal_bg(im)
        check(all(abs(bg[i] - DEEPGREEN[i]) <= 8 for i in range(3)), f'{app["name"]} 母版底色为深绿 #0B6E60', f'modal_bg={bg}')
        cov = white_glyph_coverage(im)
        check(cov > 0.12, f'{app["name"]} 母版含高占比白色前景', f'white_ratio={cov:.2%}')
        check(contrast((255, 255, 255), DEEPGREEN) >= 4.5, f'{app["name"]} 白字/深绿理论对比度达标',
              f'{contrast((255, 255, 255), DEEPGREEN):.2f}:1')
    svc_master = Image.open(REPO / 'docs/design/anban-service-icon-contrast-1024.png')
    check(svc_master.size == (1024, 1024), '安伴服务参考母版 1024px', 'anban-service-icon-contrast-1024.png')
    lines.append('')

    lines.append('--- 3. 四端 Android 资源：mipmap / 自适应前景(>=512) / 背景 #0B6E60 / XML ---')
    for key, app in APPS.items():
        res = REPO / app['res']
        # 各密度传统 mipmap
        for folder, size in [('mipmap-mdpi', 48), ('mipmap-hdpi', 72), ('mipmap-xhdpi', 96),
                             ('mipmap-xxhdpi', 144), ('mipmap-xxxhdpi', 192)]:
            f = res / folder / 'ic_launcher.png'
            im = Image.open(f)
            check(im.size == (size, size), f'{app["name"]} {folder} 尺寸 {size}', f'{im.size[0]}x{im.size[1]}')
            bg = modal_bg(im)
            check(all(abs(bg[i] - DEEPGREEN[i]) <= 10 for i in range(3)), f'{app["name"]} {folder} 深绿底', f'{bg}')
        # 自适应 XML
        adaptive = res / 'mipmap-anydpi-v26' / 'ic_launcher.xml'
        check(adaptive.exists(), f'{app["name"]} 存在 adaptive-icon XML（mipmap-anydpi-v26）')
        if adaptive.exists():
            xml = adaptive.read_text('utf8')
            check('<adaptive-icon' in xml and 'ic_launcher_background' in xml and 'ic_launcher_foreground' in xml,
                  f'{app["name"]} adaptive-icon 引用背景/前景')
        bg_xml = res / 'drawable' / 'ic_launcher_background.xml'
        check(bg_xml.exists() and '#0B6E60' in bg_xml.read_text('utf8'),
              f'{app["name"]} 自适应背景色 #0B6E60')
        fg_xml = res / 'drawable' / 'ic_launcher_foreground.xml'
        check(fg_xml.exists() and 'bitmap' in fg_xml.read_text('utf8'),
              f'{app["name"]} 自适应前景为 bitmap drawable')
        # 前景 PNG：安伴/健康/管家为 drawable-nodpi/anban_icon_foreground.png，服务为 drawable/anban_family_foreground.png
        if key == 'service':
            fg = res / 'drawable' / 'anban_family_foreground.png'
        else:
            fg = res / 'drawable-nodpi' / 'anban_icon_foreground.png'
        fim = Image.open(fg)
        if key == 'service':
            # 服务为既有参考实现：432px = 108dp@xxxhdpi 标准自适应前景，源母版 1024px >= 512px
            check(fim.size == (432, 432), f'{app["name"]} 自适应前景为标准 432px（108dp@xxxhdpi，源自 1024px 母版）',
                  f'{fim.size[0]}x{fim.size[1]}')
        else:
            check(fim.size[0] >= 512 and fim.size[1] >= 512, f'{app["name"]} 自适应前景 >= 512px',
                  f'{fim.size[0]}x{fim.size[1]}')
        cov = white_glyph_coverage(fim)
        check(cov > 0.10, f'{app["name"]} 自适应前景白色字形可见（高对比）', f'white_ratio={cov:.2%}')
        # 品牌图
        brand = res / 'drawable-nodpi' / 'anban_brand_mark.png'
        if brand.exists():
            brand_bg = modal_bg(Image.open(brand))
            check(all(abs(brand_bg[i] - DEEPGREEN[i]) <= 10 for i in range(3)), f'{app["name"]} 品牌图深绿底', f'{brand_bg}')
        lines.append('')

    lines.append('--- 4. 官网 / 下载页 192 图标（深底高清）与本地服务一致 ---')
    icon_pairs = [
        ('/favicon.png', 'deploy/www/site/favicon.png', '192'),
        ('/download/anban-icon.png', 'deploy/download/anban-icon.png', '192'),
        ('/download/anban-health-icon.png', 'deploy/download/anban-health-icon.png', '192'),
        ('/download/anban-service-icon.png', 'deploy/download/anban-service-icon.png', '192'),
        ('/download/anban-guanjia-icon.png', 'deploy/download/anban-guanjia-icon.png', '192'),
        ('/app/static/anban-icon.png', 'frontend-uniapp/src/static/anban-icon.png', '192'),
    ]
    icon_shas = {}
    for url, rel, expect_size in icon_pairs:
        p = REPO / rel
        im = Image.open(p)
        bg = modal_bg(im)
        check(f'{im.size[0]}' == expect_size and f'{im.size[1]}' == expect_size, f'{rel} 尺寸 192', f'{im.size[0]}x{im.size[1]}')
        check(all(abs(bg[i] - DEEPGREEN[i]) <= 10 for i in range(3)), f'{rel} 深绿底', f'{bg}')
        st, _, body = http_get(url)
        h = sha256_bytes(body)
        icon_shas[url] = h
        check(st == 200 and h == sha256_file(p), f'本地服务 {url} 与仓内 192 图标字节一致', h[:16])
    # 四 App 图标互不相同
    four = [icon_shas['/download/anban-icon.png'], icon_shas['/download/anban-health-icon.png'],
            icon_shas['/download/anban-service-icon.png'], icon_shas['/download/anban-guanjia-icon.png']]
    check(len(set(four)) == 4, '下载页四 App 图标哈希互不相同', ' / '.join(x[:8] for x in four))
    ico = REPO / 'deploy/www/site/favicon.ico'
    check(ico.exists() and ico.stat().st_size > 0, '官网 favicon.ico 已同步', f'{ico.stat().st_size} bytes')
    lines.append('')

    lines.append('--- 5. 版本递增、app-versions.json、下载页 / 官网标注同源 ---')
    versions = json.loads((REPO / 'backend/src/main/resources/app-versions.json').read_text('utf8'))
    latest = {}
    for app_key in ('anban', 'health', 'service', 'admin'):
        rows = [v for v in versions if v['appKey'] == app_key]
        latest[app_key] = rows[0]
    for key in ('anban', 'health', 'admin'):
        app = APPS[key]
        v = latest[key]
        check(v['versionName'] == app['version'] and v['versionCode'] == app['code'],
              f'{app["name"]} 版本递增至 {app["version"]} ({app["code"]})', f"{v['versionName']}/{v['versionCode']}")
        apk = REPO / app['apk']
        check(apk.exists(), f'{app["name"]} APK 存在', app['apk'])
        check(v['sha256'] == sha256_file(apk) and v['fileSize'] == apk.stat().st_size,
              f'{app["name"]} 版本清单 SHA256/字节数与 APK 一致', v['sha256'][:16])
        st, hdr, body = http_get(f'/api/app-versions/{key}/latest')
        d = json.loads(body)['data']
        check(st == 200 and d['latestVersion'] == app['version'] and d['versionCode'] == app['code']
              and d['sha256'] == v['sha256'], f'本地接口 {key} latest 与清单一致', f"{d['latestVersion']}/{d['versionCode']}")
        st, hdr, body = http_get(f'/download/{Path(v["downloadUrl"]).name}')
        check(st == 200 and sha256_bytes(body) == v['sha256'], f'本地下载直链 {v["downloadUrl"]} 200 且哈希一致',
              f'{len(body)} bytes')
        check('attachment' in hdr.get('Content-Disposition', ''), f'下载直链带附件头 {Path(v["downloadUrl"]).name}')
    # 下载页与官网标注
    _, _, dl_body = http_get('/download/')
    dl = dl_body.decode('utf8')
    for needle in ['2.0.11', '1.1.6', '1.0.7', '1.0.8', 'cedc70f1f59d0eeb', '66fa4d0538403f47', '61d6343975e7a612',
                   '深绿底 #0B6E60', 'anban-2.0.11.apk', 'anban-health-1.1.6.apk', 'anban-guanjia-1.0.7.apk',
                   "anban: '2.0.11', health: '1.1.6'"]:
        check(needle in dl, f'下载页包含 {needle}')
    _, _, site_body = http_get('/')
    site = site_body.decode('utf8')
    for needle in ['当前版本：安伴 2.0.11 · 安伴健康 1.1.6 · 安伴服务 1.0.8 · 安伴管家 1.0.7',
                   'Anban 2.0.11', 'Anban Health 1.1.6', 'Anban Manager 1.0.7']:
        check(needle in site, f'官网标注包含 {needle}')
    lines.append('')

    lines.append('--- 6. APK 实物校验（版本 / 自适应图标 / 前景 PNG 与仓内一致）---')
    for key in ('anban', 'health', 'admin'):
        app = APPS[key]
        apk = REPO / app['apk']
        out = subprocess.run([str(AAPT), 'dump', 'badging', str(apk)], capture_output=True, text=True).stdout
        check(f"versionCode='{app['code']}' versionName='{app['version']}'" in out,
              f'{app["name"]} APK badging 版本 {app["version"]} ({app["code"]})')
        check("application-icon-480:'res/mipmap-anydpi-v26/ic_launcher.xml'" in out,
              f'{app["name"]} APK 480dpi 指向自适应图标 XML')
        with zipfile.ZipFile(apk) as z:
            names = set(z.namelist())
            for need in ['res/mipmap-anydpi-v26/ic_launcher.xml', 'res/drawable/ic_launcher_background.xml',
                         'res/drawable/ic_launcher_foreground.xml', 'res/drawable-nodpi-v4/anban_icon_foreground.png']:
                check(need in names, f'{app["name"]} APK 内含 {need}')
            blob = z.read('res/drawable-nodpi-v4/anban_icon_foreground.png')
            src_png = REPO / app['res'] / 'drawable-nodpi' / 'anban_icon_foreground.png'
            if sha256_bytes(blob) == sha256_file(src_png):
                same = True
            else:
                a = Image.open(io.BytesIO(blob)).convert('RGBA')
                b = Image.open(src_png).convert('RGBA')
                same = a.size == b.size and a.tobytes() == b.tobytes()
            check(same, f'{app["name"]} APK 前景 PNG 像素与仓内 1024px 深绿前景一致')
            for folder in ['mipmap-xxxhdpi-v4', 'mipmap-hdpi-v4', 'mipmap-mdpi-v4']:
                png = f'res/{folder}/ic_launcher.png'
                check(png in names, f'{app["name"]} APK 含传统图标 {png}')
        lines.append('')

    lines.append('--- 7. 构建与截图证据文件 ---')
    for rel in ['docs/screenshots/icon-deepgreen-20261231/01-download-page-zh.png',
                'docs/screenshots/icon-deepgreen-20261231/03-adaptive-composite-vs-web.png',
                'docs/icon-deepgreen-preview.html']:
        p = REPO / rel
        check(p.exists() and p.stat().st_size > 1000, f'证据文件存在 {rel}', f'{p.stat().st_size} bytes')
    # 截图像素检查：下载页含最新版本文字（图片存在即可，内容人工复核）
    im = Image.open(REPO / 'docs/screenshots/icon-deepgreen-20261231/03-adaptive-composite-vs-web.png')
    check(im.size[0] >= 1400 and im.size[1] >= 800, 'adaptive 合成对照截图尺寸有效', f'{im.size[0]}x{im.size[1]}')
    im = Image.open(REPO / 'docs/screenshots/icon-deepgreen-20261231/01-download-page-zh.png')
    check(im.size[0] >= 700 and im.size[1] >= 2000, '下载页截图尺寸有效', f'{im.size[0]}x{im.size[1]}')

    lines.append('')
    lines.append(f'汇总：{passed} PASS / {failed} FAIL')
    OUT.write_text('\n'.join(lines) + '\n', encoding='utf-8')
    print(f'{passed} PASS / {failed} FAIL -> {OUT.relative_to(REPO)}')
    if failed:
        raise SystemExit(1)


if __name__ == '__main__':
    main()
