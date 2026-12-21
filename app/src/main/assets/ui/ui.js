/* ============================================================
   HTML2APK · 定稿台 UI 表现层 helper（v2.0）
   1) details.acc 高度过渡（开 320ms / 收 420ms，可打断、可重播，
      外部把 open 置 false 时清理 inline 高度与动画状态）
   2) [data-reveal] 元素由 hidden 变为显示时重播 .reveal-in 入场
   3) 暴露 window.H2AUI = { reveal(el), prefersReducedMotion() }
   加载顺序：index.html 末尾、app.js 之前；执行时 DOM 已解析，立即初始化。
   无依赖、无模块、ES5 语法；不改 app.js 的业务状态。
   ============================================================ */
(function () {
  'use strict';

  var OPEN_FALLBACK = 320;
  var CLOSE_FALLBACK = 420;
  var EASE_FALLBACK = 'cubic-bezier(.2,.7,.2,1)';

  /* ---------- 基础工具 ---------- */
  function prefersReducedMotion() {
    try {
      return !!(window.matchMedia &&
        window.matchMedia('(prefers-reduced-motion: reduce)').matches);
    } catch (e) {
      return false;
    }
  }

  function hasAnimate() {
    return typeof Element !== 'undefined' &&
      !!Element.prototype &&
      typeof Element.prototype.animate === 'function';
  }

  /** 只有「未减弱动效」且浏览器支持 WAAPI 时才接管 details 点击 */
  function canAnimate() {
    return hasAnimate() && !prefersReducedMotion();
  }

  function cssValue(el, name) {
    try {
      if (!el || !window.getComputedStyle) return '';
      var cs = window.getComputedStyle(el);
      return (cs && cs.getPropertyValue) ? cs.getPropertyValue(name).trim() : '';
    } catch (e) {
      return '';
    }
  }

  /** 读取 --dur-open / --dur-close（毫秒）；缺失或非法时用兜底值 */
  function readDuration(el, name, fallbackMs) {
    var raw = cssValue(el, name);
    var m = /^([0-9]*\.?[0-9]+)(ms|s)$/i.exec(raw);
    if (!m) return fallbackMs;
    var n = parseFloat(m[1]);
    if (!isFinite(n) || n < 0) return fallbackMs;
    return m[2].toLowerCase() === 's' ? n * 1000 : n;
  }

  function readEase(el) {
    return cssValue(el, '--ease-out') || EASE_FALLBACK;
  }

  function forceReflow(el) {
    try { void el.offsetWidth; } catch (e) { /* ignore */ }
  }

  /* ---------- 1. details.acc 高度过渡 ---------- */
  var openObserver = null;

  function cancelAnim(st) {
    if (st.timer) {
      clearTimeout(st.timer);
      st.timer = null;
    }
    if (!st.anim) return;
    var anim = st.anim;
    st.anim = null;
    try {
      anim.onfinish = null;
      anim.oncancel = null;
      anim.cancel();
    } catch (e) { /* ignore */ }
  }

  /** 内部切换 open：记录预期，MutationObserver 据此区分「自己改的」与「外部改的」 */
  function setOpenInternal(st, value) {
    var d = st.details;
    if (d.open === value) return;
    st.expected.push(value ? 'open' : 'close');
    d.open = value;
  }

  function externalOpen(st) {
    st.expected.length = 0;
    st.targetOpen = true;
    cancelAnim(st);
    st.body.style.height = '';
  }

  /** 外部（如 app.js 的 hideFailPanel）把 open 置 false：停掉动画、清 inline 高度 */
  function externalClose(st) {
    st.expected.length = 0;
    st.targetOpen = false;
    cancelAnim(st);
    st.body.style.height = '';
  }

  function onOpenRecords(records) {
    var i;
    for (i = 0; i < records.length; i++) {
      var rec = records[i];
      var st = rec.target && rec.target.__h2aAccState;
      if (!st) continue;
      // oldValue === null：属性从无到有 = 打开；否则 = 关闭
      var dir = (rec.oldValue == null) ? 'open' : 'close';
      if (st.expected.length && st.expected[0] === dir) {
        st.expected.shift();
        continue;
      }
      if (dir === 'close') externalClose(st);
      else externalOpen(st);
    }
  }

  /** 发起一次高度过渡（先取消旧动画，保证可打断） */
  function runHeight(st, from, to, duration, closing) {
    var body = st.body;
    cancelAnim(st);
    st.targetOpen = !closing;
    body.style.height = Math.max(0, from) + 'px';

    var anim = null;
    try {
      anim = body.animate(
        [
          { height: Math.max(0, from) + 'px' },
          { height: Math.max(0, to) + 'px' }
        ],
        {
          duration: Math.max(0, duration),
          easing: readEase(st.details),
          fill: 'both'
        }
      );
    } catch (e) {
      anim = null;
    }

    if (!anim) {
      // WAAPI 启动失败：直接落到终态
      body.style.height = '';
      if (closing) setOpenInternal(st, false);
      return;
    }

    st.anim = anim;
    var finished = false;

    function finish() {
      if (finished || st.anim !== anim) return;
      finished = true;
      if (st.timer) {
        clearTimeout(st.timer);
        st.timer = null;
      }
      st.anim = null;
      body.style.height = '';
      if (closing) setOpenInternal(st, false);
      try {
        anim.onfinish = null;
        anim.oncancel = null;
        anim.cancel();
      } catch (e) { /* ignore */ }
    }

    anim.onfinish = finish;
    anim.oncancel = function () {
      if (st.anim === anim) {
        if (st.timer) {
          clearTimeout(st.timer);
          st.timer = null;
        }
        st.anim = null;
      }
    };
    // 兜底：元素被隐藏时 WAAPI 可能不派发 finish，计时结束按终态处理
    st.timer = setTimeout(finish, Math.max(0, duration) + 120);
  }

  function openAcc(st) {
    var body = st.body;
    // 中断中的收起动画：从当前可见高度继续；首次打开为 0
    var from = st.anim ? body.getBoundingClientRect().height : 0;
    cancelAnim(st);
    // 先打开让内容参与布局，才能量到自然高度
    setOpenInternal(st, true);
    st.targetOpen = true;

    body.style.height = 'auto';
    var to = body.getBoundingClientRect().height;
    if (!(to > 0)) to = st.inner.scrollHeight;
    body.style.height = Math.max(0, from) + 'px';

    if (!(to > 0)) {
      body.style.height = '';
      return;
    }
    runHeight(st, from, to, readDuration(st.details, '--dur-open', OPEN_FALLBACK), false);
  }

  function closeAcc(st) {
    var body = st.body;
    var from = body.getBoundingClientRect().height;
    st.targetOpen = false;
    if (!(from > 0)) {
      cancelAnim(st);
      body.style.height = '';
      setOpenInternal(st, false);
      return;
    }
    runHeight(st, from, 0, readDuration(st.details, '--dur-close', CLOSE_FALLBACK), true);
  }

  function setupAcc(details) {
    if (!details || details.__h2aAccState) return;
    var summary = details.querySelector('summary');
    var body = details.querySelector('.acc-body');
    var inner = body ? body.querySelector('.acc-inner') : null;
    // 结构不符时不接管，保留原生 details 行为
    if (!summary || !body || !inner) return;

    var st = {
      details: details,
      summary: summary,
      body: body,
      inner: inner,
      anim: null,
      timer: null,
      targetOpen: !!details.open,
      expected: []
    };
    details.__h2aAccState = st;

    details.setAttribute('data-acc-ready', '1');
    body.style.overflow = 'hidden';
    if (details.open) body.style.height = '';

    summary.addEventListener('click', function (ev) {
      // reduced-motion 或 WAAPI 不可用：不 preventDefault，交给原生 details
      if (!canAnimate()) return;
      if (ev) {
        if (ev.metaKey || ev.ctrlKey || ev.shiftKey || ev.altKey) return;
        ev.preventDefault();
      }
      if (st.targetOpen) closeAcc(st);
      else openAcc(st);
    });

    if (typeof MutationObserver !== 'undefined') {
      if (!openObserver) openObserver = new MutationObserver(onOpenRecords);
      try {
        openObserver.observe(details, {
          attributes: true,
          attributeFilter: ['open'],
          attributeOldValue: true
        });
      } catch (e) { /* 观察失败时仍保留点击动画 */ }
    }
  }

  function initAccordions() {
    var list;
    try { list = document.querySelectorAll('details.acc'); } catch (e) { list = []; }
    for (var i = 0; i < list.length; i++) setupAcc(list[i]);
  }

  /* ---------- 2. [data-reveal] 入场 ---------- */
  var revealObserver = null;

  function isHiddenDeep(el) {
    var n = el;
    while (n && n.nodeType === 1) {
      if (n.hasAttribute && n.hasAttribute('hidden')) return true;
      n = n.parentNode;
    }
    return false;
  }

  /** 重播入场：移除类 → 强制 reflow → 重新加类 */
  function reveal(el) {
    if (!el || !el.classList) return;
    el.classList.remove('reveal-in');
    forceReflow(el);
    el.classList.add('reveal-in');
  }

  function onHiddenRecords(records) {
    var i, j;
    for (i = 0; i < records.length; i++) {
      var el = records[i].target;
      if (!el || el.nodeType !== 1) continue;
      var nowHidden = el.hasAttribute('hidden');

      if (el.hasAttribute('data-reveal')) {
        if (nowHidden) el.classList.remove('reveal-in');
        else if (!isHiddenDeep(el)) reveal(el);
      }

      // 祖先容器显示/隐藏时，带动其中的 data-reveal 元素
      if (typeof el.querySelectorAll !== 'function') continue;
      var nodes = el.querySelectorAll('[data-reveal]');
      for (j = 0; j < nodes.length; j++) {
        var n = nodes[j];
        if (nowHidden) n.classList.remove('reveal-in');
        else if (!isHiddenDeep(n)) reveal(n);
      }
    }
  }

  function initReveal() {
    if (revealObserver || typeof MutationObserver === 'undefined') return;
    var root = document.documentElement;
    if (!root) return;
    revealObserver = new MutationObserver(onHiddenRecords);
    try {
      revealObserver.observe(root, {
        attributes: true,
        attributeFilter: ['hidden'],
        subtree: true
      });
    } catch (e) {
      revealObserver = null;
    }
  }

  /* ---------- 启动 ---------- */
  function init() {
    if (!document || !document.documentElement) return;
    initAccordions();
    initReveal();
  }

  window.H2AUI = {
    reveal: reveal,
    prefersReducedMotion: prefersReducedMotion
  };

  // 脚本位于文档末尾，DOM 已解析：立即初始化（不依赖 DOMContentLoaded）
  if (document.documentElement && document.body) {
    init();
  }
  // 若被提前加载，DOM 就绪后再补一次（两个 init 均幂等）
  if (document.readyState === 'loading' && document.addEventListener) {
    document.addEventListener('DOMContentLoaded', init);
  }
})();
