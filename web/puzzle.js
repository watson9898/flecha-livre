// Flecha Livre — geração dos tabuleiros (mesmas regras do app Android).
'use strict';

const LEVELS = 100;
const GAMES_PER_LEVEL = 5;
const TOTAL_GAMES = LEVELS * GAMES_PER_LEVEL;
const SHAPES = 8;
/** 0 = cima, 1 = direita, 2 = baixo, 3 = esquerda */
const DX = [0, 1, 0, -1];
const DY = [-1, 0, 1, 0];

/** Gerador de números aleatórios com semente: o mesmo nível/jogo gera sempre o mesmo tabuleiro. */
function Rng(seed) {
  let a = (seed >>> 0) || 1;
  const next = () => {
    a = (a + 0x6D2B79F5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
  return {
    next,
    double: (lo, hi) => lo + (hi - lo) * next(),
    int: (lo, hi) => lo + Math.floor(next() * (hi - lo)), // [lo, hi)
    pick: arr => arr[Math.floor(next() * arr.length)],
    shuffle(arr) { for (let i = arr.length - 1; i > 0; i--) { const j = Math.floor(next() * (i + 1)); [arr[i], arr[j]] = [arr[j], arr[i]]; } return arr; },
  };
}

/** Uma seta em forma de caminho: cells vai da cauda até a ponta (índices y*w+x); dir = direção da ponta. */
function makePiece(id, cells, dir, w) {
  const head = cells[cells.length - 1];
  return { id, cells, dir, w, len: cells.length, hx: head % w, hy: Math.floor(head / w) };
}

class Puzzle {
  constructor(w, h, pieces, mask) { this.w = w; this.h = h; this.pieces = pieces; this.mask = mask; }

  occupancy(alive) {
    const g = new Int32Array(this.w * this.h).fill(-1);
    for (const p of alive) for (const c of p.cells) g[c] = p.id;
    return g;
  }

  /** Células livres à frente da ponta antes de bater; -1 se o caminho até a borda está livre. */
  stepsToBlock(p, occ) {
    let x = p.hx + DX[p.dir], y = p.hy + DY[p.dir], steps = 0;
    while (x >= 0 && x < this.w && y >= 0 && y < this.h) {
      const o = occ[y * this.w + x];
      if (o !== -1 && o !== p.id) return steps;
      steps++; x += DX[p.dir]; y += DY[p.dir];
    }
    return -1;
  }

  blockerOf(p, occ) {
    const s = this.stepsToBlock(p, occ);
    if (s < 0) return -1;
    return occ[(p.hy + DY[p.dir] * (s + 1)) * this.w + (p.hx + DX[p.dir] * (s + 1))];
  }

  cellsToEdge(p) {
    switch (p.dir) { case 0: return p.hy + 1; case 1: return this.w - p.hx; case 2: return this.h - p.hy; default: return p.hx + 1; }
  }

  depth() {
    let alive = this.pieces.slice(), rounds = 0;
    while (alive.length) {
      const occ = this.occupancy(alive);
      const free = new Set(alive.filter(p => this.stepsToBlock(p, occ) < 0));
      if (!free.size) return 1e9;
      alive = alive.filter(p => !free.has(p));
      rounds++;
    }
    return rounds;
  }

  blockedAtStart() {
    const occ = this.occupancy(this.pieces);
    return this.pieces.filter(p => this.stepsToBlock(p, occ) >= 0).length;
  }

  score() { return this.depth() * 3 + this.blockedAtStart(); }
}

const progress = (level, game) => ((level - 1) * GAMES_PER_LEVEL + game) / (TOTAL_GAMES - 1);

/** Dificuldade cresce do jogo 1 do nível 1 até o jogo 5 do nível 100. */
function params(level, game) {
  const t = progress(level, game);
  const w = 20 + Math.round(t * 18);       // 20 .. 38 colunas
  const h = Math.round(w * 1.35);          // 27 .. 51 linhas
  return { w, h, fill: 0.90 + 0.08 * t, minLen: 3, maxLen: 9 + Math.round(t * 9) };
}

/** Formato do desenho: retângulo, triângulo, bolha, losango, blocos, coração, cruz, anel. */
function shapeOf(level, game) {
  return level === 1 && game === 0 ? 0 : (((level - 1) * GAMES_PER_LEVEL + game) * 5 + Math.floor(level / 7)) % SHAPES;
}

function makeMask(shape, w, h, rnd) {
  const m = new Uint8Array(w * h);
  const cx = (w - 1) / 2, cy = (h - 1) / 2;
  const k1 = rnd.double(0.08, 0.16), k2 = rnd.double(0.05, 0.12);
  const f1 = rnd.double(0, 6.28), f2 = rnd.double(0, 6.28);
  const blockSize = 5 + rnd.int(0, 3);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const nx = (x - cx) / (w / 2), ny = (y - cy) / (h / 2);
    let v;
    switch (shape) {
      case 1: v = Math.abs(nx) <= ((y + 0.5) / h) * 1.02; break; // triângulo
      case 2: { const a = Math.atan2(ny, nx); const r = 0.95 * (1 - k1 - k2 + k1 * Math.sin(3 * a + f1) + k2 * Math.cos(5 * a + f2)); v = Math.hypot(nx, ny) <= r + 0.02; break; }
      case 3: v = Math.abs(nx) + Math.abs(ny) <= 1.04; break; // losango
      case 4: v = x % (blockSize + 1) !== blockSize && y % (blockSize + 1) !== blockSize; break; // blocos
      case 5: { const hx = nx * 1.15, hy = -ny * 1.15 + 0.15; const q = hx * hx + hy * hy - 1; v = q * q * q - hx * hx * hy * hy * hy <= 0.02; break; } // coração
      case 6: v = Math.abs(nx) <= 0.42 || Math.abs(ny) <= 0.36; break; // cruz
      case 7: { const d = Math.hypot(nx, ny); v = d <= 1.02 && d >= 0.34; break; } // anel
      default: v = true;
    }
    m[y * w + x] = v ? 1 : 0;
  }
  return m;
}

/**
 * Cobre o desenho com caminhos tortuosos e depois simula a solução de fora para dentro,
 * escolhendo a ponta de cada seta no momento em que ela consegue sair. Assim todo tabuleiro tem solução,
 * e como tirar uma seta só libera espaço, qualquer ordem de setas livres também vence.
 */
function build(pr, mask, rnd) {
  const { w, h } = pr, n = w * h;
  const owner = new Int32Array(n).fill(-1);
  const paths = [];
  const freeNb = c => {
    const r = [], x = c % w, y = Math.floor(c / w);
    for (let d = 0; d < 4; d++) {
      const nx = x + DX[d], ny = y + DY[d];
      if (nx >= 0 && nx < w && ny >= 0 && ny < h) { const q = ny * w + nx; if (mask[q] && owner[q] === -1) r.push(q); }
    }
    return r;
  };
  const dirBetween = (a, b) => { for (let d = 0; d < 4; d++) if (b % w - a % w === DX[d] && Math.floor(b / w) - Math.floor(a / w) === DY[d]) return d; return -1; };

  // 1) caminhos sinuosos
  const order = [];
  for (let i = 0; i < n; i++) if (mask[i]) order.push(i);
  rnd.shuffle(order);
  for (const start of order) {
    if (owner[start] !== -1) continue;
    const id = paths.length, path = [start];
    owner[start] = id;
    const want = rnd.int(pr.minLen, pr.maxLen + 1);
    let lastDir = -1, growFront = false, stuckBoth = 0;
    while (path.length < want && stuckBoth < 2) {
      const end = growFront ? path[0] : path[path.length - 1];
      const nb = freeNb(end);
      if (!nb.length) { growFront = !growFront; stuckBoth++; lastDir = -1; continue; }
      stuckBoth = 0;
      let straight = null;
      if (lastDir >= 0) { const sx = end % w + DX[lastDir], sy = Math.floor(end / w) + DY[lastDir]; straight = nb.find(q => q % w === sx && Math.floor(q / w) === sy) ?? null; }
      const nxt = straight !== null && rnd.next() < 0.45 ? straight : rnd.pick(nb);
      lastDir = dirBetween(end, nxt);
      owner[nxt] = id;
      if (growFront) path.unshift(nxt); else path.push(nxt);
    }
    paths.push(path);
  }
  // caminhos de 1 célula: junta na ponta de um vizinho
  for (let id = 0; id < paths.length; id++) {
    const p = paths[id];
    if (p.length !== 1) continue;
    const c = p[0], x = c % w, y = Math.floor(c / w);
    for (const d of rnd.shuffle([0, 1, 2, 3])) {
      const nx = x + DX[d], ny = y + DY[d];
      if (nx < 0 || nx >= w || ny < 0 || ny >= h) continue;
      const q = ny * w + nx, o = owner[q];
      if (o < 0 || o === id || paths[o].length >= pr.maxLen + 3 || paths[o].length < 1) continue;
      const op = paths[o];
      if (op[0] === q) { op.unshift(c); owner[c] = o; p.length = 0; break; }
      if (op[op.length - 1] === q) { op.push(c); owner[c] = o; p.length = 0; break; }
    }
    if (p.length) { owner[c] = -1; p.length = 0; }
  }

  // 2) simula a saída de fora para dentro
  const alive = new Uint8Array(n);
  for (let c = 0; c < n; c++) alive[c] = owner[c] >= 0 ? 1 : 0;
  const clearRay = (c, d) => {
    let x = c % w + DX[d], y = Math.floor(c / w) + DY[d];
    while (x >= 0 && x < w && y >= 0 && y < h) { if (alive[y * w + x]) return false; x += DX[d]; y += DY[d]; }
    return true;
  };
  const result = [];
  const open = paths.filter(p => p.length).map(p => p.slice());
  while (open.length) {
    const opts = [];
    open.forEach((p, i) => {
      if (p.length === 1) { for (let d = 0; d < 4; d++) if (clearRay(p[0], d)) opts.push([i, p, d]); return; }
      const d1 = dirBetween(p[p.length - 2], p[p.length - 1]);
      if (clearRay(p[p.length - 1], d1)) opts.push([i, p, d1]);
      const d0 = dirBetween(p[1], p[0]);
      if (clearRay(p[0], d0)) opts.push([i, p.slice().reverse(), d0]);
    });
    if (!opts.length) {
      // travou: corta um caminho num ponto com saída livre
      let done = false;
      outer: for (let i = 0; i < open.length; i++) {
        const p = open[i];
        for (let k = 1; k < p.length - 1; k++) {
          const c = p[k];
          for (const [prev, other] of [[p[k - 1], k + 1], [p[k + 1], k - 1]]) {
            if (!clearRay(c, dirBetween(prev, c))) continue;
            const a = other > k ? p.slice(0, k + 1) : p.slice(k);
            const b = other > k ? p.slice(k + 1) : p.slice(0, k);
            open[i] = a; open.push(b); done = true; break outer;
          }
        }
      }
      if (!done) { const p = open.find(q => q.length > 1); open.push([p.pop()]); }
      continue;
    }
    const [i, cells, d] = rnd.pick(opts);
    result.push([cells, d]);
    for (const c of cells) alive[c] = 0;
    open.splice(i, 1);
  }
  return new Puzzle(w, h, result.map(([cells, d], id) => makePiece(id, cells, d, w)), mask);
}

function generatePuzzle(level, game) {
  const pr = params(level, game), t = progress(level, game);
  const mask = makeMask(shapeOf(level, game), pr.w, pr.h, Rng(level * 4099 + game * 61 + 3));
  const candidates = 3 + Math.floor(t * 5);
  let best = null, bestScore = -1;
  for (let k = 0; k < candidates; k++) {
    const pz = build(pr, mask, Rng(level * 7919 + game * 104729 + k * 31 + 17));
    const sc = pz.score();
    if (sc > bestScore) { best = pz; bestScore = sc; }
  }
  return best;
}

if (typeof module !== 'undefined') module.exports = { generatePuzzle, LEVELS, GAMES_PER_LEVEL, TOTAL_GAMES, DX, DY };
