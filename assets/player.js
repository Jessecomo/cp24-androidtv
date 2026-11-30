// Injected into the CP24 player page by the app.
// 1) Auto-play: CP24's embed is set to never autoplay, so press Play until the video runs.
// 2) Remote navigation: arrow keys move a highlight between the player's buttons,
//    OK presses the highlighted one, Back closes menus / leaves navigation.
(function () {
  if (window.__cp24) return;

  // ---------- page look ----------
  var style = document.createElement('style');
  style.textContent = 'html,body{background:#000!important;margin:0;overflow:hidden}';
  document.head.appendChild(style);

  // ---------- auto-play ----------
  (function () {
    var start = Date.now(), last = 0;
    var t = setInterval(function () {
      var v = document.querySelector('video');
      if (v && !v.paused && v.currentTime > 0) { clearInterval(t); return; }
      if (Date.now() - start > 90000) { clearInterval(t); return; }
      var b = document.querySelector('button[aria-label="Play"]');
      if (b && b.offsetWidth > 0 && Date.now() - last > 3000) { last = Date.now(); b.click(); }
    }, 500);
  })();

  // ---------- remote navigation ----------
  var NAV_TIMEOUT = 8000;   // leave navigation mode after this long with no key presses
  var active = false, current = null, lastKey = 0, ticker = null;

  var ring = document.createElement('div');
  ring.style.cssText = 'position:fixed;z-index:2147483647;pointer-events:none;display:none;' +
    'border:3px solid #fff;border-radius:8px;box-shadow:0 0 0 3px rgba(0,0,0,.6),0 0 16px rgba(255,255,255,.8);' +
    'transition:all .12s ease-out;box-sizing:border-box';
  document.body.appendChild(ring);

  var CLICKABLE = 'button,a[href],input,select,[role=button],[role=menuitem],[role=menuitemradio],' +
    '[role=menuitemcheckbox],[role=tab],[role=option],[role=radio],[role=switch],[role=checkbox],' +
    '[role=slider],[tabindex]:not([tabindex="-1"])';

  function visible(el) {
    if (!el || !el.isConnected) return false;
    var r = el.getBoundingClientRect();
    if (r.width < 4 || r.height < 4) return false;
    if (r.bottom <= 0 || r.right <= 0 || r.top >= innerHeight || r.left >= innerWidth) return false;
    var s = getComputedStyle(el);
    if (s.visibility === 'hidden' || s.display === 'none' || parseFloat(s.opacity) < 0.05) return false;
    if (s.pointerEvents === 'none') return false;
    // Ignore huge click surfaces (the video area itself) - OK on nothing already plays/pauses.
    if (r.width > innerWidth * 0.6 && r.height > innerHeight * 0.4) return false;
    // Must actually be on top at its centre (not covered by another layer).
    var top = document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2);
    return !!top && (top === el || el.contains(top) || top.contains(el));
  }

  function candidates() {
    var set = new Set(document.querySelectorAll(CLICKABLE));
    // Clickable divs (settings list items etc.): outermost element with a pointer cursor.
    document.querySelectorAll('div,span,li,label,svg').forEach(function (el) {
      if (getComputedStyle(el).cursor === 'pointer' &&
          (!el.parentElement || getComputedStyle(el.parentElement).cursor !== 'pointer')) set.add(el);
    });
    var list = [];
    set.forEach(function (el) {
      if (el === ring || !visible(el)) return;
      // The app is already full screen; the player's fullscreen / picture-in-picture / cast
      // buttons would take the video out of the page where the remote can't reach it.
      var label = (el.getAttribute('aria-label') || '').toLowerCase();
      if (/fullscreen|full screen|picture|cast|chromecast|airplay/.test(label)) return;
      // Keep the outermost clickable so one control is one stop.
      for (var p = el.parentElement; p; p = p.parentElement) if (set.has(p) && visible(p)) return;
      list.push(el);
    });
    return list;
  }

  function centre(r) { return { x: r.left + r.width / 2, y: r.top + r.height / 2 }; }

  function wakeControls() {
    // The player shows its control bar on mouse movement.
    var x = innerWidth / 2 + (Math.random() * 4 - 2), y = innerHeight / 2;
    var target = document.elementFromPoint(x, y) || document.body;
    ['pointermove', 'mousemove', 'mouseover'].forEach(function (type) {
      target.dispatchEvent(new MouseEvent(type, { bubbles: true, clientX: x, clientY: y, view: window }));
    });
  }

  function drawRing() {
    if (!active || !current || !visible(current)) { ring.style.display = 'none'; return; }
    var r = current.getBoundingClientRect(), pad = 4;
    ring.style.display = 'block';
    ring.style.left = (r.left - pad) + 'px';
    ring.style.top = (r.top - pad) + 'px';
    ring.style.width = (r.width + pad * 2) + 'px';
    ring.style.height = (r.height + pad * 2) + 'px';
  }

  function select(el) {
    current = el;
    if (el) { try { el.focus({ preventScroll: true }); } catch (e) {} }
    drawRing();
  }

  function startingPoint(list) {
    // The control bar sits along the bottom: start at its bottom-left button.
    var best = null, bestScore = Infinity;
    list.forEach(function (el) {
      var c = centre(el.getBoundingClientRect());
      var score = (innerHeight - c.y) * 3 + c.x;
      if (score < bestScore) { bestScore = score; best = el; }
    });
    return best;
  }

  function move(dir) {
    var list = candidates();
    if (!list.length) return null;
    if (!current || list.indexOf(current) < 0) return startingPoint(list);
    var from = centre(current.getBoundingClientRect());
    var best = null, bestScore = Infinity;
    list.forEach(function (el) {
      if (el === current) return;
      var c = centre(el.getBoundingClientRect());
      var dx = c.x - from.x, dy = c.y - from.y, main, side;
      if (dir === 'left')  { main = -dx; side = Math.abs(dy); }
      if (dir === 'right') { main = dx;  side = Math.abs(dy); }
      if (dir === 'up')    { main = -dy; side = Math.abs(dx); }
      if (dir === 'down')  { main = dy;  side = Math.abs(dx); }
      if (main <= 2) return;
      var score = main + side * 2.5;
      if (score < bestScore) { bestScore = score; best = el; }
    });
    return best || current;
  }

  function enter() {
    if (!active) {
      active = true;
      ticker = setInterval(function () {
        if (Date.now() - lastKey > NAV_TIMEOUT) { leave(); return; }
        wakeControls();
        if (current && !visible(current)) { current = null; var l = candidates(); if (l.length) select(startingPoint(l)); }
        drawRing();
      }, 400);
    }
    lastKey = Date.now();
    wakeControls();
  }

  function leave() {
    active = false; current = null;
    if (ticker) { clearInterval(ticker); ticker = null; }
    ring.style.display = 'none';
    try { document.activeElement && document.activeElement.blur(); } catch (e) {}
  }

  function press(el) {
    var r = el.getBoundingClientRect(), c = centre(r);
    var o = { bubbles: true, cancelable: true, clientX: c.x, clientY: c.y, view: window, button: 0 };
    el.dispatchEvent(new PointerEvent('pointerdown', o));
    el.dispatchEvent(new MouseEvent('mousedown', o));
    el.dispatchEvent(new PointerEvent('pointerup', o));
    el.dispatchEvent(new MouseEvent('mouseup', o));
    el.click();
  }

  window.__cp24 = {
    // Arrow key. Always handled: shows the controls and moves the highlight.
    nav: function (dir) {
      var wasActive = active;
      enter();
      // First press only wakes the controls and highlights the starting button.
      if (!wasActive || !current) {
        setTimeout(function () { var l = candidates(); if (l.length) select(startingPoint(l)); }, 250);
        return 'handled';
      }
      select(move(dir));
      return 'handled';
    },
    // OK. Presses the highlighted button; 'none' means the app should play/pause instead.
    ok: function () {
      if (!active || !current || !visible(current)) { leave(); return 'none'; }
      enter();
      press(current);
      setTimeout(function () {
        if (current && !visible(current)) { current = null; var l = candidates(); if (l.length) select(startingPoint(l)); }
        drawRing();
      }, 350);
      return 'handled';
    },
    // Back. Closes an open player menu or leaves navigation; 'none' means exit the app.
    back: function () {
      if (!active) return 'none';
      var closer = candidates().filter(function (el) {
        var label = (el.getAttribute('aria-label') || el.textContent || '').trim().toLowerCase();
        return label === 'back' || label === 'close' || label === 'back to video';
      })[0];
      if (closer) { enter(); press(closer); current = null;
        setTimeout(function () { var l = candidates(); if (l.length) select(startingPoint(l)); }, 350);
        return 'handled'; }
      leave();
      return 'handled';
    }
  };
})();
