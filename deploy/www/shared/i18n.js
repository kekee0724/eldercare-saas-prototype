/* 智慧养老原型：全站统一中/英切换与 debug 门控（同源 localStorage，默认中文） */
(function (global) {
  'use strict';
  const LOCALE_KEY = 'eldercare_locale';
  const DEBUG_KEY = 'eldercare_debug';
  const listeners = [];

  function getLocale() {
    try { return localStorage.getItem(LOCALE_KEY) === 'en' ? 'en' : 'zh'; }
    catch (e) { return 'zh'; }
  }
  function setLocale(v) {
    const next = v === 'en' ? 'en' : 'zh';
    try { localStorage.setItem(LOCALE_KEY, next); } catch (e) {}
    apply();
    listeners.forEach(fn => { try { fn(next); } catch (e) {} });
  }
  function toggleLocale() { setLocale(getLocale() === 'zh' ? 'en' : 'zh'); }
  function isDebug() {
    try {
      if (new URLSearchParams(location.search).get('debug') === '1') return true;
      return localStorage.getItem(DEBUG_KEY) === '1';
    } catch (e) { return false; }
  }
  function onChange(fn) { listeners.push(fn); }
  function t(dict, key) { return (dict[getLocale()] || dict.zh)[key] !== undefined ? (dict[getLocale()] || dict.zh)[key] : (dict.zh[key] || key); }

  function apply() {
    const lang = getLocale();
    document.documentElement.lang = lang === 'zh' ? 'zh-CN' : 'en';
    document.body.classList.toggle('debug-on', isDebug());
    document.querySelectorAll('[data-i18n]').forEach(el => {
      const key = el.getAttribute('data-i18n');
      const val = el.getAttribute('data-i18n-' + lang);
      if (val !== null) el.textContent = val;
    });
    document.querySelectorAll('[data-i18n-title]').forEach(el => {
      const val = el.getAttribute('data-i18n-title-' + lang);
      if (val !== null) el.title = val;
    });
    document.querySelectorAll('[data-i18n-placeholder]').forEach(el => {
      const val = el.getAttribute('data-i18n-placeholder-' + lang);
      if (val !== null) el.placeholder = val;
    });
    document.title = document.body.getAttribute('data-title-' + lang) || document.title;
  }

  /* 通用业务词条本地化：避免后端中文演示数据/播报在英文态露出 */
  const DICT = {
    zh: {
      langToggle: '切换英文',
      serviceTypes: {
        '助浴护理': '助浴护理', '康复按摩': '康复按摩', '上门测血压': '上门测血压', '陪伴问诊': '陪伴问诊', '验证助浴': '验证助浴',
        'BATH_CARE': '助浴护理', 'REHAB_MASSAGE': '康复按摩', 'HOME_BP': '上门测血压', 'COMPANION': '陪伴问诊'
      },
      statuses: {
        PENDING: '待接单', ACCEPTED: '已接单', IN_SERVICE: '服务中', COMPLETED: '已完成',
        ASSIGNED: '待接单', BOOKED: '已预约'
      },
      recordTypes: { BLOOD_PRESSURE: '血压', HEART_RATE: '心率', BLOOD_GLUCOSE: '血糖' },
      sources: { 'H5_DEMO': '手机上报', 'DEMO': '演示数据', 'IOT:MQTT:BP-DEMO-001': '血压计上报', 'IOT:MQTT:BP-DEMO-002': '血压计上报', 'IOT:HTTP:BP-DEMO-001': '血压计上报', 'IOT:HTTP:BP-DEMO-002': '血压计上报' },
      names: {
        '演示老人甲': '演示老人甲', '演示老人乙': '演示老人乙', '演示老人丁': '演示老人丁',
        '演示家属乙': '演示家属乙', '演示家属戊': '演示家属戊', '演示护理员丙': '演示护理员丙'
      },
      addresses: { '演示小区 1 号楼 101': '演示小区 1 号楼 101', '演示小区 2 号楼 202': '演示小区 2 号楼 202', '演示服务站 A': '演示服务站 A', '演示地址': '演示地址' },
      notes: {
        '虚构演示数据': '虚构演示数据', '虚构演示订单': '虚构演示订单', '虚构演示预约': '虚构演示预约',
        '已完成上门护理，测量生命体征并叮嘱按时用药': '已完成上门护理，测量生命体征并叮嘱按时用药',
        '待接单': '待接单', '待提交服务记录': '待提交服务记录', '公网真实下单验收': '公网真实下单验收'
      },
      alerts: { '血压偏高阈值提醒（演示）': '血压偏高阈值提醒（演示）', '血压偏低阈值提醒（演示）': '血压偏低阈值提醒（演示）' },
      presetLabels: { normal: '正常', high: '偏高', critical: '危急', low: '偏低', '正常': '正常', '偏高': '偏高', '危急': '危急', '偏低': '偏低' },
      units: { bp: '毫米汞柱', bpm: '次/分', glucose: '毫摩尔/升' }
    },
    en: {
      langToggle: 'Switch to Chinese',
      serviceTypes: {
        '助浴护理': 'Bathing Care', '康复按摩': 'Rehabilitation Massage', '上门测血压': 'Home Blood Pressure Check', '陪伴问诊': 'Companion Consultation', '验证助浴': 'Verified Bathing Care',
        'BATH_CARE': 'Bathing Care', 'REHAB_MASSAGE': 'Rehabilitation Massage', 'HOME_BP': 'Home Blood Pressure Check', 'COMPANION': 'Companion Consultation'
      },
      statuses: {
        PENDING: 'Awaiting Acceptance', ACCEPTED: 'Accepted', IN_SERVICE: 'In Service', COMPLETED: 'Completed',
        ASSIGNED: 'Awaiting Acceptance', BOOKED: 'Booked'
      },
      recordTypes: { BLOOD_PRESSURE: 'Blood Pressure', HEART_RATE: 'Heart Rate', BLOOD_GLUCOSE: 'Blood Glucose' },
      sources: { 'H5_DEMO': 'App Submission', 'DEMO': 'Demo Record', 'IOT:MQTT:BP-DEMO-001': 'Monitor Reading', 'IOT:MQTT:BP-DEMO-002': 'Monitor Reading', 'IOT:HTTP:BP-DEMO-001': 'Monitor Reading', 'IOT:HTTP:BP-DEMO-002': 'Monitor Reading' },
      names: {
        '演示老人甲': 'Demo Senior A', '演示老人乙': 'Demo Senior B', '演示老人丁': 'Demo Senior D',
        '演示家属乙': 'Demo Family B', '演示家属戊': 'Demo Family E', '演示护理员丙': 'Demo Caregiver C'
      },
      addresses: { '演示小区 1 号楼 101': 'Demo Community, Bldg 1, Unit 101', '演示小区 2 号楼 202': 'Demo Community, Bldg 2, Unit 202', '演示服务站 A': 'Demo Service Station A', '演示地址': 'Demo Address' },
      notes: {
        '虚构演示数据': 'Fictional demo data', '虚构演示订单': 'Fictional demo order', '虚构演示预约': 'Fictional demo booking',
        '已完成上门护理，测量生命体征并叮嘱按时用药': 'Home care completed; vital signs checked and medication reminders given',
        '待接单': 'Awaiting acceptance', '待提交服务记录': 'Pending care record', '公网真实下单验收': 'Public live order verification'
      },
      alerts: { '血压偏高阈值提醒（演示）': 'High Blood Pressure Alert (Demo)', '血压偏低阈值提醒（演示）': 'Low Blood Pressure Alert (Demo)' },
      presetLabels: { normal: 'Normal', high: 'Elevated', critical: 'Critical', low: 'Low', '正常': 'Normal', '偏高': 'Elevated', '危急': 'Critical', '偏低': 'Low' },
      units: { bp: 'mmHg', bpm: 'bpm', glucose: 'mmol/L' }
    }
  };

  function loc(key, value) {
    const d = DICT[getLocale()];
    const mapped = d[key] && d[key][value];
    if (mapped) return mapped;
    if (getLocale() === 'en' && /[\u4e00-\u9fff]/.test(String(value || ''))) return 'Demo record';
    return value || '';
  }
  function locVoice(answer, bp) {
    if (getLocale() === 'zh') return answer || '';
    const m = String(answer || '').match(/(\d+)\s*比\s*(\d+)\s*毫米汞柱/);
    if (m) return 'Your latest blood pressure is ' + m[1] + ' over ' + m[2] + ' mmHg. This is fictional demo data, not a medical diagnosis.';
    if (bp && bp.systolic) return 'Your latest blood pressure is ' + bp.systolic + ' over ' + bp.diastolic + ' mmHg. This is fictional demo data, not a medical diagnosis.';
    return 'No recent blood pressure reading was found. This is fictional demo data.';
  }
  function init(container) {
    apply();
    const root = container || document;
    root.querySelectorAll('[data-lang-toggle]').forEach(btn => btn.addEventListener('click', toggleLocale));
    onChange(() => {
      root.querySelectorAll('[data-lang-toggle]').forEach(btn => {
        const key = btn.getAttribute('data-i18n') || 'langToggle';
        btn.textContent = t(DICT, key);
      });
    });
  }

  global.ElderI18n = { getLocale, setLocale, toggleLocale, isDebug, onChange, t, DICT, loc, locVoice, init, apply };
})(window);
