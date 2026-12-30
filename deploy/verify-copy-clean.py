#!/usr/bin/env python3
"""全站演示文案去重验收（只读；不访问凭证、不打印令牌/验证码/Cookie）。

口径：
- 唯一统一说明：官网首屏 hero-note 一处（演示数据 · AI 基于演示数据库查询不编造 · 非医疗诊断）。
- 其余页面/卡片/截图文案：重复「演示数据 / 虚构 / 不编造 / 不造假 / 不伪造」声明清零。
- 保留：老人名旁「演示」身份胶囊；健康数值旁「非医疗诊断」安全标注。
"""
import hashlib
import re
import subprocess
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
BASE = 'https://eldercare.0520888.xyz'
UA = 'Mozilla/5.0 (compatible; eldercare-copy-check/1.0)'
ZH_CLAIM = re.compile(r'演示数据|虚构|模拟测量·演示数据|不编造|不造假|不伪造')
EN_CLAIM = re.compile(r'demo data|fictional|fabricat', re.I)
LINES = []
PASS = 0
FAIL = 0


def check(ok, name, detail=''):
    global PASS, FAIL
    if ok:
        PASS += 1
        LINES.append(f'[PASS] {name}' + (f' | {detail}' if detail else ''))
    else:
        FAIL += 1
        LINES.append(f'[FAIL] {name}' + (f' | {detail}' if detail else ''))


def read(rel):
    return (REPO / rel).read_text(encoding='utf8')


def curl(path):
    return subprocess.check_output(['curl', '-s', '--max-time', '30', '-A', UA, BASE + path])


def curl_text(path):
    return curl(path).decode('utf8')


def attrs(html, lang):
    return re.findall(r'data-i18n-' + lang + r'="([^"]*)"', html)


def claim_hits(html, lang):
    pat = ZH_CLAIM if lang == 'zh' else EN_CLAIM
    return [x for x in attrs(html, lang) if pat.search(x)]


LINES += ['# 全站演示文案去重验收', '', '唯一说明位置：官网首屏 hero-note', '']
LINES += ['--- 1. 官网唯一统一说明 ---', '']
site = read('deploy/www/site/index.html')
hero = re.search(r'<p class="hero-note"[^>]*>', site).group(0)
hero_zh = re.search(r'data-i18n-zh="([^"]*)"', hero).group(1)
hero_en = re.search(r'data-i18n-en="([^"]*)"', hero).group(1)
check(all(k in hero_zh for k in ['演示数据', 'AI', '演示数据库', '不编造', '非医疗诊断']),
      '中文统一说明含三要素', hero_zh)
check(all(k in hero_en.lower() for k in ['demo data', 'demo-database', 'never fabricates', 'not medical diagnosis']),
      '英文统一说明含三要素', hero_en)
check(len(claim_hits(site, 'zh')) == 1 and claim_hits(site, 'zh')[0] == hero_zh,
      '官网中文可见属性仅 1 处统一说明', f'命中={len(claim_hits(site, "zh"))}')
check(len(claim_hits(site, 'en')) == 1 and claim_hits(site, 'en')[0] == hero_en,
      '官网英文可见属性仅 1 处统一说明', f'命中={len(claim_hits(site, "en"))}')
check('虚构' not in site and 'fictional' not in site.lower(), '官网虚构字样为 0')
zh_n, en_n = len(attrs(site, 'zh')), len(attrs(site, 'en'))
check(zh_n == en_n and zh_n > 200, '官网中英属性一一对应', f'{zh_n} 组')

LINES += ['', '--- 2. 其余页面与卡片重复声明清零 ---', '']
for rel in ['deploy/download/index.html', 'robot-simulator/index.html', 'iot-simulator/panel.html',
            'demo-public/index.html', 'docs/design/prototype-robot.html', 'docs/design/prototype-h5.html',
            'docs/design/prototype-iot.html']:
    html = read(rel)
    hz, he = claim_hits(html, 'zh'), claim_hits(html, 'en')
    check(not hz and not he and '虚构' not in html and 'fictional' not in html.lower(),
          f'{rel} 重复声明清零', f'zh={len(hz)} en={len(he)}')
    check(len(attrs(html, 'zh')) == len(attrs(html, 'en')), f'{rel} 中英属性对应',
          f'{len(attrs(html, "zh"))} 组')

h5 = read('frontend-uniapp/src/i18n/index.ts')
shared = read('deploy/www/shared/i18n.js')
check(not ZH_CLAIM.search(h5) and not EN_CLAIM.search(h5) and '虚构' not in h5 and 'fictional' not in h5.lower(),
      'H5 i18n 用户可见词条重复声明清零')
check("medicalDisclaimer: '非医疗诊断'" in h5 and "medicalDisclaimer: 'Not medical diagnosis'" in h5,
      'H5 健康数值旁仅保留非医疗诊断标注')
check("medicalDisclaimer: '非医疗诊断'" in shared and "medicalDisclaimer: 'Not medical diagnosis'" in shared,
      '共享 i18n 健康数值旁仅保留非医疗诊断标注')

LINES += ['', '--- 3. 保留项：老人名旁演示胶囊 + 健康数值旁非医疗诊断 ---', '']
check('Text("演示"' in read('android-robot/app/src/main/java/com/eldercare/robot/ui/HomeScreen.kt'),
      '安伴首页老人名旁演示胶囊保留')
check('class="demo-pill"' in read('frontend-uniapp/src/pages/tenant/phone.vue'),
      'H5 老人名旁演示胶囊保留')
check('<span class="demo-pill">演示</span>' in read('deploy/capture-identity-bind-screenshots.mjs'),
      '身份绑定截图老人名旁演示胶囊保留')
check("elderDemo: '演示'" in read('deploy/capture-family-call-screenshots.mjs'),
      '亲情通话截图老人名旁演示胶囊保留')
check('非医疗诊断' in read('frontend-uniapp/src/components/MedicalNote.vue')
      and 'Not medical diagnosis' in read('frontend-uniapp/src/components/MedicalNote.vue'),
      'H5 健康数值旁非医疗诊断标注保留')
check('非医疗诊断' in read('android-bp-simulator/app/src/main/java/com/eldercare/bpsimulator/ui/BpSimulatorScreen.kt'),
      '安伴健康界面非医疗诊断标注保留')
check('非医疗诊断' in read('iot-simulator/panel.html') and '非医疗诊断' in read('robot-simulator/index.html'),
      '模拟器健康数值旁非医疗诊断标注保留')

LINES += ['', '--- 4. 公网页面复测 ---', '']
for path in ['/', '/download/', '/robot/', '/iot/']:
    html = curl_text(path)
    hz, he = claim_hits(html, 'zh'), claim_hits(html, 'en')
    expect = 1 if path == '/' else 0
    check(len(hz) == expect and len(he) == expect,
          f'公网 {path} 统一说明数量', f'zh={len(hz)} en={len(he)}（预期 {expect}）')
    check('虚构' not in html and 'fictional' not in html.lower(), f'公网 {path} 虚构字样为 0')
    check(len(attrs(html, 'zh')) == len(attrs(html, 'en')), f'公网 {path} 中英属性对应',
          f'{len(attrs(html, "zh"))} 组')

LINES += ['', '--- 5. 公网截图同步 ---', '']
SHOT_IDS = ['01-h5-home', '02-h5-appointment', '03-h5-orders', '06-h5-tasks', '10-robot-voice',
            '11-iot-panel', '08-robot-home', '12-download', 'ai-voice-bp', 'ai-health-summary',
            'family-call-list', 'family-call-confirm']
shots = sorted([f'{i}-{lang}.png' for i in SHOT_IDS for lang in ('zh', 'en')]
               + [p.name for p in (REPO / 'deploy/www/site/shots').glob('*.png')])
check(len(shots) == 28, '官网双语截图总数', str(len(shots)))
sha = lambda b: hashlib.sha256(b).hexdigest()
for name in shots:
    local = REPO / 'docs/screenshots/i18n' / name
    if not local.exists():
        local = REPO / 'deploy/www/site/shots' / name
    remote = curl('/shots/' + name)
    check(local.exists() and sha(local.read_bytes()) == sha(remote), f'截图 {name} 公网与仓内一致')
site_shots = sorted((REPO / 'docs/screenshots/site').glob('*.png'))
check(len(site_shots) == 19, '官网全页与区块截图数', str(len(site_shots)))

LINES += ['', f'汇总: {"PASS" if FAIL == 0 else "FAIL"}（{PASS} PASS / {FAIL} FAIL）', '']
out = REPO / 'docs/copy-clean-evidence-20261231.txt'
out.write_text('\n'.join(LINES), encoding='utf8')
print('\n'.join(LINES[-12:]))
sys.exit(1 if FAIL else 0)
