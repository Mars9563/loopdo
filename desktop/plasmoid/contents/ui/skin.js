.pragma library
// How the widget's surfaces are drawn: the app's own corners, metal and lit screens, on glass.

/** The app's corner (look/Curve.kt): it eases in instead of jumping from straight to round. */
function soft(g, x, y, w, h, r, pill) {
    const m = pill ? .73644 : .7956, a = pill ? .387 : .56313, b = pill ? .138 : .10708;
    const rx = Math.max(0, Math.min(r * (pill ? 1.2 : 1.42), w / 2)), ry = Math.max(0, Math.min(pill ? r : r * 1.42, h / 2)), R = x + w, B = y + h;
    function turn(p) { const c = (q, s, t) => g.bezierCurveTo(q[0], q[1], s[0], s[1], t[0], t[1]); c(p(a, 1), p(m - b, m + b), p(m, m)); c(p(m + b, m - b), p(1, a), p(1, 0)); }
    g.moveTo(x + rx, y);
    g.lineTo(R - rx, y); turn((u, v) => [R - rx * (1 - u), y + ry * (1 - v)]);
    g.lineTo(R, B - ry); turn((u, v) => [R - rx * (1 - v), B - ry * (1 - u)]);
    g.lineTo(x + rx, B); turn((u, v) => [x + rx * (1 - u), B - ry * (1 - v)]);
    g.lineTo(x, y + ry); turn((u, v) => [x + rx * (1 - v), y + ry * (1 - u)]);
    g.closePath();
}
function rgba(c, a) { return Qt.rgba(c.r, c.g, c.b, a); }
function mix(a, b, t) { a = Qt.color(a); b = Qt.color(b); return Qt.rgba(a.r * t + b.r * (1 - t), a.g * t + b.g * (1 - t), a.b * t + b.b * (1 - t), 1); }
function col(c, a) { c = Qt.color(c); return Qt.rgba(c.r, c.g, c.b, a === undefined ? 1 : a); }

function fill(g, stops, x0, y0, x1, y1) { const f = g.createLinearGradient(x0, y0, x1, y1); stops.forEach((s) => f.addColorStop(s[0], s[1])); return f; }
/** An oval light, as CSS's radial-gradient(rx ry at cx cy). */
function light(g, cx, cy, rx, ry, c, a, end) {
    g.save(); g.translate(cx, cy); g.scale(1, ry / rx); const f = g.createRadialGradient(0, 0, 0, 0, 0, rx);
    f.addColorStop(0, col(c, a)); f.addColorStop(end || 1, col(c, 0)); g.fillStyle = f; g.fillRect(-4 * rx, -4 * rx, 8 * rx, 8 * rx); g.restore();
}
/** A ring between the edge and the edge moved in: how rims and inner shadows are made. */
function ring(g, x, y, w, h, r, pill, by, dy, paint) {
    g.save(); g.beginPath(); soft(g, x, y, w, h, r, pill); g.clip(); g.beginPath(); g.rect(x - 9, y - 9, w + 18, h + 18); soft(g, x + by, y + by + dy, w - 2 * by, h - 2 * by, Math.max(0, r - by), pill);
    g.fillRule = Qt.OddEvenFill; g.fillStyle = paint; g.fill(); g.restore();
}
function inner(g, x, y, w, h, r, depth, a) { for (let k = 1; k <= 5; k++) ring(g, x, y, w, h, r, false, depth * k / 5 * .5, depth * k / 5 * .25, Qt.rgba(0, 0, 0, a / 3.2)); }
function rim(g, x, y, w, h, r, pill, top, side) { ring(g, x, y, w, h, r, pill, 1, 0, fill(g, [[0, Qt.rgba(1, 1, 1, top)], [Math.min(.5, 14 / h), Qt.rgba(1, 1, 1, side)], [1, Qt.rgba(1, 1, 1, side)]], 0, y, 0, y + h)); }
/** The soft dark around a raised thing, outside of it only: what is glass stays clear. */
function under(g, x, y, w, h, r, pill, size, a) {
    for (let k = 1; k <= 4; k++) { const s = size * k / 4; g.save(); g.beginPath(); g.fillRule = Qt.OddEvenFill; g.rect(x - 60, y - 60, w + 120, h + 120); soft(g, x, y, w, h, r, pill); g.clip(); g.beginPath(); g.fillRule = Qt.WindingFill; soft(g, x - s * .7, y - s * .35, w + s * 1.4, h + s * 1.35, r + s * .7, pill); g.fillStyle = Qt.rgba(0, 0, 0, a / 4); g.fill(); g.restore(); }
}

const KIND = {
    sheet(g, w, h, r) {
        g.beginPath(); soft(g, 0, 0, w, h, r); g.fillStyle = fill(g, [[0, Qt.rgba(.10, .12, .18, .10)], [1, Qt.rgba(.04, .047, .086, .22)]], 0, 0, 0, h); g.fill();
        rim(g, 0, 0, w, h, r, false, .42, .13);
    },
    mask(g, w, h, r) { g.beginPath(); soft(g, 0, 0, w, h, r); g.fillStyle = "#fff"; g.fill(); },
    plain(g, w, h, r) { g.beginPath(); soft(g, 0, 0, w, h, r); g.fillStyle = fill(g, [[0, Qt.rgba(.10, .12, .18, .72)], [1, Qt.rgba(.04, .047, .086, .8)]], 0, 0, 0, h); g.fill(); rim(g, 0, 0, w, h, r, false, .34, .12); },
    bay(g, w, h, r) {
        g.beginPath(); soft(g, 0, 0, w, h, r); g.fillStyle = fill(g, [[0, Qt.rgba(.027, .035, .067, .52)], [1, Qt.rgba(.047, .055, .094, .46)]], 0, 0, 0, h); g.fill();
        inner(g, 0, 0, w, h, r, 11, .42); ring(g, 0, 0, w, h, r, false, 1, 0, Qt.rgba(0, 0, 0, .25));
    },
    /** A key of glass: habits, goal cards. */
    pad(g, w, h, r, o) {
        const p = 6; g.translate(p, p); w -= 2 * p; h -= 2 * p; under(g, 0, 0, w, h, r, false, 6, .34);
        g.beginPath(); soft(g, 0, 0, w, h, r);
        g.fillStyle = o.done ? fill(g, [[0, Qt.rgba(.125, .137, .188, .58)], [1, Qt.rgba(.07, .078, .118, .62)]], 0, 0, 0, h) : fill(g, [[0, Qt.rgba(.275, .294, .365, .55)], [1, Qt.rgba(.118, .13, .176, .64)]], 0, 0, 0, h); g.fill();
        if (o.done) { g.save(); g.beginPath(); soft(g, 0, 0, w, h, r); g.clip(); light(g, w / 2, h * 1.1, w * .9, h * .7, o.c, .42); g.restore();
            g.save(); g.beginPath(); soft(g, 0, 0, w, h, r); g.clip(); g.beginPath(); g.rect(-9, -9, w + 18, h + 18); soft(g, 0, -1.7, w, h, r); g.fillRule = Qt.OddEvenFill; g.fillStyle = col(o.c); g.fill(); g.restore(); }
        rim(g, 0, 0, w, h, r, false, o.done ? .14 : .2, .04); ring(g, -.5, -.5, w + 1, h + 1, r, false, .6, 0, Qt.rgba(0, 0, 0, .5));
    },
    /** The dish a lit screen lies in. */
    dish(g, w, h, r) { g.beginPath(); soft(g, 0, 0, w, h, r); g.fillStyle = fill(g, [[0, Qt.rgba(.149, .165, .22, .54)], [1, Qt.rgba(.07, .078, .122, .58)]], 0, 0, 0, h); g.fill(); rim(g, 0, 0, w, h, r, false, .2, .05); },
    lcd(g, w, h, r, o) {
        g.beginPath(); soft(g, 0, 1, w, h - 1, r); g.fillStyle = Qt.rgba(.886, .91, 1, .17); g.fill(); g.beginPath(); soft(g, 0, 0, w, h - 1.2, r); g.fillStyle = "#000"; g.fill();
        const x = 1.5; w -= 3; h -= 4; g.translate(x, x); r -= 1.5; g.save(); g.beginPath(); soft(g, 0, 0, w, h, r); g.clip(); g.fillStyle = Qt.rgba(.05, .06, .094, 1); g.fillRect(0, 0, w, h);
        light(g, w / 2, h * 1.12, w * 1.2, h * .6, o.c, .58, .7); light(g, w / 2, h * 1.08, w * .9, h * .34, o.c2, .75); g.restore(); inner(g, 0, 0, w, h, r, 9, .8);
        g.save(); g.beginPath(); soft(g, 0, 0, w, h, r); g.clip(); g.beginPath(); g.rect(-9, -9, w + 18, h + 18); soft(g, 0, -1.5, w, h, r); g.fillRule = Qt.OddEvenFill; g.fillStyle = mix(o.c, "#fff", .8); g.fill(); g.restore();
    },
    /** A metal key; pale = the one that saves. */
    key(g, w, h, r, o) {
        const p = 6; g.translate(p, p); w -= 2 * p; h -= 2 * p; const pill = h < 60; r = Math.min(r, h / 2); if (!o.down) under(g, 0, 0, w, h, r, pill, 6, .7);
        g.beginPath(); soft(g, 0, 0, w, h, r, pill); g.fillStyle = o.pale ? fill(g, [[0, "#d0d2d8"], [.45, "#a9abb2"], [1, "#8a8c94"]], w * .6, 0, w * .4, h) : o.on ? fill(g, [[0, "#4b4e5a"], [1, "#2a2c35"]], 0, 0, 0, h) : fill(g, [[0, "#5a5c65"], [.45, "#3c3e47"], [1, "#26282f"]], w * .6, 0, w * .4, h); g.fill();
        g.save(); g.beginPath(); soft(g, 0, 0, w, h, r, pill); g.clip(); light(g, w - 20, 0, 34, 13, "#fff", o.pale ? .7 : .24); if (o.on) light(g, w / 2, h * 1.25, w * .7, h, o.c, .55); g.restore();
        rim(g, 0, 0, w, h, r, pill, o.pale ? .95 : .4, .13); ring(g, -.6, -.6, w + 1.2, h + 1.2, r, pill, .6, 0, "#000");
    },
    well(g, w, h, r) { g.beginPath(); soft(g, 0, 0, w, h - 1, r); g.fillStyle = Qt.rgba(.012, .016, .035, .6); g.fill(); inner(g, 0, 0, w, h - 1, r, 8, .6); ring(g, 0, 0, w, h - 1, r, false, 1, 0, Qt.rgba(0, 0, 0, .4)); },
    card(g, w, h, r) { const p = 26; g.translate(p, p); w -= 2 * p; h -= 2 * p; under(g, 0, 0, w, h, r, false, 24, .5); g.beginPath(); soft(g, 0, 0, w, h, r); g.fillStyle = fill(g, [[0, "#272933"], [1, "#15161c"]], 0, 0, 0, h); g.fill(); rim(g, 0, 0, w, h, r, false, .3, .1); },
    disc(g, w, h, r, o) {
        const c = w / 2, R = w / 2 - 4; g.fillStyle = Qt.rgba(0, 0, 0, .5); g.beginPath(); g.ellipse(c - R, c - R + 3, 2 * R, 2 * R); g.fill();
        g.fillStyle = "#000"; g.beginPath(); g.ellipse(c - R - 1, c - R - 1, 2 * R + 2, 2 * R + 2); g.fill();
        g.fillStyle = o.on ? fill(g, [[0, "#050508"], [1, "#15161d"]], 0, 4, 0, h - 4) : fill(g, [[0, "#666a78"], [.12, "#40434f"], [1, "#1f2028"]], 0, 4, 0, h - 4); g.beginPath(); g.ellipse(c - R, c - R, 2 * R, 2 * R); g.fill();
        if (!o.on) { g.fillStyle = fill(g, [[0, "#3d404c"], [1, "#2a2c35"]], 0, 6, 0, h - 6); g.beginPath(); g.ellipse(c - R + 1.3, c - R + 1.6, 2 * R - 2.6, 2 * R - 2.6); g.fill(); } else light(g, c, c, R, R, o.c, .45);
    },
};
function paint(kind, g, w, h, r, o) { g.reset(); if (w > 2 && h > 2) KIND[kind](g, w, h, r, o); }

const TAU = Math.PI * 2;
function parts(g, list, cx, cy, r, w) {
    g.lineCap = "round"; const n = list.length;
    if (!n) { g.strokeStyle = Qt.rgba(.784, .84, .94, .13); g.lineWidth = w; g.lineCap = "butt"; for (let a = 0; a < TAU; a += 9 / r) { g.beginPath(); g.arc(cx, cy, r, a, a + 2 / r); g.stroke(); } return; }
    const gap = n > 1 ? (w + 3) / r : 0, each = TAU / n;
    list.forEach((p, i) => { const a = i * each + gap / 2 - Math.PI / 2, all = each - gap - (n === 1 ? .001 : 0), full = all * Math.max(.02, Math.min(1, p.share));
        const arc = (c, sweep, wide) => { g.strokeStyle = c; g.lineWidth = wide; g.beginPath(); g.arc(cx, cy, r, a, a + sweep); g.stroke(); };
        arc(col(p.c, .2), all, w); for (let k = 3; k > 0; k--) arc(col(p.c, .1), full, w + k * 2); arc(col(p.c), full, w); });
}
function sun(g, x, y, r) { const f = g.createRadialGradient(x, y, 0, x, y, r + 26); f.addColorStop(0, col("#ff6f52", .34)); f.addColorStop(.55, col("#ff6f52", .22)); f.addColorStop(1, col("#ff6f52", 0)); g.fillStyle = f; g.beginPath(); g.arc(x, y, r + 26, 0, TAU); g.fill();
    g.fillStyle = fill(g, [[0, "#ffb04a"], [.5, "#ff5f4c"], [1, "#e03a86"]], 0, y - r, 0, y + r); g.beginPath(); g.arc(x, y, r, 0, TAU); g.fill(); }
function dot(g, x, y, r, c) { g.fillStyle = c; g.beginPath(); g.arc(x, y, r, 0, TAU); g.fill(); }
/** A goal's disc, in 120ths. */
function goal(g, w, o) {
    g.reset(); g.scale(w / 120, w / 120); if (o.face === "place") return sun(g, 60, 60, 38);
    const now = o.face === "now", r = now ? 44 : 41; dot(g, 60, 63, r + 2, Qt.rgba(0, 0, 0, .5)); dot(g, 60, 60, r, fill(g, [[0, "#777b8a"], [.4, "#363944"], [1, "#16171c"]], 0, 60 - r, 0, 60 + r)); dot(g, 60, 60, r - 3, fill(g, [[0, "#454854"], [1, "#2a2c35"]], 0, 63 - r, 0, 57 + r));
    if (now) parts(g, o.parts, 60, 60, 52, 8); else { g.strokeStyle = o.face === "passed" ? "#ffe9a8" : Qt.rgba(.784, .84, .94, .2); g.lineWidth = o.face === "passed" ? 2.5 : 1.5; g.beginPath(); g.arc(60, 60, r, 0, TAU); g.stroke(); }
}
/** The steps of a chain on their rail, in a box of 344 by 104. */
function chain(g, w, o) {
    g.reset(); g.scale(w / 344, w / 344); const s = o.stops, X = (i) => 34 + i * 276 / Math.max(1, s.length - 1), y = 48;
    [["#000", 7], ["#3d404d", 3]].forEach((l) => { g.strokeStyle = l[0]; g.lineWidth = l[1]; g.beginPath(); g.moveTo(X(0), y); g.lineTo(X(s.length - 1), y); g.stroke(); });
    s.forEach((q, i) => { const x = X(i), now = q.face === "now"; if (q.face === "place") return sun(g, x, y, 22);
        const r = now ? 27 : 19; dot(g, x, y, r + 1, "#000"); dot(g, x, y, r, "#0c0d12"); dot(g, x, y, now ? 20 : 17, fill(g, [[0, "#454854"], [1, "#2a2c35"]], 0, 30, 0, 66));
        if (now) parts(g, o.parts, x, y, 24, 4.5); else { g.strokeStyle = q.face === "passed" ? "#ffe9a8" : Qt.rgba(.784, .84, .94, .22); g.lineWidth = q.face === "passed" ? 2 : 1; g.beginPath(); g.arc(x, y, 17.5, 0, TAU); g.stroke(); } });
}
/** The turning knob of a counted habit, in 60ths. */
function knob(g, w, p, c) {
    g.reset(); g.scale(w / 60, w / 60); const n = 11;
    for (let i = 0; i < n; i++) { const t = (-135 + i * 27) * Math.PI / 180, x = 30 + Math.sin(t) * 27.5, y = 30 - Math.cos(t) * 27.5, on = p > 0 && i / (n - 1) <= p + .001; if (on) dot(g, x, y, 3, col(c, .28)); dot(g, x, y, 1.5, on ? col(c) : "#3d404c"); }
    dot(g, 30, 33, 21, Qt.rgba(0, 0, 0, .55)); dot(g, 30, 30, 20.5, "#050508"); dot(g, 30, 30, 19.5, fill(g, [[0, "#777b8a"], [.4, "#363944"], [1, "#16171c"]], 0, 10, 0, 50)); dot(g, 30, 30, 16, fill(g, [[0, "#454854"], [1, "#2a2c35"]], 0, 14, 0, 46));
    const t = (-135 + Math.max(0, Math.min(1.04, p)) * 270) * Math.PI / 180, q = (r) => [30 + Math.sin(t) * r, 30 - Math.cos(t) * r]; g.lineCap = "round";
    [[col(c, .25), 7], [col(c), 3.4]].forEach((l) => { g.strokeStyle = l[0]; g.lineWidth = l[1]; g.beginPath(); g.moveTo(q(12.5)[0], q(12.5)[1]); g.lineTo(q(5.5)[0], q(5.5)[1]); g.stroke(); });
}

/** One hump of light for a thing done. */
function hump(g, w, Y, h, m, a) {
    const s = .020 + .012 * a, X = (t) => t * w; if (a < .02) return; g.fillStyle = fill(g, [[0, m.hue[0]], [1, m.hue[1]]], 0, Y(a), 0, h);
    g.beginPath(); g.moveTo(X(m.at - s * 3.2), h); for (let i = -32; i <= 32; i++) { const t = i / 10 * s; g.lineTo(X(m.at + t), Y(a * Math.exp(-((t / s) ** 2) / 2))); } g.lineTo(X(m.at + s * 3.2), h); g.closePath(); g.fill();
}
function usual(g, w, h, d) {
    g.reset(); const top = 17, Y = (a) => h - a * (h - top - 3), u = d.usual || [];
    (d.hours || []).forEach((q) => { const x = Math.round(q.at * w) + .5; g.strokeStyle = Qt.rgba(.784, .824, .94, .12); g.lineWidth = 1; g.beginPath(); g.moveTo(x, 16); g.lineTo(x, h); g.stroke(); });
    if (u.length < 2) return; g.fillStyle = fill(g, [[0, Qt.rgba(.698, .725, .824, .55)], [1, Qt.rgba(.47, .494, .588, .22)]], 0, top, 0, h); g.beginPath(); g.moveTo(0, h);
    const p = u.map((a, i) => [i * w / (u.length - 1), Y(a)]); g.lineTo(p[0][0], p[0][1]); for (let i = 1; i < p.length; i++) { const x = (p[i - 1][0] + p[i][0]) / 2; g.bezierCurveTo(x, p[i - 1][1], x, p[i][1], p[i][0], p[i][1]); } g.lineTo(w, h); g.closePath(); g.fill();
}

/** The glass of water (life/v2/life.js): lvl = 0..1.06 of the target, amp = how much it still moves, pour = the stream. */
function glass(g, w, h, t, lvl, amp, pour) {
    g.reset(); const gh = h - 10, gw = Math.min(w * .72, gh * .8), cx = w / 2, top = 5, bot = top + gh - 4, bw = gw * .74, foot = 6, wall = 3, X = (y, s) => cx + s * (bw + (gw - bw) * (bot - y) / (bot - top)) / 2;
    const brim = top + gh * .1, base = bot - foot, sy = base - (base - brim) * lvl, A = Math.min(4, amp * 4), wave = (x) => sy + A * Math.sin((x - cx) / gw * 5 + t / 130) * Math.cos(t / 210), oval = (x, y, a, b) => { g.beginPath(); g.ellipse(x - a, y - b, 2 * a, 2 * b); };
    g.fillStyle = Qt.rgba(.588, .725, 1, .10); oval(cx, bot + 3, gw * .52, 4); g.fill();
    if (lvl > .005) {
        g.fillStyle = fill(g, [[0, "#8fbcff"], [.12, "#5f97ee"], [1, "#234a8c"]], 0, sy, 0, base); const l = X(sy, -1) + wall, r = X(sy, 1) - wall, bl = X(base, -1) + wall, br = X(base, 1) - wall;
        g.beginPath(); g.moveTo(l, wave(l)); for (let i = 1; i <= 24; i++) { const x = l + (r - l) * i / 24; g.lineTo(x, wave(x)); } g.lineTo(br, base - 3); g.quadraticCurveTo(br, base, br - 4, base); g.lineTo(bl + 4, base); g.quadraticCurveTo(bl, base, bl, base - 3); g.closePath(); g.fill();
        g.fillStyle = Qt.rgba(.77, .863, 1, A > .8 ? .2 : .5); oval(cx, sy, (r - l) / 2, 2.5); g.fill();
    }
    if (pour > 0) { const ww = 4 * Math.min(1, pour * 3); g.fillStyle = fill(g, [[0, Qt.rgba(.56, .737, 1, 0)], [.2, Qt.rgba(.667, .8, 1, .9)], [1, Qt.rgba(.77, .863, 1, .9)]], 0, 0, 0, sy); g.fillRect(cx - ww / 2 + Math.sin(t / 60) * .7, 0, ww, sy + 2); }
    g.lineWidth = 1.3; g.strokeStyle = fill(g, [[0, Qt.rgba(.88, .92, 1, .75)], [.5, Qt.rgba(.88, .92, 1, .25)], [1, Qt.rgba(.88, .92, 1, .6)]], cx - gw / 2, 0, cx + gw / 2, 0);
    g.beginPath(); g.moveTo(X(top, -1), top); g.lineTo(X(bot, -1), bot - 5); g.quadraticCurveTo(X(bot, -1), bot, X(bot, -1) + 6, bot); g.lineTo(X(bot, 1) - 6, bot); g.quadraticCurveTo(X(bot, 1), bot, X(bot, 1), bot - 5); g.lineTo(X(top, 1), top); g.stroke(); g.lineWidth = 1; oval(cx, top, gw / 2, 2); g.stroke();
    g.fillStyle = Qt.rgba(1, 1, 1, .2); g.beginPath(); g.moveTo(X(brim, -1) + gw * .1, brim); g.lineTo(X(brim, -1) + gw * .16, brim); g.lineTo(X(base, -1) + gw * .14, base - 10); g.lineTo(X(base, -1) + gw * .1, base - 10); g.closePath(); g.fill();
}
