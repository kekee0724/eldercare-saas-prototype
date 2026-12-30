/* 产品官网：共享中英切换 + 双语截图同步 */
(function () {
  'use strict';
  const I18n = window.ElderI18n;
  I18n.init(document);

  function applyShots() {
    const lang = I18n.getLocale();
    document.querySelectorAll('[data-shot]').forEach(function (figure) {
      const id = figure.getAttribute('data-shot');
      const img = figure.querySelector('img');
      const caption = figure.querySelector('figcaption');
      if (!img) return;
      img.src = '/shots/' + id + '-' + lang + '.png';
      img.alt = caption ? caption.textContent.trim() : '';
    });
  }
  applyShots();
  I18n.onChange(applyShots);
})();
