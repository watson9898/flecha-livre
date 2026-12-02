// Flecha Livre — telas, tabuleiro (canvas), toques e progresso.
'use strict';

const $ = s => document.querySelector(s);
const app = $('#app');

// ---------------------------------------------------------------- progresso (no próprio aparelho)
const KEY = 'flechaLivre.v1';
const store = (() => {
  let d = {};
  try { d = JSON.parse(localStorage.getItem(KEY)) || {}; } catch (e) { d = {}; }
  const stars = new Array(TOTAL_GAMES).fill(0);
  String(d.estrelas || '').split('').forEach((c, i) => { if (i < TOTAL_GAMES) stars[i] = Math.max(0, Math.min(3, +c || 0)); });
  const save = () => localStorage.setItem(KEY, JSON.stringify({ estrelas: stars.join(''), tema: d.tema || 0, vibrar: d.vibrar !== false }));
  const idx = (l, g) => (l - 1) * GAMES_PER_LEVEL + g;
  return {
    get tema() { return d.tema || 0; }, set tema(v) { d.tema = v; save(); },
    stars: (l, g) => stars[idx(l, g)],
    levelStars: l => { let s = 0; for (let g = 0; g < GAMES_PER_LEVEL; g++) s += stars[idx(l, g)]; return s; },
    total: () => stars.reduce((a, b) => a + b, 0),
    unlocked: (l, g) => { const i = idx(l, g); return i === 0 || stars[i - 1] > 0; },
    levelDone: l => { for (let g = 0; g < GAMES_PER_LEVEL; g++) if (!stars[idx(l, g)]) return false; return true; },
    next() { let i = stars.findIndex(s => s === 0); if (i < 0) i = TOTAL_GAMES - 1; return [Math.floor(i / GAMES_PER_LEVEL) + 1, i % GAMES_PER_LEVEL]; },
    record(l, g, s) { const i = idx(l, g); if (s > stars[i]) { stars[i] = s; save(); } },
  };
})();

// ---------------------------------------------------------------- tema: 0 = sistema, 1 = claro, 2 = escuro
const mq = matchMedia('(prefers-color-scheme: dark)');
const isDark = () => store.tema === 2 || (store.tema === 0 && mq.matches);
function applyTheme() {
  document.documentElement.dataset.dark = isDark() ? '1' : '0';
  $('meta[name=theme-color]').content = isDark() ? '#101219' : '#F1EFEA';
}
mq.addEventListener?.('change', () => { applyTheme(); draw?.(); });
applyTheme();
const vibrate = ms => { try { navigator.vibrate?.(ms); } catch (e) { /* iPhone não vibra pelo navegador */ } };
const starsHTML = (n, cls = '') => `<span class="${cls}">${[0, 1, 2].map(i => `<span class="${i < n ? 'st-on' : 'st-off'}">${i < n ? '★' : '☆'}</span>`).join('')}</span>`;

// ---------------------------------------------------------------- navegação (o botão voltar do celular também funciona)
let screen = { name: 'home' };
function go(s, push = true) {
  stopLoop();
  screen = s;
  if (push) history.pushState(s, '');
  render();
}
history.replaceState(screen, '');
addEventListener('popstate', e => { hideDialog(); stopLoop(); screen = e.state || { name: 'home' }; render(); });
function back() { history.back(); }

function render() {
  if (screen.name === 'home') renderHome();
  else if (screen.name === 'level') renderLevel(screen.level);
  else renderPlay(screen.level, screen.game);
}

function renderHome() {
  const [nl, ng] = store.next();
  app.innerHTML = `
    <div class="head"><h1>Flecha Livre</h1><div class="sub">Toque nas setas com caminho livre. Sem anúncios.</div>
      <button class="theme" id="theme" aria-label="Tema">${['◐', '☀', '☾'][store.tema]}</button></div>
    <div class="row between" style="margin-top:12px">
      <span class="stars-total">★ ${store.total()} / ${TOTAL_GAMES * 3}</span>
      <button class="btn primary" id="cont">▶ Continuar · Nível ${nl} Jogo ${ng + 1}</button>
    </div>
    <div class="grid" id="grid">${Array.from({ length: LEVELS }, (_, i) => {
      const l = i + 1, open = store.unlocked(l, 0), done = store.levelDone(l);
      return `<button class="tile ${!open ? 'locked' : done ? 'done' : ''}" data-l="${l}" ${open ? '' : 'disabled'}>
        <b>${open ? l : '🔒'}</b>${open ? `<small>★ ${store.levelStars(l)}/15</small>` : ''}</button>`;
    }).join('')}</div>`;
  $('#theme').onclick = () => { store.tema = (store.tema + 1) % 3; applyTheme(); renderHome(); };
  $('#cont').onclick = () => go({ name: 'play', level: nl, game: ng });
  $('#grid').onclick = e => { const b = e.target.closest('[data-l]'); if (b && !b.disabled) go({ name: 'level', level: +b.dataset.l }); };
  const tile = $(`[data-l="${Math.max(1, nl - 10)}"]`);
  if (tile) $('#grid').scrollTop = tile.offsetTop - $('#grid').offsetTop - 12;
}

function renderLevel(level) {
  app.innerHTML = `
    <div class="row"><button class="btn outline" id="back">‹ Níveis</button><div class="level-title">Nível ${level}</div></div>
    <div style="margin-top:24px">${Array.from({ length: GAMES_PER_LEVEL }, (_, g) => {
      const open = store.unlocked(level, g);
      return `<button class="game-row ${open ? '' : 'locked'}" data-g="${g}" ${open ? '' : 'disabled'}>Jogo ${g + 1}
        <span class="stars">${open ? starsHTML(store.stars(level, g)) : '🔒'}</span></button>`;
    }).join('')}</div>
    <div class="hint-line">${level < LEVELS ? `Vença os 5 jogos para liberar o nível ${level + 1}.` : 'Último nível!'}</div>`;
  $('#back').onclick = back;
  app.onclick = e => { const b = e.target.closest('[data-g]'); if (b && !b.disabled) go({ name: 'play', level, game: +b.dataset.g }); };
}

// ---------------------------------------------------------------- partida
const MAX_LIVES = 3, BUMP_MS = 380;
let G = null, draw = null, raf = 0;
function stopLoop() { cancelAnimationFrame(raf); raf = 0; app.onclick = null; }

function newGame(level, game) {
  const puzzle = generatePuzzle(level, game);
  return { level, game, puzzle, alive: puzzle.pieces.slice(), occ: puzzle.occupancy(puzzle.pieces), flying: [], bumps: [],
    lives: MAX_LIVES, hints: 3, hintId: -1, finished: null, recorded: false, zoom: { s: 1, x: 0, y: 0 } };
}

function tapCell(cx, cy, now) {
  const pz = G.puzzle;
  if (G.finished !== null || cx < 0 || cy < 0 || cx >= pz.w || cy >= pz.h) return;
  const id = G.occ[cy * pz.w + cx];
  if (id < 0 || G.bumps.some(b => b.piece.id === id)) return;
  const p = G.alive.find(q => q.id === id);
  const steps = pz.stepsToBlock(p, G.occ);
  if (steps < 0) {
    G.alive = G.alive.filter(q => q !== p);
    G.occ = pz.occupancy(G.alive);
    if (G.hintId === id) G.hintId = -1;
    const travel = pz.cellsToEdge(p) + p.len;
    G.flying.push({ piece: p, start: now, duration: 160 + 22 * travel, travel });
    if (!G.alive.length) G.finished = true;
    vibrate(8);
  } else {
    G.bumps.push({ piece: p, start: now, steps, blocker: pz.blockerOf(p, G.occ) });
    G.lives--;
    if (G.lives <= 0) G.finished = false;
    vibrate([30, 40, 30]);
  }
  updateHud();
}

function useHint() {
  if (G.hints <= 0 || G.finished !== null) return;
  const free = G.alive.filter(p => G.puzzle.stepsToBlock(p, G.occ) < 0);
  if (!free.length) return;
  G.hintId = free[Math.floor(Math.random() * free.length)].id;
  G.hints--;
  updateHud();
}

function updateHud() {
  const done = G.puzzle.pieces.length - G.alive.length, total = G.puzzle.pieces.length;
  $('#prog').textContent = `${done} / ${total} setas · ${Math.floor(done * 100 / total)}%`;
  const l = Math.max(0, G.lives);
  $('#hearts').textContent = '♥'.repeat(l) + '♡'.repeat(MAX_LIVES - l);
  $('#hint').textContent = `💡 Dica (${G.hints})`;
  $('#hint').disabled = G.hints <= 0 || G.finished !== null;
  $('#fit').disabled = G.zoom.s <= 1.001;
}

function renderPlay(level, game) {
  G = newGame(level, game);
  app.innerHTML = `
    <div class="row play-head"><button class="btn outline" id="back" style="padding:10px 14px">‹</button>
      <div class="info"><b>Nível ${level} · Jogo ${game + 1}</b><small id="prog"></small></div><span class="hearts" id="hearts"></span></div>
    <div class="tip">Pinça para ampliar · arraste para mover</div>
    <canvas id="board"></canvas>
    <div class="controls"><button class="btn gold big" id="hint"></button><button class="btn outline" id="fit" aria-label="Ver tudo">⤢</button><button class="btn outline big" id="again">↻ Recomeçar</button></div>`;
  $('#back').onclick = back;
  $('#hint').onclick = useHint;
  $('#fit').onclick = () => { G.zoom = { s: 1, x: 0, y: 0 }; updateHud(); };
  $('#again').onclick = () => { G = newGame(level, game); updateHud(); };
  updateHud();
  setupBoard($('#board'));
}

// ---------------------------------------------------------------- desenho
function layout(W, H) {
  const pz = G.puzzle, pad = 10, z = G.zoom;
  const c0 = Math.min((W - 2 * pad) / (pz.w + 0.7), (H - 2 * pad) / (pz.h + 0.7));
  const ox0 = (W - c0 * pz.w) / 2, oy0 = (H - c0 * pz.h) / 2, cx = W / 2, cy = H / 2;
  return { ox: cx + (ox0 - cx) * z.s + z.x, oy: cy + (oy0 - cy) * z.s + z.y, c: c0 * z.s };
}

function setupBoard(cv) {
  const ctx = cv.getContext('2d');
  let W = 0, H = 0;
  const resize = () => {
    const r = cv.getBoundingClientRect(), dpr = Math.min(3, devicePixelRatio || 1);
    W = r.width; H = r.height; cv.width = Math.round(W * dpr); cv.height = Math.round(H * dpr);
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  };
  resize();
  new ResizeObserver(resize).observe(cv);

  const colors = () => isDark()
    ? { ink: '#E6E8F0', blocked: '#FF5A5F', hint: [61, 220, 132], bg: '#1B1E2A' }
    : { ink: '#23263A', blocked: '#E5383B', hint: [31, 170, 89], bg: '#FFFFFF' };

  function snake(l, p, s, color) {
    const c = l.c, n = p.len, w = p.w;
    const cxOf = i => p.cells[i] % w, cyOf = i => Math.floor(p.cells[i] / w);
    const pt = u => {
      let gx, gy;
      if (u <= n - 1) {
        const i = Math.max(0, Math.min(n - 1, Math.floor(u))), j = Math.min(n - 1, i + 1), f = u - i;
        gx = cxOf(i) + (cxOf(j) - cxOf(i)) * f; gy = cyOf(i) + (cyOf(j) - cyOf(i)) * f;
      } else { const k = u - (n - 1); gx = p.hx + DX[p.dir] * k; gy = p.hy + DY[p.dir] * k; }
      return [l.ox + (gx + 0.5) * c, l.oy + (gy + 0.5) * c];
    };
    const end = s + n - 1, dx = DX[p.dir], dy = DY[p.dir];
    ctx.beginPath();
    const p0 = pt(s); ctx.moveTo(p0[0], p0[1]);
    for (let u = Math.floor(s) + 1; u < end; u++) { const q = pt(u); ctx.lineTo(q[0], q[1]); }
    const head = pt(end);
    ctx.lineTo(head[0] - dx * c * 0.12, head[1] - dy * c * 0.12);
    const sw = Math.max(c * 0.10, 1.6);
    ctx.strokeStyle = color; ctx.lineWidth = sw; ctx.lineCap = 'round'; ctx.lineJoin = 'round'; ctx.stroke();
    const tip = c * 0.26 + sw * 0.5, half = c * 0.17 + sw * 0.6, bk = c * 0.12, px = -dy, py = dx;
    ctx.beginPath();
    ctx.moveTo(head[0] + dx * tip, head[1] + dy * tip);
    ctx.lineTo(head[0] - dx * bk + px * half, head[1] - dy * bk + py * half);
    ctx.lineTo(head[0] - dx * bk - px * half, head[1] - dy * bk - py * half);
    ctx.closePath(); ctx.fillStyle = color; ctx.fill();
  }

  draw = () => {
    if (!G) return;
    const now = performance.now(), pz = G.puzzle, l = layout(W, H), c = l.c, col = colors();
    G.flying = G.flying.filter(f => now - f.start <= f.duration + 400);
    G.bumps = G.bumps.filter(b => now - b.start <= BUMP_MS);
    ctx.clearRect(0, 0, W, H);
    const bw = c * pz.w, bh = c * pz.h, m = c * 0.3;
    ctx.fillStyle = col.bg;
    ctx.beginPath(); ctx.roundRect(l.ox - m, l.oy - m, bw + 2 * m, bh + 2 * m, c * 0.4); ctx.fill();
    const bumping = new Map(G.bumps.map(b => [b.piece.id, b])), flashing = new Set(G.bumps.map(b => b.blocker));
    const pulse = Math.sin(now / 150) * 0.5 + 0.5;
    for (const p of G.alive) {
      const b = bumping.get(p.id);
      let s = 0;
      if (b) { const ph = Math.min(1, Math.max(0, (now - b.start) / BUMP_MS)); s = (b.steps + 0.3) * Math.sin(Math.PI * ph); }
      const color = b || flashing.has(p.id) ? col.blocked : p.id === G.hintId ? `rgba(${col.hint.join(',')},${0.55 + 0.45 * pulse})` : col.ink;
      snake(l, p, s, color);
    }
    ctx.save();
    ctx.beginPath(); ctx.rect(l.ox - m, l.oy - m, bw + 2 * m, bh + 2 * m); ctx.clip();
    for (const f of G.flying) { const t = Math.min(1, Math.max(0, (now - f.start) / f.duration)); snake(l, f.piece, f.travel * (0.35 * t * t + 0.65 * t), col.ink); }
    ctx.restore();
    for (const f of G.flying) {
      const p = f.piece, edge = pz.cellsToEdge(p) - 0.5, exitT = f.start + f.duration * (edge / f.travel), e = (now - exitT) / 350;
      if (e < 0 || e > 1) continue;
      const ex = l.ox + (p.hx + 0.5 + DX[p.dir] * edge) * c, ey = l.oy + (p.hy + 0.5 + DY[p.dir] * edge) * c;
      const cc = `rgba(${col.hint.join(',')},${1 - e})`;
      ctx.strokeStyle = cc; ctx.lineWidth = c * 0.08 * (1 - e) + 1;
      ctx.beginPath(); ctx.arc(ex, ey, c * (0.15 + 0.6 * e), 0, Math.PI * 2); ctx.stroke();
      ctx.fillStyle = cc;
      for (let k = 0; k < 6; k++) { const a = k * Math.PI / 3, r = c * (0.25 + 0.7 * e); ctx.beginPath(); ctx.arc(ex + r * Math.cos(a), ey + r * Math.sin(a), c * 0.05 * (1 - e) + 1, 0, Math.PI * 2); ctx.fill(); }
    }
    // fim de jogo: espera as animações acabarem
    if (G.finished !== null && !G.flying.length && !G.bumps.length && !G.recorded) {
      G.recorded = true;
      if (G.finished) store.record(G.level, G.game, Math.max(0, Math.min(3, G.lives)));
      showResult();
    }
  };
  const loop = () => { draw(); raf = requestAnimationFrame(loop); };
  raf = requestAnimationFrame(loop);

  // ---- toques: tocar = escolher seta; um dedo arrasta (com zoom); dois dedos = pinça; rodinha do mouse = zoom
  const pts = new Map();
  let startDist = 0, startScale = 1, lastMid = null, moved = false, down = null;
  const pos = e => { const r = cv.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top]; };
  function zoomAt(cx, cy, newScale, panX = 0, panY = 0) {
    const z = G.zoom, ns = Math.max(1, Math.min(5, newScale)), k = ns / z.s;
    let x = (cx - W / 2) * (1 - k) + z.x * k + panX, y = (cy - H / 2) * (1 - k) + z.y * k + panY;
    const mx = (ns - 1) * W / 2 + 40, my = (ns - 1) * H / 2 + 40;
    x = Math.max(-mx, Math.min(mx, x)); y = Math.max(-my, Math.min(my, y));
    G.zoom = ns <= 1.001 ? { s: 1, x: 0, y: 0 } : { s: ns, x, y };
    $('#fit').disabled = G.zoom.s <= 1.001;
  }
  cv.onpointerdown = e => {
    cv.setPointerCapture(e.pointerId);
    pts.set(e.pointerId, pos(e));
    if (pts.size === 1) { down = pos(e); moved = false; lastMid = down; }
    if (pts.size === 2) { const [a, b] = [...pts.values()]; startDist = Math.hypot(a[0] - b[0], a[1] - b[1]); startScale = G.zoom.s; lastMid = [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2]; moved = true; }
  };
  cv.onpointermove = e => {
    if (!pts.has(e.pointerId)) return;
    pts.set(e.pointerId, pos(e));
    if (pts.size === 2) {
      const [a, b] = [...pts.values()], d = Math.hypot(a[0] - b[0], a[1] - b[1]), mid = [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2];
      zoomAt(mid[0], mid[1], startScale * d / (startDist || 1) , mid[0] - lastMid[0], mid[1] - lastMid[1]);
      startScale = G.zoom.s; startDist = d; lastMid = mid;
    } else if (pts.size === 1) {
      const p = pos(e);
      if (Math.hypot(p[0] - down[0], p[1] - down[1]) > 8) moved = true;
      if (moved && G.zoom.s > 1) zoomAt(p[0], p[1], G.zoom.s, p[0] - lastMid[0], p[1] - lastMid[1]);
      lastMid = p;
    }
  };
  const up = e => {
    if (!pts.has(e.pointerId)) return;
    pts.delete(e.pointerId);
    if (!pts.size && !moved && e.type === 'pointerup') {
      const [px, py] = pos(e), pz = G.puzzle, l = layout(W, H);
      // as linhas são finas: escolhe a célula com seta mais próxima do dedo
      const gx = (px - l.ox) / l.c - 0.5, gy = (py - l.oy) / l.c - 0.5, reach = Math.max(0.75, 22 / l.c), r = Math.ceil(reach);
      const bx = Math.round(gx), by = Math.round(gy);
      let best = -1, bestD = Infinity;
      for (let yy = by - r; yy <= by + r; yy++) for (let xx = bx - r; xx <= bx + r; xx++) {
        if (xx < 0 || yy < 0 || xx >= pz.w || yy >= pz.h || G.occ[yy * pz.w + xx] < 0) continue;
        const d = (xx - gx) ** 2 + (yy - gy) ** 2;
        if (d < bestD) { bestD = d; best = yy * pz.w + xx; }
      }
      if (best >= 0 && bestD <= reach * reach) tapCell(best % pz.w, Math.floor(best / pz.w), performance.now());
    }
    if (pts.size === 1) { lastMid = [...pts.values()][0]; }
  };
  cv.onpointerup = up; cv.onpointercancel = up;
  cv.onwheel = e => { e.preventDefault(); const [x, y] = pos(e); zoomAt(x, y, G.zoom.s * (e.deltaY < 0 ? 1.15 : 1 / 1.15)); };
}

// ---------------------------------------------------------------- resultado
function hideDialog() { $('#dialog').classList.add('hidden'); }
function showResult() {
  const { level, game } = G, won = G.finished;
  const next = game + 1 < GAMES_PER_LEVEL ? [level, game + 1] : level < LEVELS ? [level + 1, 0] : null;
  $('#dialogC').innerHTML = won
    ? `<h2>Tabuleiro limpo!</h2><div class="big-stars">${starsHTML(Math.min(3, G.lives))}</div>
       ${next ? `<button class="btn primary" id="dNext">${next[0] !== level ? `Nível ${next[0]} ▶` : 'Próximo jogo ▶'}</button>` : '<p style="color:var(--gold);font-weight:700">Você terminou os 100 níveis! 🏆</p>'}
       <button class="btn outline" id="dAgain">Jogar de novo</button><button class="btn outline" id="dBack">Voltar ao nível</button>`
    : `<h2>Sem vidas!</h2><p>Bateu 3 vezes em outra seta.</p>
       <button class="btn outline" id="dAgain">Tentar de novo</button><button class="btn outline" id="dBack">Voltar ao nível</button>`;
  $('#dialog').classList.remove('hidden');
  if (next && $('#dNext')) $('#dNext').onclick = () => { hideDialog(); history.replaceState({ name: 'play', level: next[0], game: next[1] }, ''); stopLoop(); screen = history.state; render(); };
  $('#dAgain').onclick = () => { hideDialog(); G = newGame(level, game); updateHud(); };
  $('#dBack').onclick = () => { hideDialog(); history.replaceState({ name: 'level', level }, ''); stopLoop(); screen = history.state; render(); };
}

render();
