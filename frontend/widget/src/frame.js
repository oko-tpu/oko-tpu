/*
 * Форма оценки внутри iframe. С loader.js общается через postMessage.
 */
(function () {
  'use strict';

  var TIMEOUT = 2000;
  var API = '/api/v1/widget';
  var CSS = '/widget/v1/frame.css';
  var MAX_SCREENSHOTS = 2;
  var MAX_SCREENSHOT_BYTES = 600 * 1024;
  var MAX_EDGE = 1600;
  var root = document.getElementById('oko-root');
  if (!root) return;
  var key = root.getAttribute('data-key');
  var serviceAttr = root.getAttribute('data-service-id');
  var serviceId = serviceAttr ? Number(serviceAttr) : null;
  var init = null;
  var config = null;
  var finished = false;

  function post(msg) {
    // В сообщениях нет ничего секретного, поэтому targetOrigin '*': origin сайта-хоста нам заранее неизвестен.
    if (window.parent !== window) window.parent.postMessage(msg, '*');
  }
  function hide() {
    finished = true;
    post({ oko: 'hide' });
  }
  function close() {
    finished = true;
    post({ oko: 'close' });
  }
  function resize() {
    post({ oko: 'resize', height: Math.ceil(document.body.getBoundingClientRect().height) });
  }

  function request(path, options, timeoutMs) {
    var ctrl = new AbortController();
    var timer = setTimeout(function () { ctrl.abort(); }, timeoutMs || TIMEOUT);
    options = options || {};
    options.signal = ctrl.signal;
    options.credentials = 'omit';
    options.headers = Object.assign({ 'X-Api-Key': key }, options.headers || {});
    return fetch(API + path, options).finally(function () { clearTimeout(timer); });
  }

  function el(tag, attrs, text) {
    var n = document.createElement(tag);
    for (var a in attrs || {}) n.setAttribute(a, attrs[a]);
    if (text != null) n.textContent = text;
    return n;
  }

  function readableInk(hex) {
    var match = /^#([0-9a-fA-F]{6})$/.exec(hex || '');
    if (!match) return '#fff';
    var value = parseInt(match[1], 16);
    function channel(v) {
      var c = v / 255;
      return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
    var luminance = 0.2126 * channel((value >> 16) & 255)
      + 0.7152 * channel((value >> 8) & 255)
      + 0.0722 * channel(value & 255);
    return luminance > 0.55 ? '#0d141b' : '#fff';
  }

  function applyAccent() {
    var accent = config.accentColor || '#177b2d';
    document.documentElement.style.setProperty('--oko-accent', accent);
    document.documentElement.style.setProperty('--oko-accent-ink', readableInk(accent));
    document.documentElement.style.setProperty('--oko-focus', accent);
  }

  function card() {
    root.textContent = '';
    var c = el('section', { class: 'oko-card', role: 'dialog', 'aria-labelledby': 'oko-q' });
    var x = el('button', { type: 'button', class: 'oko-close', 'aria-label': 'Закрыть' }, '×');
    x.addEventListener('click', close);
    c.appendChild(x);
    root.appendChild(c);
    return c;
  }

  function renderAsk() {
    var c = card();
    c.appendChild(el('p', { id: 'oko-q', class: 'oko-q' }, config.question || 'Как вам сервис?'));
    var stars = el('div', { class: 'oko-stars', role: 'group', 'aria-label': 'Оценка от 1 до 5' });
    var buttons = [];
    for (var i = 1; i <= 5; i++) {
      (function (score) {
        var b = el('button', { type: 'button', class: 'oko-star', 'aria-label': 'Оценка ' + score + ' из 5' }, '★');
        b.addEventListener('mouseenter', function () { light(score); });
        b.addEventListener('focus', function () { light(score); });
        b.addEventListener('click', function () { choose(score); });
        buttons.push(b);
        stars.appendChild(b);
      })(i);
    }
    stars.addEventListener('mouseleave', function () { light(0); });
    function light(n) {
      buttons.forEach(function (b, idx) { b.classList.toggle('is-on', idx < n); });
    }
    c.appendChild(stars);
    var later = el('button', { type: 'button', class: 'oko-later' }, 'Не сейчас');
    later.addEventListener('click', close);
    c.appendChild(later);
    resize();
  }

  function hasFollowUps() {
    return !!(config.followUpQuestions && config.followUpQuestions.length);
  }

  function choose(score) {
    var needsComment = score <= (config.commentThreshold || 3);
    if (needsComment || hasFollowUps() || config.allowScreenshots) renderDetails(score);
    else submit(score, null, null, [], [], null, function () { renderDetails(score, { expired: true }); });
  }

  function readFile(file) {
    return new Promise(function (resolve, reject) {
      if (!file || !/^image\//.test(file.type || '')) {
        reject(new Error('not an image'));
        return;
      }
      var reader = new FileReader();
      reader.onerror = function () { reject(new Error('read failed')); };
      reader.onload = function () {
        var img = new Image();
        img.onload = function () { resolve(img); };
        img.onerror = function () { reject(new Error('decode failed')); };
        img.src = reader.result;
      };
      reader.readAsDataURL(file);
    });
  }

  function compressShot(file) {
    return readFile(file).then(function (img) {
      var scale = Math.min(1, MAX_EDGE / Math.max(img.width || 1, img.height || 1));
      var width = Math.max(1, Math.round((img.width || 1) * scale));
      var height = Math.max(1, Math.round((img.height || 1) * scale));
      var quality = 0.82;
      var data = '';
      for (var attempt = 0; attempt < 5; attempt++) {
        var canvas = document.createElement('canvas');
        canvas.width = width;
        canvas.height = height;
        var ctx = canvas.getContext('2d');
        ctx.fillStyle = '#fff';
        ctx.fillRect(0, 0, width, height);
        ctx.drawImage(img, 0, 0, width, height);
        data = (canvas.toDataURL('image/jpeg', quality).split(',')[1]) || '';
        if (Math.ceil((data.length * 3) / 4) <= MAX_SCREENSHOT_BYTES) break;
        quality = Math.max(0.35, quality - 0.12);
        width = Math.max(1, Math.round(width * 0.82));
        height = Math.max(1, Math.round(height * 0.82));
      }
      if (Math.ceil((data.length * 3) / 4) > MAX_SCREENSHOT_BYTES) {
        throw new Error('too big');
      }
      return {
        name: (file.name || 'screenshot.jpg').slice(0, 120),
        contentType: 'image/jpeg',
        data: data,
      };
    });
  }

  function fieldValue(field) {
    if (field.type === 'choice') {
      var selected = field.radios.find(function (radio) { return radio.checked; });
      return selected ? selected.value : '';
    }
    return field.input.value.trim();
  }

  function renderDetails(score, draft) {
    draft = draft || {};
    var c = card();
    c.appendChild(el('p', { id: 'oko-q', class: 'oko-q' }, 'Ваша оценка: ' + score + ' из 5'));
    var needsComment = score <= (config.commentThreshold || 3);
    var area = null;
    if (needsComment || draft.comment) {
      var label = el('label', { class: 'oko-label', for: 'oko-text' }, 'Что не понравилось? Что можно улучшить?');
      area = el('textarea', { id: 'oko-text', class: 'oko-text', maxlength: '500', rows: '3' });
      area.value = draft.comment || '';
      var count = el('div', { class: 'oko-count', 'aria-live': 'polite' }, area.value.length + ' / 500');
      area.addEventListener('input', function () { count.textContent = area.value.length + ' / 500'; });
      c.appendChild(label);
      c.appendChild(area);
      c.appendChild(count);
    }

    var questions = config.followUpQuestions || [];
    var fields = [];
    questions.forEach(function (q) {
      var previous = (draft.answers || []).find(function (answer) {
        return answer.question.id === q.id && answer.question.prompt === q.prompt && answer.question.type === q.type;
      });
      var fieldset = el('fieldset', { class: 'oko-fieldset' });
      fieldset.appendChild(el('legend', { class: 'oko-label' }, q.prompt + (q.required ? ' *' : '')));
      if (q.type === 'choice') {
        var radios = [];
        var options = el('div', { class: 'oko-options' });
        (q.options || []).forEach(function (option, index) {
          var id = 'oko-' + q.id + '-' + index;
          var label = el('label', { class: 'oko-option', for: id });
          var input = el('input', { type: 'radio', id: id, name: 'oko-answer-' + q.id, value: option });
          input.checked = !!previous && previous.value === option;
          radios.push(input);
          label.appendChild(input);
          label.appendChild(el('span', null, option));
          options.appendChild(label);
        });
        fieldset.appendChild(options);
        fields.push({ question: q, type: 'choice', radios: radios });
      } else {
        var input = el('input', { type: 'text', class: 'oko-input', maxlength: '500', 'aria-label': q.prompt });
        if (previous) input.value = previous.value;
        fieldset.appendChild(input);
        fields.push({ question: q, type: 'text', input: input });
      }
      c.appendChild(fieldset);
    });

    var error = el('p', { class: 'oko-error', role: 'alert' });
    error.hidden = true;

    var files = config.allowScreenshots ? (draft.files || []) : [];
    if (config.allowScreenshots) {
      var fileFieldset = el('fieldset', { class: 'oko-fieldset' });
      fileFieldset.appendChild(el('legend', { class: 'oko-label' }, 'Скриншоты (до 2)'));
      var fileInput = el('input', { type: 'file', id: 'oko-files', class: 'oko-file-input', accept: 'image/*', multiple: 'multiple' });
      var attach = el('button', { type: 'button', class: 'oko-btn' }, 'Прикрепить скриншот');
      var fileList = el('div', { class: 'oko-file-list', 'aria-live': 'polite' });

      var renderFiles = function () {
        fileList.textContent = '';
        files.forEach(function (file, index) {
          var row = el('div', { class: 'oko-file-item' });
          var thumb = el('img', { class: 'oko-file-thumb', alt: '' });
          row.appendChild(thumb);
          var reader = new FileReader();
          reader.onload = function () { thumb.src = reader.result; };
          reader.readAsDataURL(file);
          row.appendChild(el('span', { class: 'oko-file-name' }, file.name));
          var remove = el('button', { type: 'button', class: 'oko-file-remove', 'aria-label': 'Удалить ' + file.name }, '×');
          remove.addEventListener('click', function () {
            files.splice(index, 1);
            renderFiles();
          });
          row.appendChild(remove);
          fileList.appendChild(row);
        });
        resize();
      };

      attach.addEventListener('click', function () { fileInput.click(); });
      fileInput.addEventListener('change', function () {
        error.hidden = true;
        var picked = Array.prototype.slice.call(fileInput.files || []);
        var available = MAX_SCREENSHOTS - files.length;
        if (picked.length > available) {
          error.textContent = 'Можно прикрепить не больше двух скриншотов.';
          error.hidden = false;
        }
        files = files.concat(picked.slice(0, Math.max(0, available)));
        fileInput.value = '';
        renderFiles();
      });
      fileFieldset.appendChild(attach);
      fileFieldset.appendChild(fileInput);
      fileFieldset.appendChild(fileList);
      c.appendChild(fileFieldset);
      if (files.length) renderFiles();
    }
    c.appendChild(error);

    var actions = el('div', { class: 'oko-actions' });
    var hasRequired = questions.some(function (q) { return q.required; });
    var send = el('button', { type: 'button', class: 'oko-btn oko-btn-primary' }, 'Отправить');
    var skip = null;
    var refresh = el('button', { type: 'button', class: 'oko-btn oko-btn-primary' }, 'Обновить форму');
    refresh.hidden = true;
    refresh.disabled = true;

    function showExpired() {
      error.textContent = 'Настройки виджета изменились. Обновите форму, чтобы отправить отзыв.';
      error.hidden = false;
      send.disabled = true;
      send.hidden = true;
      if (skip) {
        skip.disabled = true;
        skip.hidden = true;
      }
      refresh.hidden = false;
      refresh.disabled = false;
      resize();
    }

    refresh.addEventListener('click', function () {
      refresh.disabled = true;
      request('/config').then(function (r) { return r.ok ? r.json() : null; }).then(function (fresh) {
        if (finished) return;
        if (!fresh || !fresh.enabled) throw new Error('config unavailable');
        var saved = {
          comment: area ? area.value : '',
          answers: fields.map(function (field) { return { question: field.question, value: fieldValue(field) }; }),
          files: files.slice(),
        };
        config = fresh;
        applyAccent();
        renderDetails(score, saved);
      }).catch(function () {
        if (finished) return;
        error.textContent = 'Не удалось обновить настройки виджета. Попробуйте ещё раз.';
        error.hidden = false;
        refresh.disabled = false;
        resize();
      });
    });

    if (!hasRequired) {
      skip = el('button', { type: 'button', class: 'oko-btn' }, 'Пропустить');
      skip.addEventListener('click', function () { submit(score, null, [skip, send], [], [], error, showExpired); });
    }
    send.addEventListener('click', function () {
      var answers = [];
      for (var i = 0; i < fields.length; i++) {
        var field = fields[i];
        var value = fieldValue(field);
        if (!value) {
          if (field.question.required) {
            error.textContent = 'Ответьте на обязательный вопрос: ' + field.question.prompt;
            error.hidden = false;
            resize();
            return;
          }
          continue;
        }
        answers.push({ questionId: field.question.id, value: value });
      }
      var comment = area ? area.value.trim() || null : null;
      var buttons = skip ? [skip, send] : [send];
      error.hidden = true;
      if (!files.length) {
        submit(score, comment, buttons, answers, [], error, showExpired);
        return;
      }
      buttons.forEach(function (b) { b.disabled = true; });
      Promise.all(files.map(compressShot)).then(function (shots) {
        submit(score, comment, buttons, answers, shots, error, showExpired);
      }).catch(function () {
        buttons.forEach(function (b) { b.disabled = false; });
        error.textContent = 'Не удалось подготовить скриншот. Попробуйте другое изображение.';
        error.hidden = false;
        resize();
      });
    });
    if (skip) actions.appendChild(skip);
    actions.appendChild(send);
    actions.appendChild(refresh);
    c.appendChild(actions);
    if (draft.expired) showExpired();
    resize();
    if (area) area.focus();
  }

  function renderThanks() {
    var c = card();
    c.appendChild(el('p', { class: 'oko-thanks', role: 'status' }, 'Спасибо! Ваша оценка учтена.'));
    resize();
    setTimeout(close, 2500);
  }

  function submit(score, comment, lock, answers, screenshots, errorElement, onExpired) {
    function fail(message) {
      if (errorElement) {
        errorElement.textContent = message;
        errorElement.hidden = false;
        (lock || []).forEach(function (b) { b.disabled = false; });
        resize();
      } else {
        hide();
      }
    }
    (lock || []).forEach(function (b) { b.disabled = true; });
    request('/ratings', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        score: score,
        comment: comment,
        raterId: init.raterId,
        serviceId: serviceId,
        pagePath: init.pagePath,
        version: init.version,
        answers: answers || [],
        screenshots: screenshots || [],
        settingsVersion: config.settingsVersion,
      }),
    }, screenshots && screenshots.length ? 10000 : TIMEOUT)
      .then(function (r) {
        // 409 — уже оценивал за 14 дней: для пользователя это тоже «спасибо».
        if (r.status === 201 || r.status === 409) {
          renderThanks();
          return;
        }
        return r.json().catch(function () { return null; }).then(function (body) {
          if (onExpired && body && body.details && body.details.some(function (detail) {
            return detail.field === 'settingsVersion';
          })) {
            onExpired();
            return;
          }
          var message = body && body.message ? body.message : 'Не удалось отправить оценку.';
          if (body && body.details && body.details.length) {
            message = body.details.map(function (detail) { return detail.message; }).join(' ');
          }
          fail(message);
        });
      })
      .catch(function () {
        fail('Нет связи с сервером. Проверьте подключение и попробуйте ещё раз.');
      });
  }

  // Esc закрывает, Tab не выходит за карточку.
  document.addEventListener('keydown', function (e) {
    if (e.key === 'Escape') return close();
    if (e.key !== 'Tab') return;
    var f = root.querySelectorAll('button:not([disabled]), textarea, input:not([disabled]), select:not([disabled])');
    if (!f.length) return;
    var first = f[0];
    var last = f[f.length - 1];
    if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); }
    else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
  });

  function loadCss() {
    return new Promise(function (resolve) {
      var link = document.createElement('link');
      link.rel = 'stylesheet';
      link.href = CSS;
      link.onload = resolve;
      link.onerror = resolve;
      setTimeout(resolve, TIMEOUT);
      document.head.appendChild(link);
    });
  }

  function start() {
    Promise.all([request('/config').then(function (r) { return r.ok ? r.json() : null; }), loadCss()])
      .then(function (res) {
        var c = res[0];
        if (finished) return;
        if (!c || !c.enabled) return hide();
        config = c;
        applyAccent();
        renderAsk();
        post({ oko: 'ready', position: c.position, days: c.askIntervalDays });
      })
      .catch(hide);
  }

  window.addEventListener('message', function (e) {
    if (e.source !== window.parent || init) return;
    var m = e.data;
    if (!m || m.oko !== 'init' || typeof m.raterId !== 'string') return;
    init = { raterId: m.raterId, pagePath: m.pagePath || null, version: m.version || null };
    start();
  });

  if (!key || window.parent === window) return; // открыли страницу не во фрейме — показывать нечего
  setTimeout(function () { if (!init) hide(); }, TIMEOUT);
  post({ oko: 'hello' });
})();
