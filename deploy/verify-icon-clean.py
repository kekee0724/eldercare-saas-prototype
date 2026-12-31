#!/usr/bin/env python3
"""旧图标清零公网复测：核验官网图标哈希、官网截图与重截截图无 Grok 竖排旧图标。

只读公网 GET 与本地文件，不写演示库、不记录令牌/验证码/Cookie。
用法：python3 deploy/verify-icon-clean.py
证据：docs/icon-clean-evidence-20261231.txt
"""
import hashlib
import os
import re
import sys
import tempfile
import urllib.request
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

REPO = Path(__file__).resolve().parent.parent
BASE = 'https://eldercare.0520888.xyz'
OUT = REPO / 'docs/icon-clean-evidence-20261231.txt'
UA = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/124.0 Safari/537.36'

OLD_HASH = '3f0a608de6e6f430aacc7979701ddd71a79db0c2133ae94a1f546f65284ff3b2'
NEW_SOURCE_SHA = '79e39db50e277a5244b83e96a8d7c48a3abf27e3fafb3223df7dc79313ac7a40'
NEW_DERIVED_SHA = '0ebd8747deea121fdad5a4ab08887bb27a9de4408b941c3bc7c3af6d042704e9'

lines = ['旧图标清零与官网截图公网复测', f'时间：{__import__("datetime").datetime.now().isoformat(timespec="seconds")}', f'Base: {BASE}', '']
passed = 0
failed = 0


def check(cond, name, detail=''):
    global passed, failed
    if cond:
        passed += 1
        lines.append(f'[PASS {passed:03d}] {name}' + (f' | {detail}' if detail else ''))
    else:
        failed += 1
        lines.append(f'[FAIL {failed:03d}] {name}' + (f' | {detail}' if detail else ''))


def sha(p):
    return hashlib.sha256(Path(p).read_bytes()).hexdigest()


def http_get(path, extra_headers=None):
    import time
    last = None
    headers = {'User-Agent': UA, 'Accept-Encoding': 'identity', 'Connection': 'close', **(extra_headers or {})}
    for attempt in range(6):
        try:
            req = urllib.request.Request(BASE + path, headers=headers)
            with urllib.request.urlopen(req, timeout=30) as resp:
                return resp.status, resp.read()
        except Exception as e:
            last = e
            time.sleep(0.8 * (attempt + 1))
    raise RuntimeError(f'{path}: {last}')


def http_post(path, data, extra_headers=None):
    import time
    last = None
    headers = {'User-Agent': UA, 'Accept-Encoding': 'identity', **(extra_headers or {})}
    for attempt in range(3):
        try:
            req = urllib.request.Request(BASE + path, data=data, headers=headers)
            with urllib.request.urlopen(req, timeout=30) as resp:
                return resp.read()
        except Exception as e:
            last = e
            time.sleep(0.6)
    raise last


# 历史 Grok 竖排「安伴」图标来自 git 历史（已删除，不落仓），仅作模板比对
import io
import subprocess
old_bytes = subprocess.check_output(['git', '-C', str(REPO), 'show', '740c97c:docs/design/anban-icon-gemini-selected.jpg'])
OLD_IMG = Image.open(io.BytesIO(old_bytes)).convert('RGB')
NEW_IMG = Image.open(REPO / 'docs/design/anban-icon-gemini-horizontal-eave.jpg').convert('RGB')
check(hashlib.sha256(old_bytes).hexdigest() == OLD_HASH,
      '历史 Grok 竖排旧图标哈希确认（仅历史比对，不落仓）', OLD_HASH)

lines += ['', '--- 1. 旧图标文件与哈希引用清零 ---', '']
for rel in ['docs/design/anban-icon-gemini-selected.jpg', 'docs/design/anban-icon.svg',
            'deploy/www/site/favicon.png.bak', 'deploy/download/anban-icon.png.bak']:
    check(not (REPO / rel).exists(), f'旧图标文件不存在 {rel}')
for rel in ['deploy/www/site/index.html', 'deploy/download/index.html', 'deploy/render-anban-icon.mjs',
            'deploy/render-anban-family-icon.mjs', 'deploy/render-bp-simulator-icon-preview.mjs',
            'README.md', 'docs/design/anban-icon-preview.html']:
    text = (REPO / rel).read_text('utf8')
    check(OLD_HASH not in text and 'anban-icon-gemini-selected.jpg' not in text,
          f'现行文件无旧图标哈希/路径 {rel}')

lines += ['', '--- 2. 公网图标与本地定版哈希一致 ---', '']
icon_pairs = [
    ('/favicon.png', 'docs/design/anban-icon-192.png', NEW_DERIVED_SHA),
    ('/favicon.ico', 'docs/design/anban-icon-favicon.ico', None),
    ('/download/anban-icon.png', 'deploy/download/anban-icon.png', NEW_DERIVED_SHA),
    ('/app/static/anban-icon.png', 'frontend-uniapp/dist/build/h5/static/anban-icon.png', NEW_DERIVED_SHA),
    ('/design/anban-icon-512.png', 'docs/design/anban-icon-512.png', None),
    ('/design/anban-icon-gemini-horizontal-eave.jpg', 'docs/design/anban-icon-gemini-horizontal-eave.jpg', NEW_SOURCE_SHA),
]
for url_path, local_rel, expected in icon_pairs:
    status, body = http_get(url_path)
    remote_sha = hashlib.sha256(body).hexdigest()
    local_sha = sha(REPO / local_rel)
    check(status == 200 and remote_sha == local_sha and (expected is None or remote_sha == expected),
          f'公网图标一致 {url_path}', remote_sha[:16])


def teal_mask(a):
    r, g, b = a[:, :, 0].astype(int), a[:, :, 1].astype(int), a[:, :, 2].astype(int)
    return (g > 105) & (g < 205) & (r < 130) & (b > 70) & (b < 190) & (g - r > 40) & (b - r > 25)


def components(mask, min_area=80):
    m = mask[::2, ::2]
    H, W = m.shape
    vis = np.zeros_like(m, dtype=bool)
    out = []
    for y in range(H):
        for x in range(W):
            if not m[y, x] or vis[y, x]:
                continue
            stack = [(y, x)]
            vis[y, x] = True
            pts = []
            while stack:
                cy, cx = stack.pop()
                pts.append((cy, cx))
                for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    ny, nx = cy + dy, cx + dx
                    if 0 <= ny < H and 0 <= nx < W and m[ny, nx] and not vis[ny, nx]:
                        vis[ny, nx] = True
                        stack.append((ny, nx))
            if len(pts) * 4 < min_area:
                continue
            ys = [p[0] for p in pts]
            xs = [p[1] for p in pts]
            y0, y1 = min(ys) * 2, max(ys) * 2 + 1
            x0, x1 = min(xs) * 2, max(xs) * 2 + 1
            bw, bh = x1 - x0, y1 - y0
            if bw >= 10 and bh >= 10 and 0.55 <= bw / bh <= 1.8:
                out.append((x0, y0, x1, y1))
    return out


def mae(patch, tmpl):
    p = np.asarray(patch.resize((64, 64)).convert('RGB'), dtype=float)
    t = np.asarray(tmpl.resize((64, 64)).convert('RGB'), dtype=float)
    return float(np.mean(np.abs(p - t)))


def has_old_icon(path):
    """返回 (是否含旧 Grok 竖排图标, 最佳旧图标 MAE, 最佳新图标 MAE, 金点像素数)。"""
    im = Image.open(path).convert('RGB')
    a = np.asarray(im)
    r, g, b = a[:, :, 0].astype(int), a[:, :, 1].astype(int), a[:, :, 2].astype(int)
    gold = (r > 170) & (g > 120) & (g < 215) & (b < 140) & (r - b > 70) & (g - b > 40)
    near_teal = np.asarray(Image.fromarray((teal_mask(a) * 255).astype('uint8')).filter(ImageFilter.MaxFilter(15))) > 0
    gold_cnt = int((gold & near_teal).sum())
    boxes = components(teal_mask(a))
    best_old, best_new = 999.0, 999.0
    for x0, y0, x1, y1 in boxes:
        pad = max(2, int((x1 - x0 + y1 - y0) * 0.02))
        patch = im.crop((max(0, x0 - pad), max(0, y0 - pad), min(im.width, x1 + pad), min(im.height, y1 + pad)))
        best_old = min(best_old, mae(patch, OLD_IMG))
        best_new = min(best_new, mae(patch, NEW_IMG))
    # 旧 Grok 图标特征：与旧模板接近且显著优于定版模板；金点仅作辅助证据
    is_old = best_old < 38.0 and best_old + 5.0 < best_new
    return is_old, best_old, best_new, gold_cnt


lines += ['', '--- 3. 公网官网 /shots/ 截图无 Grok 竖排旧图标 ---', '']
site_html = http_get('/')[1].decode('utf8')
static_refs = set(re.findall(r'/shots/([a-z0-9-]+\.png)', site_html))
sync_sh = (REPO / 'deploy/sync-www.sh').read_text('utf8')
ids = re.findall(r'for ID in ([^;]+); do', sync_sh)
gallery_ids = re.findall(r'[a-z0-9-]+', ids[0]) if ids else []
shot_paths = sorted(static_refs | {f'{i}-{lang}.png' for i in gallery_ids for lang in ('zh', 'en')})
check(len(shot_paths) >= 28 and static_refs.issubset(set(shot_paths)),
      '官网静态引用与双语画廊截图清单齐备', f'{len(shot_paths)} 张（静态引用 {len(static_refs)} 张）')
with tempfile.TemporaryDirectory(prefix='icon-clean-') as td:
    for name in shot_paths:
        status, body = http_get('/shots/' + name)
        p = Path(td) / name
        p.write_bytes(body)
        is_old, old_m, new_m, gold = has_old_icon(p)
        check(status == 200 and not is_old, f'公网截图无旧图标 /shots/{name}',
              f'old_mae={old_m:.1f} new_mae={new_m:.1f} gold={gold}')

lines += ['', '--- 4. 仓内重截截图无 Grok 竖排旧图标 ---', '']
local_targets = sorted((REPO / 'docs/screenshots/site').glob('*.png'))
local_targets += sorted((REPO / 'docs/screenshots/bp-simulator').glob('*.png'))
local_targets += sorted((REPO / 'docs/screenshots/bp-simulator-20261230').glob('*.png'))
local_targets += [REPO / 'docs/screenshots/09-deploy-download.png',
                  REPO / 'docs/screenshots/p0-20261230/01-site-hero.png',
                  REPO / 'docs/screenshots/p0-20261230/08-download-apk.png']
for p in local_targets:
    is_old, old_m, new_m, gold = has_old_icon(p)
    check(not is_old, f'仓内截图无旧图标 {p.relative_to(REPO)}',
          f'old_mae={old_m:.1f} new_mae={new_m:.1f} gold={gold}')

lines += ['', '--- 5. 主链路血压基线未覆盖 ---', '']
import json
login = json.loads(http_post('/api/auth/demo-login', b'{}', {'Content-Type': 'application/json'}))['data']
bp = json.loads(http_get('/api/health/elder/1/latest-blood-pressure', extra_headers={
    'Authorization': 'Bearer ' + login['accessToken'], 'X-Tenant-Id': login['tenantId']
})[1])['data']
check(bp['systolic'] == 138 and bp['diastolic'] == 86,
      '主链路老人 #1 最新血压仍为 138/86', f"{bp['systolic']}/{bp['diastolic']}")

lines += ['', f'汇总: {passed} PASS / {failed} FAIL；证据不含令牌、Cookie、验证码。', '']
OUT.write_text('\n'.join(lines), 'utf8')
print(f'{passed} PASS / {failed} FAIL -> {OUT}')
if failed:
    for l in lines:
        if l.startswith('[FAIL'):
            print(l)
    sys.exit(1)
