/* 产品官网：共享中英切换 + 双语截图同步 + 点击放大查看 */
(function () {
  'use strict';
  const I18n = window.ElderI18n;
  I18n.init(document);

  let activeShot = null;
  const lb = document.getElementById('shotLightbox');
  const lbImg = document.getElementById('lightboxImg');
  const lbTitle = document.getElementById('lightboxTitle');

  function syncShotImage(figure) {
    const id = figure.getAttribute('data-shot');
    const img = figure.querySelector('img');
    const caption = figure.querySelector('figcaption');
    if (!img) return;
    img.src = '/shots/' + id + '-' + I18n.getLocale() + '.png';
    img.alt = caption ? caption.textContent.trim() : '';
  }

  function applyShots() {
    document.querySelectorAll('[data-shot]').forEach(syncShotImage);
    if (lb && !lb.hidden && activeShot) {
      syncShotImage(activeShot);
      lbImg.src = activeShot.querySelector('img').getAttribute('src');
      lbImg.alt = activeShot.querySelector('img').getAttribute('alt');
      lbTitle.textContent = activeShot.querySelector('figcaption')?.textContent.trim() || '';
    }
  }

  function openLightbox(figure) {
    if (!lb) return;
    activeShot = figure;
    syncShotImage(figure);
    lbImg.src = figure.querySelector('img').getAttribute('src');
    lbImg.alt = figure.querySelector('img').getAttribute('alt');
    lbTitle.textContent = figure.querySelector('figcaption')?.textContent.trim() || '';
    lb.hidden = false;
    document.body.style.overflow = 'hidden';
  }

  function closeLightbox() {
    if (!lb || lb.hidden) return;
    lb.hidden = true;
    activeShot = null;
    document.body.style.overflow = '';
  }

  document.querySelectorAll('[data-shot]').forEach(function (figure) {
    figure.setAttribute('tabindex', '0');
    figure.addEventListener('click', function () { openLightbox(figure); });
    figure.addEventListener('keydown', function (e) {
      if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); openLightbox(figure); }
    });
  });
  if (lb) {
    lb.querySelectorAll('[data-lightbox-close]').forEach(function (el) {
      el.addEventListener('click', closeLightbox);
    });
  }
  document.addEventListener('keydown', function (e) {
    if (e.key === 'Escape') closeLightbox();
  });

  applyShots();
  I18n.onChange(applyShots);
})();
