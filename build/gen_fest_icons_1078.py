#!/usr/bin/env python3
# v1078: 36 张节日/节气桌面图标按腊八工艺重画
# （4x 超采样 768 -> 192、渐变底 + 元素实物形 +
# 高光），弃 v1073 的 PIL 简笔版。大雪/腊八不跑
# 本脚本（原图不动）。
# 口径与 FestSkin 精修景一致：每张 = 当节景色渐
# 变圆角底 + 标志元素精画（形状/渐变/高光）。
import math
import os
from PIL import Image, ImageDraw, ImageFilter

SS = 768          # supersample canvas
OUT = 192
RES = os.path.expanduser(
    "~/workspace/flymebobo-next/build/apktool/res/"
    "mipmap-xxxhdpi")


def hx(c):
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))


def mix(a, b, f):
    return tuple(int(a[i] + (b[i] - a[i]) * f)
                 for i in range(3))


WHITE = (255, 255, 255)
BLACK = (0, 0, 0)


def vgrad(w, h, stops):
    """stops: [(pos0..1, (r,g,b)), ...] vertical."""
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    for y in range(h):
        t = y / max(1, h - 1)
        for i in range(len(stops) - 1):
            p0, c0 = stops[i]
            p1, c1 = stops[i + 1]
            if p0 <= t <= p1:
                f = 0 if p1 == p0 else (t - p0) / (p1 - p0)
                d.line([(0, y), (w, y)], fill=mix(c0, c1, f))
                break
    return img


def hgrad(w, h, stops):
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    for x in range(w):
        t = x / max(1, w - 1)
        for i in range(len(stops) - 1):
            p0, c0 = stops[i]
            p1, c1 = stops[i + 1]
            if p0 <= t <= p1:
                f = 0 if p1 == p0 else (t - p0) / (p1 - p0)
                d.line([(x, 0), (x, h)], fill=mix(c0, c1, f))
                break
    return img


def base_icon(top, bot, horizon=None):
    """圆角方底：深顶 -> 景底 -> 地平线提亮。"""
    stops = [(0.0, hx(top)), (0.55, hx(bot))]
    if horizon:
        stops.append((1.0, hx(horizon)))
    else:
        stops.append((1.0, mix(hx(bot), hx(top), 0.35)))
    img = vgrad(SS, SS, stops).convert("RGBA")
    mask = Image.new("L", (SS, SS), 0)
    md = ImageDraw.Draw(mask)
    rad = int(SS * 0.225)
    md.rounded_rectangle([4, 4, SS - 5, SS - 5],
                         radius=rad, fill=255)
    out = Image.new("RGBA", (SS, SS), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


def glow(img, cx, cy, r, color, alpha):
    """径向光晕（模糊圆）。"""
    layer = Image.new("RGBA", (SS, SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.ellipse([cx - r, cy - r, cx + r, cy + r],
              fill=color + (alpha,))
    layer = layer.filter(ImageFilter.GaussianBlur(r * 0.45))
    img.alpha_composite(layer)


def shape_grad(img, mask, box, stops, horizontal=True):
    """按 mask 贴一块渐变（box=渐变范围）。"""
    x0, y0, x1, y1 = [int(v) for v in box]
    w = max(2, x1 - x0)
    h = max(2, y1 - y0)
    g = hgrad(w, h, stops) if horizontal else vgrad(w, h, stops)
    img.paste(g.convert("RGBA"), (x0, y0),
              mask.crop((x0, y0, x1, y1)))


def ell_mask(box):
    m = Image.new("L", (SS, SS), 0)
    ImageDraw.Draw(m).ellipse(box, fill=255)
    return m


def poly_mask(pts):
    m = Image.new("L", (SS, SS), 0)
    ImageDraw.Draw(m).polygon(pts, fill=255)
    return m


def save(img, name):
    img.resize((OUT, OUT), Image.LANCZOS).save(
        os.path.join(RES, "ic_fest_%s.png" % name))
    print("icon", name)


def lantern(img, cx, top, w, body, trim, squish=1.04):
    d = ImageDraw.Draw(img)
    glow(img, cx, top + w * (0.14 + squish / 2), w * 0.62,
         hx(trim), 90)
    d = ImageDraw.Draw(img)
    cord = w * 0.14
    btop = top + cord
    bh = w * squish
    d.line([cx, top, cx, btop], fill=mix(hx(trim), BLACK, 0.3),
           width=max(3, int(w * 0.02)))
    box = [cx - w / 2, btop, cx + w / 2, btop + bh]
    shape_grad(img, ell_mask(box), box,
               [(0.0, mix(hx(body), BLACK, 0.42)),
                (0.5, mix(hx(body), WHITE, 0.30)),
                (1.0, mix(hx(body), BLACK, 0.42))])
    d = ImageDraw.Draw(img)
    for f in (0.30, 0.58, 0.82):
        rx = w / 2 * f
        d.ellipse([cx - rx, btop, cx + rx, btop + bh],
                  outline=mix(hx(body), BLACK, 0.45) + (110,),
                  width=max(2, int(w * 0.012)))
    d.line([cx, btop, cx, btop + bh],
           fill=mix(hx(body), BLACK, 0.45) + (110,),
           width=max(2, int(w * 0.012)))
    capw = w * 0.36
    caph = w * 0.085
    d.polygon([(cx - capw / 2, btop + caph),
               (cx - capw * 0.36, btop),
               (cx + capw * 0.36, btop),
               (cx + capw / 2, btop + caph)],
              fill=mix(hx(trim), hx("7A4A10"), 0.25))
    by = btop + bh
    d.polygon([(cx - capw / 2, by - caph),
               (cx - capw * 0.36, by),
               (cx + capw * 0.36, by),
               (cx + capw / 2, by - caph)],
              fill=mix(hx(trim), hx("7A4A10"), 0.25))
    d.ellipse([cx - w * 0.03, by + w * 0.015,
               cx + w * 0.03, by + w * 0.075],
              fill=hx(trim))
    for i in range(-2, 3):
        tx = cx + i * w * 0.045
        d.line([tx, by + w * 0.06, tx, by + w * 0.20],
               fill=mix(hx(body), hx(trim), 0.4),
               width=max(2, int(w * 0.014)))


def wheat(img, x, base, h, gold, lean=0.05):
    d = ImageDraw.Draw(img)
    top_x = x + lean * h
    ear_bot = base - h * 0.52
    ear_top = base - h * 0.98
    for i in range(5):
        f = i / 4
        sx = x + (top_x - x) * (0.55 + f * 0.4)
        sy = base - h * (0.55 + f * 0.38)
        d.line([sx, sy, sx + (f - 0.5) * h * 0.05
                + lean * h * 0.3, sy - h * 0.20],
               fill=mix(hx(gold), WHITE, 0.25) + (160,),
               width=max(2, int(h * 0.005)))
    d.line([x, base, top_x, base - h],
           fill=mix(hx(gold), hx("6E4E10"), 0.35),
           width=max(3, int(h * 0.016)))
    grains = 7
    for i in range(grains):
        f = i / (grains - 1)
        gy = ear_bot + (ear_top - ear_bot) * f
        gx = x + lean * h * (0.52 + f * 0.46)
        gr = h * (0.055 - f * 0.013)
        for side in (-1, 1):
            cx = gx + side * gr * 0.55
            pts = []
            for a in range(0, 360, 30):
                t = math.radians(a + side * 32)
                rx = gr * 0.42 * math.cos(t)
                ry = gr * math.sin(t)
                pts.append((cx + rx * math.cos(math.radians(side * 32))
                            - ry * math.sin(math.radians(side * 32)),
                            gy + rx * math.sin(math.radians(side * 32))
                            + ry * math.cos(math.radians(side * 32))))
            d.polygon(pts, fill=mix(hx(gold), WHITE,
                                    0.10 + f * 0.12))


def blossom_flower(d, cx, cy, r, petal, center):
    for i in range(5):
        a = -math.pi / 2 + math.pi * 2 * i / 5
        px = cx + math.cos(a) * r * 0.52
        py = cy + math.sin(a) * r * 0.52
        d.ellipse([px - r * 0.52, py - r * 0.52,
                   px + r * 0.52, py + r * 0.52],
                  fill=hx(petal))
    d.ellipse([cx - r * 0.42, cy - r * 0.42,
               cx + r * 0.42, cy + r * 0.42],
              fill=mix(hx(petal), WHITE, 0.25))
    d.ellipse([cx - r * 0.20, cy - r * 0.20,
               cx + r * 0.20, cy + r * 0.20],
              fill=hx(center))


def blossom_branch(img, x, y, ln, branch, petal, center,
                   fr, flowers=6):
    d = ImageDraw.Draw(img)
    pts = []
    for i in range(21):
        t = i / 20
        px = x + ln * (0.45 * t * (1 - t) * 2 * 0.5
                       + 0.78 * t * t + 0.0 * t)
        px = x + ln * t * (0.9 - 0.12 * t)
        py = y + ln * (-0.06 * 4 * t * (1 - t) * 0.25
                       + 0.10 * t * t)
        pts.append((px, py))
    d.line(pts, fill=hx(branch), width=max(4, int(ln * 0.026)))
    pos = [(0.16, -0.015), (0.34, 0.03), (0.52, -0.10),
           (0.66, -0.165), (0.80, 0.085), (0.95, 0.10)]
    for i in range(min(flowers, len(pos))):
        fx = x + pos[i][0] * ln
        fy = y + pos[i][1] * ln
        blossom_flower(d, fx, fy,
                       fr * (0.8 + (i % 3) * 0.22),
                       petal, center)


def chrys(img, cx, cy, r, petal, center, rot=0.4):
    d = ImageDraw.Draw(img)
    for ring, (rr, n) in enumerate(((1.0, 14), (0.62, 11))):
        for i in range(n):
            a = rot + math.pi * 2 * i / n + ring * 0.22
            px = cx + math.cos(a) * r * rr * 0.55
            py = cy + math.sin(a) * r * rr * 0.55
            w2 = r * rr * 0.52
            h2 = r * rr * 0.13
            pts = []
            for t in range(0, 360, 45):
                ta = math.radians(t)
                ex = w2 * math.cos(ta)
                ey = h2 * math.sin(ta)
                pts.append((px + ex * math.cos(a)
                            - ey * math.sin(a),
                            py + ex * math.sin(a)
                            + ey * math.cos(a)))
            col = hx(petal) if ring == 0 else mix(
                hx(petal), WHITE, 0.22)
            d.polygon(pts, fill=col)
    d.ellipse([cx - r * 0.2, cy - r * 0.2, cx + r * 0.2,
               cy + r * 0.2], fill=hx(center))


def _petal_pts(px, wy, top, pw):
    """Pointed petal outline from two quadratic
    curves (sampled)."""
    pts = []
    # right edge: base-right -> tip
    for i in range(9):
        t = i / 8
        # quad from (pw*0.55, 0) ctrl (pw, (top-wy)*0.45) to (0, top-wy)
        x = (1 - t) ** 2 * pw * 0.55 + 2 * (1 - t) * t * pw \
            + t * t * 0
        y = (1 - t) ** 2 * 0 + 2 * (1 - t) * t * (top - wy) * 0.45 \
            + t * t * (top - wy)
        pts.append((px + x, wy + y))
    for i in range(7, -1, -1):
        t = i / 8
        x = (1 - t) ** 2 * -pw * 0.55 + 2 * (1 - t) * t * -pw \
            + t * t * 0
        y = (1 - t) ** 2 * 0 + 2 * (1 - t) * t * (top - wy) * 0.45 \
            + t * t * (top - wy)
        pts.append((px + x, wy + y))
    return pts


def lotus(img, cx, wy, s, petal, leaf):
    d = ImageDraw.Draw(img)
    d.pieslice([cx - s * 0.62, wy - s * 0.30,
                cx + s * 0.62, wy + s * 0.30],
               start=160, end=380, fill=mix(hx(leaf), BLACK, 0.15))
    for dx, hh, light in ((-0.36, 0.32, 0.05),
                          (0.36, 0.32, 0.05),
                          (-0.19, 0.46, 0.14),
                          (0.19, 0.46, 0.14),
                          (0.0, 0.58, 0.28)):
        px = cx + dx * s
        top = wy - hh * s
        pw = s * 0.125
        pts = _petal_pts(px, wy, top, pw)
        box = [px - pw, top, px + pw, wy]
        shape_grad(img, poly_mask(pts), box,
                   [(0.0, mix(hx(petal), WHITE, light)),
                    (1.0, mix(hx(petal), hx("7A2A4A"), 0.25))],
                   horizontal=False)
        d = ImageDraw.Draw(img)
    d.ellipse([cx - s * 0.075, wy - s * 0.20,
               cx + s * 0.075, wy - s * 0.10],
              fill=hx("F2C14E"))


def maple(img, cx, cy, s, color):
    d = ImageDraw.Draw(img)
    pts_rel = [(0, -0.52), (0.10, -0.30), (0.26, -0.42),
               (0.28, -0.20), (0.50, -0.22), (0.38, -0.02),
               (0.52, 0.10), (0.30, 0.14), (0.34, 0.34),
               (0.14, 0.24), (0.05, 0.40), (-0.05, 0.40),
               (-0.14, 0.24), (-0.34, 0.34), (-0.30, 0.14),
               (-0.52, 0.10), (-0.38, -0.02), (-0.50, -0.22),
               (-0.28, -0.20), (-0.26, -0.42), (-0.10, -0.30)]
    pts = [(cx + px * s, cy + py * s) for px, py in pts_rel]
    box = [cx - s * 0.52, cy - s * 0.52, cx + s * 0.52,
           cy + s * 0.52]
    shape_grad(img, poly_mask(pts), box,
               [(0.0, mix(hx(color), WHITE, 0.16)),
                (1.0, mix(hx(color), hx("3A1408"), 0.22))],
               horizontal=False)
    d = ImageDraw.Draw(img)
    for vx, vy in ((0, -0.48), (0.46, -0.18), (-0.46, -0.18),
                   (0.30, 0.30), (-0.30, 0.30)):
        d.line([cx, cy + s * 0.30, cx + vx * s, cy + vy * s],
               fill=mix(hx(color), hx("3A1408"), 0.4) + (150,),
               width=max(2, int(s * 0.016)))
    d.line([cx, cy + s * 0.36, cx - s * 0.05, cy + s * 0.56],
           fill=mix(hx(color), hx("3A1408"), 0.4),
           width=max(3, int(s * 0.02)))


def firework(d, cx, cy, r, color, alpha=200, rays=12,
             rot=0.3):
    for i in range(rays):
        a = rot + math.pi * 2 * i / rays
        x1 = cx + math.cos(a) * r * 0.30
        y1 = cy + math.sin(a) * r * 0.30
        x2 = cx + math.cos(a) * r
        y2 = cy + math.sin(a) * r
        d.line([x1, y1, x2, y2], fill=hx(color) + (alpha,),
               width=max(3, int(r * 0.05)))
        d.ellipse([x2 - r * 0.05, y2 - r * 0.05,
                   x2 + r * 0.05, y2 + r * 0.05],
                  fill=hx(color) + (alpha,))
    d.ellipse([cx - r * 0.1, cy - r * 0.1, cx + r * 0.1,
               cy + r * 0.1],
              fill=mix(hx(color), WHITE, 0.5) + (alpha,))


def tree_xmas(img, cx, base, h, green):
    d = ImageDraw.Draw(img)
    wmax = h * 0.62
    gw = h * 0.11
    d.rectangle([cx - wmax * 0.52, base - gw * 0.8,
                 cx - wmax * 0.52 + gw, base], fill=hx("B03030"))
    d.rectangle([cx + wmax * 0.30, base - gw * 0.62,
                 cx + wmax * 0.30 + gw * 0.78, base],
                fill=hx("3E6EA5"))
    d.rectangle([cx - wmax * 0.52 + gw * 0.42, base - gw * 0.8,
                 cx - wmax * 0.52 + gw * 0.58, base],
                fill=hx("F5C15C"))
    d.rectangle([cx - h * 0.022, base - h * 0.09,
                 cx + h * 0.022, base], fill=hx("4A2E18"))
    tiers = ((0.06, 0.44, 1.0), (0.34, 0.68, 0.74),
             (0.60, 0.90, 0.46))
    for tb, tt, tw in tiers:
        yb = base - h * tb
        yt = base - h * tt
        half = wmax / 2 * tw
        pts = [(cx, yt)]
        seg = 7
        for i in range(1, seg + 1):
            f = i / seg
            pts.append((cx - half + 2 * half * f,
                        yt + (yb - yt) * f
                        + (h * 0.018 if i % 2 == 0
                           else -h * 0.006)))
        pts += [(cx + half, yb), (cx - half, yb)]
        box = [cx - half, yt, cx + half, yb]
        shape_grad(img, poly_mask(pts), box,
                   [(0.0, mix(hx(green), WHITE, 0.10)),
                    (1.0, mix(hx(green), BLACK, 0.30))],
                   horizontal=False)
        d = ImageDraw.Draw(img)
        snow = []
        for i in range(7):
            f = i / 6
            snow.append((cx - half * 0.94 + 2 * half * 0.94 * f,
                         yb - h * 0.012
                         + (h * 0.012 if i % 2 == 0
                            else -h * 0.004)))
        d.line(snow, fill=(242, 247, 251, 150),
               width=max(3, int(h * 0.016)))
    orn = ["E0402E", "F5C15C", "5C9AE0", "F2F2F2", "E88AC0"]
    for i in range(11):
        f = (i * 0.61803) % 1
        fy = 0.16 + ((i * 0.75488) % 1) * 0.66
        maxhalf = wmax / 2 * (0.94 if fy < 0.40 else
                              0.68 if fy < 0.66 else 0.40)
        ox = (f * 2 - 1) * maxhalf * 0.82
        ocx = cx + ox
        ocy = base - h * fy
        orr = h * 0.020
        d.ellipse([ocx - orr, ocy - orr, ocx + orr,
                   ocy + orr], fill=hx(orn[i % 5]))
        d.ellipse([ocx - orr * 0.64, ocy - orr * 0.66,
                   ocx - orr * 0.06, ocy - orr * 0.08],
                  fill=(255, 255, 255, 180))
    sr = h * 0.045
    sy = base - h * 0.955
    pts = [(cx, sy - sr), (cx + sr * 0.26, sy - sr * 0.26),
           (cx + sr, sy), (cx + sr * 0.26, sy + sr * 0.26),
           (cx, sy + sr), (cx - sr * 0.26, sy + sr * 0.26),
           (cx - sr, sy), (cx - sr * 0.26, sy - sr * 0.26)]
    d.polygon(pts, fill=hx("F5C15C"))


def willow(img, x, base, h, trunk, leaf):
    d = ImageDraw.Draw(img)
    tw = h * 0.045
    d.polygon([(x - tw, base), (x - tw * 0.25, base - h * 0.62),
               (x + tw * 0.55, base - h * 0.62),
               (x + tw, base)], fill=hx(trunk) + (225,))
    crown = base - h * 0.62
    d.line([x, crown, x - h * 0.16, crown - h * 0.13],
           fill=hx(trunk), width=max(4, int(h * 0.016)))
    d.line([x, crown, x + h * 0.17, crown - h * 0.12],
           fill=hx(trunk), width=max(4, int(h * 0.016)))
    for i in range(7):
        f = i / 6
        sx = x + (f - 0.5) * h * 0.42
        sy = crown - h * (0.10 + 0.06 * (1 - abs(f - 0.5) * 2))
        ln = h * (0.52 + 0.22 * (1 - abs(f - 0.5) * 1.6))
        pts = []
        for k in range(13):
            t = k / 12
            pts.append((sx + h * 0.045 * t * t
                        + h * 0.03 * t, sy + ln * t))
        d.line(pts, fill=hx(leaf) + (180,),
               width=max(3, int(h * 0.011)))
        for k in (1, 2, 3):
            t = k / 4
            lx = sx + h * 0.045 * t * t + h * 0.03 * t
            ly = sy + ln * t
            d.line([lx, ly, lx + h * 0.02, ly + h * 0.012],
                   fill=hx(leaf) + (200,),
                   width=max(3, int(h * 0.013)))


def bowl_dumpling(img, cx, base, size, detailed=True):
    d = ImageDraw.Draw(img)
    bh = size * 0.42
    rimy = base - bh
    rx = size / 2
    ry = size * 0.115
    d.ellipse([cx - rx * 0.92, base - size * 0.018,
               cx + rx * 0.92, base + size * 0.045],
              fill=(20, 8, 2, 70))
    # bowl body: half-ellipse shell (rim -> bottom)
    body = []
    steps = 28
    for i in range(steps + 1):
        t = i / steps
        ang = math.pi + math.pi * t
        body.append((cx + rx * math.cos(ang),
                     rimy - (base - rimy) * math.sin(ang)))
    box = [cx - rx, rimy, cx + rx, base]
    if detailed:
        shape_grad(img, poly_mask(body), box,
                   [(0.0, hx("F6F1E6")), (0.45, hx("DCD4C2")),
                    (1.0, hx("A89C84"))], horizontal=False)
    else:
        d.polygon(body, fill=hx("2A1408"))
    d = ImageDraw.Draw(img)
    if detailed:
        # foot + blue wave band
        d.polygon([(cx - rx * 0.30, base - size * 0.028),
                   (cx + rx * 0.30, base - size * 0.028),
                   (cx + rx * 0.24, base),
                   (cx - rx * 0.24, base)],
                  fill=hx("8A7C64"))
        wave = []
        for i in range(13):
            f = i / 12
            wave.append((cx - rx * 0.78 + rx * 1.56 * f,
                         rimy + bh * 0.52
                         + (size * 0.016 if i % 2 == 0
                            else -size * 0.016)))
        d.line(wave, fill=hx("3E6EA5") + (170,),
               width=max(3, int(size * 0.011)))
    d.ellipse([cx - rx * 0.94, rimy - ry * 0.92,
               cx + rx * 0.94, rimy + ry * 0.92],
              fill=hx("EFE6D2") if detailed else hx("F2D8B8"))
    if detailed:
        for dxf, dyf in ((-0.55, 0.05), (-0.20, -0.25),
                         (0.18, -0.28), (0.52, 0.02),
                         (0.0, 0.10)):
            dx = cx + dxf * rx * 0.82
            dy = rimy + dyf * ry
            dr = size * 0.085
            d.ellipse([dx - dr, dy - dr * 0.52,
                       dx + dr, dy + dr * 0.52],
                      fill=hx("FFF8EA"))
            for k in range(-2, 3):
                d.ellipse([dx + k * dr * 0.30 - dr * 0.10,
                           dy - dr * 0.40 - dr * 0.10,
                           dx + k * dr * 0.30 + dr * 0.10,
                           dy - dr * 0.40 + dr * 0.10],
                          fill=hx("D9C8A8"))
        d.arc([cx - rx, rimy - ry, cx + rx, rimy + ry],
              start=0, end=360, fill=hx("3E6EA5"),
              width=max(3, int(size * 0.014)))
    # steam
    for i, off in enumerate((-0.2, 0.15)):
        sx = cx + off * size
        pts = []
        for k in range(17):
            t = k / 16
            pts.append((sx + math.sin(t * 5 + i * 1.9)
                        * size * 0.03,
                        rimy - size * 0.05 - t * size * 0.30))
        d.line(pts, fill=(246, 227, 194, 90),
               width=max(3, int(size * 0.02)))


# ================= 逐节图标 =================

def ic_spring():
    img = base_icon("3D0B08", "7A2415", "8A3A1E")
    lantern(img, 300, 96, 300, "C8362B", "F5C15C")
    lantern(img, 545, 150, 180, "C8362B", "F5C15C")
    d = ImageDraw.Draw(img)
    firework(d, 590, 480, 62, "F5C15C", 170, 10, 0.5)
    firework(d, 160, 520, 44, "F2E6C8", 150, 10, 1.0)
    save(img, "spring")


def ic_yuanxiao():
    img = base_icon("2A1503", "8A4A20", "9A5A26")
    lantern(img, 320, 110, 310, "E07840", "F7CE8B", 0.94)
    bowl_yuanxiao(img, 520, 640, 250)
    save(img, "yuanxiao")


def bowl_yuanxiao(img, cx, base, size):
    d = ImageDraw.Draw(img)
    bh = size * 0.40
    rimy = base - bh
    rx = size / 2
    ry = size * 0.11
    body = []
    for i in range(29):
        t = i / 28
        ang = math.pi + math.pi * t
        body.append((cx + rx * math.cos(ang),
                     rimy - (base - rimy) * math.sin(ang)))
    shape_grad(img, poly_mask(body), [cx - rx, rimy,
                                      cx + rx, base],
               [(0.0, hx("F4E8D2")), (0.45, hx("D9BE96")),
                (1.0, hx("9A7448"))], horizontal=False)
    d = ImageDraw.Draw(img)
    d.ellipse([cx - rx * 0.94, rimy - ry * 0.92,
               cx + rx * 0.94, rimy + ry * 0.92],
              fill=hx("EFC9A0"))
    for dxf, dyf in ((-0.52, 0.1), (-0.18, -0.3),
                     (0.2, 0.18), (0.52, -0.22),
                     (0.02, -0.02)):
        bx = cx + dxf * rx * 0.8
        by = rimy + dyf * ry * 0.8
        br = size * 0.075
        d.ellipse([bx - br, by - br, bx + br, by + br],
                  fill=hx("FFF6E6"))
        d.ellipse([bx - br * 0.66, by - br * 0.68,
                   bx - br * 0.06, by - br * 0.08],
                  fill=(255, 255, 255, 190))
    d.arc([cx - rx, rimy - ry, cx + rx, rimy + ry],
          0, 360, fill=hx("B98A54"), width=max(3, int(size * 0.016)))


def ic_qingming():
    img = base_icon("1C2B1E", "42543C", "4C6647")
    d = ImageDraw.Draw(img)
    d.rectangle([0, 640, SS, SS], fill=hx("2E4429"))
    willow(img, 330, 660, 470, "2A1A0C", "7FA86B")
    for i in range(9):
        x = 60 + i * 82
        d.line([x, 60 + (i % 3) * 40, x - 14, 190 + (i % 3) * 40],
               fill=(157, 184, 148, 90), width=4)
    save(img, "qingming")


def ic_duanwu():
    img = base_icon("0C2A1E", "2E6B4E", "356B4A")
    d = ImageDraw.Draw(img)
    for row in range(3):
        y = 610 + row * 48
        for i in range(6):
            x = ((i * 197 + row * 89) % 700) + 30
            d.line([x, y, x + 52, y],
                   fill=(207, 234, 216, 90), width=4)
    zongzi(img, 330, 560, 300, "2E7D5B")
    zongzi(img, 520, 590, 200, "3E8C66")
    save(img, "duanwu")


def zongzi(img, cx, base, s, leaf):
    d = ImageDraw.Draw(img)
    top = base - s * 0.94
    d.ellipse([cx - s * 0.46, base - s * 0.03,
               cx + s * 0.46, base + s * 0.05],
              fill=(6, 16, 8, 60))
    pts = [(cx, top)]
    for i in range(9):
        t = i / 8
        pts.append((cx + s * 0.55 * math.sin(t * 1.72)
                    * (0.45 + 0.55 * t),
                    top + (base - top) * t))
    # rounded bottom edge
    for i in range(1, 6):
        t = i / 5
        pts.append((cx + s * 0.50 * math.cos(t * math.pi),
                    base - s * 0.015 + math.sin(t * math.pi)
                    * s * 0.03))
    for i in range(8, -1, -1):
        t = i / 8
        pts.append((cx - s * 0.55 * math.sin(t * 1.72)
                    * (0.45 + 0.55 * t),
                    top + (base - top) * t))
    box = [cx - s * 0.55, top, cx + s * 0.55, base]
    shape_grad(img, poly_mask(pts), box,
               [(0.0, mix(hx(leaf), WHITE, 0.22)),
                (0.5, hx(leaf)),
                (1.0, mix(hx(leaf), BLACK, 0.35))],
               horizontal=False)
    d = ImageDraw.Draw(img)
    d.line(pts + [pts[0]], fill=mix(hx(leaf), BLACK, 0.45)
           + (160,), width=max(3, int(s * 0.014)))
    # leaf tip above apex
    d.polygon([(cx - s * 0.07, top + s * 0.03),
               (cx + s * 0.02, top - s * 0.10),
               (cx + s * 0.09, top + s * 0.02)],
              fill=mix(hx(leaf), WHITE, 0.15))
    d.line([cx, top + s * 0.04, cx - s * 0.40, base - s * 0.10],
           fill=mix(hx(leaf), BLACK, 0.4) + (130,),
           width=max(3, int(s * 0.016)))
    d.line([cx, top + s * 0.04, cx + s * 0.40, base - s * 0.10],
           fill=mix(hx(leaf), BLACK, 0.4) + (130,),
           width=max(3, int(s * 0.016)))
    d.line([cx, top + s * 0.02, cx, base - s * 0.02],
           fill=hx("F2E6C8"), width=max(4, int(s * 0.02)))
    d.line([cx - s * 0.44, base - s * 0.26, cx + s * 0.44,
            base - s * 0.26], fill=hx("F2E6C8"),
           width=max(4, int(s * 0.02)))
    d.line([cx - s * 0.36, base - s * 0.52, cx + s * 0.36,
            base - s * 0.52], fill=hx("F2E6C8"),
           width=max(4, int(s * 0.02)))


def ic_qixi():
    img = base_icon("10122E", "35306E", "3A3678")
    d = ImageDraw.Draw(img)
    for i in range(46):
        fx = ((i * 0.75488) % 1) * SS
        fy = ((i * 0.61803) % 1) * SS * 0.62
        r = 2 + (i % 3) * 1.6
        d.ellipse([fx - r, fy - r, fx + r, fy + r],
                  fill=(255, 255, 255, 150))
    band = Image.new("RGBA", (SS, SS), (0, 0, 0, 0))
    bd = ImageDraw.Draw(band)
    bd.rectangle([-100, 300, SS + 100, 430],
                 fill=(185, 196, 240, 46))
    band = band.rotate(24, center=(SS / 2, SS / 2),
                       resample=Image.BICUBIC)
    band = band.filter(ImageFilter.GaussianBlur(18))
    img.alpha_composite(band)
    d = ImageDraw.Draw(img)
    for (sx, sy, col) in ((230, 155, "E8ECFF"),
                          (538, 278, "FFE3EC")):
        glow(img, sx, sy, 44, hx(col), 120)
        d = ImageDraw.Draw(img)
        d.ellipse([sx - 9, sy - 9, sx + 9, sy + 9],
                  fill=hx(col))
    for i in range(1, 7):
        t = i / 7
        qx = 230 + (538 - 230) * t
        qy = 155 + (278 - 155) * t - math.sin(t * math.pi) * 34
        d.ellipse([qx - 5, qy - 5, qx + 5, qy + 5],
                  fill=(14, 16, 48, 230))
    save(img, "qixi")


def ic_zhongqiu():
    img = base_icon("131B33", "3E4A6B", "46587E")
    glow(img, 545, 190, 130, hx("F0C96B"), 80)
    d = ImageDraw.Draw(img)
    mr = 92
    shape_grad(img, ell_mask([545 - mr, 190 - mr,
                              545 + mr, 190 + mr]),
               [545 - mr, 190 - mr, 545 + mr, 190 + mr],
               [(0.0, hx("FBEFC4")), (0.55, hx("F0C96B")),
                (1.0, hx("D9A83E"))], horizontal=False)
    d = ImageDraw.Draw(img)
    d.ellipse([545 - mr * 0.54, 190 - mr * 0.38,
               545 - mr * 0.14, 190 + mr * 0.02],
              fill=(217, 168, 62, 52))
    d.ellipse([545 + mr * 0.10, 190 + mr * 0.18,
               545 + mr * 0.38, 190 + mr * 0.46],
              fill=(217, 168, 62, 52))
    # osmanthus branch top-left
    d.line([(10, 60), (150, 84), (250, 130)],
           fill=hx("3A2A10"), width=10)
    for fx, fy in ((70, 74), (140, 92), (205, 122),
                   (120, 130), (235, 160)):
        for k in range(4):
            a = math.pi / 2 * k + fx
            d.ellipse([fx + math.cos(a) * 9 - 6,
                       fy + math.sin(a) * 9 - 6,
                       fx + math.cos(a) * 9 + 6,
                       fy + math.sin(a) * 9 + 6],
                      fill=hx("F0C96B"))
        d.ellipse([fx - 4, fy - 4, fx + 4, fy + 4],
                  fill=hx("F7E3B0"))
    # mooncake bottom-left
    cx, cy, s = 215, 585, 150
    d.ellipse([cx - s * 0.62, cy + s * 0.28,
               cx + s * 0.62, cy + s * 0.44],
              fill=(26, 14, 4, 200))
    shape_grad(img, ell_mask([cx - s / 2, cy - s / 2,
                              cx + s / 2, cy + s / 2]),
               [cx - s / 2, cy - s / 2, cx + s / 2,
                cy + s / 2],
               [(0.0, hx("E0AA58")), (0.55, hx("B57A30")),
                (1.0, hx("8A5518"))], horizontal=False)
    d = ImageDraw.Draw(img)
    d.ellipse([cx - s * 0.40, cy - s * 0.40,
               cx + s * 0.40, cy + s * 0.40],
              outline=hx("7A4A12") + (170,),
              width=max(3, int(s * 0.022)))
    for i in range(12):
        a = math.pi * 2 * i / 12
        d.ellipse([cx + math.cos(a) * s * 0.35 - 3,
                   cy + math.sin(a) * s * 0.35 - 3,
                   cx + math.cos(a) * s * 0.35 + 3,
                   cy + math.sin(a) * s * 0.35 + 3],
                  fill=hx("7A4A12") + (150,))
    d.rectangle([cx - s * 0.11, cy - s * 0.11,
                 cx + s * 0.11, cy + s * 0.11],
                fill=hx("8A5518") + (190,))
    save(img, "zhongqiu")


def ic_chongyang():
    img = base_icon("2E1A08", "7A4A1E", "8A5A26")
    d = ImageDraw.Draw(img)
    d.line([190, 620, 205, 500], fill=hx("4A6428"), width=9)
    d.line([300, 620, 295, 530], fill=hx("4A6428"), width=8)
    chrys(img, 205, 480, 88, "F0B95E", "C4761B", 0.4)
    chrys(img, 300, 520, 62, "F7CE8B", "C4761B", 1.3)
    # dogwood
    d.line([540, 640, 552, 470], fill=hx("3A2410"), width=8)
    for fx, fy in ((556, 460), (585, 500), (530, 520)):
        d.ellipse([fx - 24, fy - 24, fx + 24, fy + 24],
                  fill=hx("C03028"))
        d.ellipse([fx - 17, fy - 18, fx - 1, fy - 2],
                  fill=(255, 255, 255, 170))
    save(img, "chongyang")


def ic_christmas():
    img = base_icon("0C2115", "2F6B4F", "3A7A58")
    d = ImageDraw.Draw(img)
    for i in range(30):
        fx = ((i * 0.75488) % 1) * SS
        fy = ((i * 0.61803) % 1) * SS * 0.5
        r = 2 + (i % 3) * 1.5
        d.ellipse([fx - r, fy - r, fx + r, fy + r],
                  fill=(255, 255, 255, 130))
    d.ellipse([60, 590, 708, 800], fill=hx("DCE9E2"))
    tree_xmas(img, 384, 660, 470, "2F6B4F")
    save(img, "christmas")


def ic_newyear():
    img = base_icon("2A1408", "7A3A1C", "C97A3A")
    d = ImageDraw.Draw(img)
    sx, sy, sr = 420, 470, 120
    glow(img, sx, sy, sr * 1.9, hx("F2B879"), 90)
    d = ImageDraw.Draw(img)
    for i in range(9):
        a = math.pi * (1.08 + i * 0.105)
        x1 = sx + math.cos(a) * sr * 1.3
        y1 = sy + math.sin(a) * sr * 1.3
        x2 = sx + math.cos(a) * sr * (1.75 + (i % 2) * 0.25)
        y2 = sy + math.sin(a) * sr * (1.75 + (i % 2) * 0.25)
        d.line([x1, y1, x2, y2], fill=(242, 184, 121, 130),
               width=7)
    shape_grad(img, ell_mask([sx - sr, sy - sr, sx + sr,
                              sy + sr]),
               [sx - sr, sy - sr, sx + sr, sy + sr],
               [(0.0, hx("FBD9A0")), (0.55, hx("F2A65C")),
                (1.0, hx("E07840"))], horizontal=False)
    d = ImageDraw.Draw(img)
    d.polygon([(0, 560), (180, 500), (360, 545), (560, 490),
               (SS, 540), (SS, SS), (0, SS)],
              fill=hx("40200C"))
    d.polygon([(0, 640), (220, 590), (480, 630), (SS, 600),
               (SS, SS), (0, SS)], fill=hx("241203"))
    for bx, by, bs in ((180, 170, 30), (255, 215, 21),
                       (120, 240, 16)):
        d.arc([bx - bs, by - bs * 0.4, bx, by + bs * 0.4],
              200, 330, fill=(42, 20, 8, 200), width=5)
        d.arc([bx, by - bs * 0.4, bx + bs, by + bs * 0.4],
              210, 340, fill=(42, 20, 8, 200), width=5)
    save(img, "newyear")


def ic_labour():
    img = base_icon("33200F", "8A5A28", "9A6A30")
    d = ImageDraw.Draw(img)
    # gear sun
    cx, cy, r = 215, 205, 92
    glow(img, cx, cy, r * 1.8, hx("F0CE7E"), 70)
    d = ImageDraw.Draw(img)
    for i in range(12):
        a = math.pi * 2 * i / 12
        gx = cx + math.cos(a) * r * 0.95
        gy = cy + math.sin(a) * r * 0.95
        d.rectangle([gx - r * 0.13, gy - r * 0.13,
                     gx + r * 0.13, gy + r * 0.13],
                    fill=mix(hx("F0CE7E"), hx("7A4A10"), 0.2))
    shape_grad(img, ell_mask([cx - r * 0.86, cy - r * 0.86,
                              cx + r * 0.86, cy + r * 0.86]),
               [cx - r * 0.86, cy - r * 0.86,
                cx + r * 0.86, cy + r * 0.86],
               [(0.0, mix(hx("F0CE7E"), WHITE, 0.3)),
                (0.55, hx("F0CE7E")),
                (1.0, mix(hx("F0CE7E"), hx("7A4A10"), 0.25))],
               horizontal=False)
    d = ImageDraw.Draw(img)
    d.ellipse([cx - r * 0.52, cy - r * 0.52,
               cx + r * 0.52, cy + r * 0.52],
              outline=mix(hx("F0CE7E"), hx("7A4A10"), 0.35)
              + (190,), width=8)
    wheat(img, 520, 680, 380, "F0CE7E", -0.04)
    wheat(img, 590, 680, 420, "F5DC7E", 0.03)
    wheat(img, 655, 680, 340, "E8C86A", 0.10)
    save(img, "labour")


def ic_children():
    img = base_icon("173A55", "3E74A6", "6E9AC4")
    d = ImageDraw.Draw(img)
    for ccx, ccy, cr in ((230, 130, 46), (520, 95, 36),
                         (655, 190, 28)):
        d.ellipse([ccx - cr * 0.9, ccy + cr * 0.2,
                   ccx + cr * 0.1, ccy + cr * 0.92],
                  fill=(244, 249, 252, 105))
        d.ellipse([ccx - cr, ccy - cr, ccx + cr, ccy + cr],
                  fill=(244, 249, 252, 105))
        d.ellipse([ccx, ccy + cr * 0.2, ccx + cr * 0.95,
                   ccy + cr * 0.86], fill=(244, 249, 252, 105))
    balloon(img, 190, 330, 88, "F28BB4", 660)
    balloon(img, 330, 265, 104, "F2C14E", 660)
    balloon(img, 445, 360, 74, "7AB2D4", 660)
    # paper plane + dotted loop
    d = ImageDraw.Draw(img)
    for i in range(14):
        a = math.pi * 2 * i / 14
        px = 575 + math.cos(a) * 66
        py = 235 + math.sin(a) * 34
        d.ellipse([px - 4, py - 4, px + 4, py + 4],
                  fill=(244, 249, 252, 120))
    plane(d, 648, 195, 110)
    d.ellipse([40, 620, 728, 830], fill=hx("3E7A4E"))
    save(img, "children")


def balloon(img, cx, cy, r, color, by):
    d = ImageDraw.Draw(img)
    pts = []
    for k in range(17):
        t = k / 16
        pts.append((cx + math.sin(t * 5) * r * 0.08,
                    cy + r * 1.12 + (by - cy - r * 1.12) * t))
    d.line(pts, fill=(234, 242, 248, 150), width=3)
    box = [cx - r, cy - r * 1.12, cx + r, cy + r * 1.12]
    shape_grad(img, ell_mask(box), box,
               [(0.0, mix(hx(color), WHITE, 0.38)),
                (0.5, hx(color)),
                (1.0, mix(hx(color), BLACK, 0.25))])
    d = ImageDraw.Draw(img)
    d.polygon([(cx - r * 0.14, cy + r * 1.10),
               (cx + r * 0.14, cy + r * 1.10),
               (cx, cy + r * 1.26)],
              fill=mix(hx(color), BLACK, 0.25))
    d.ellipse([cx - r * 0.52, cy - r * 0.78,
               cx - r * 0.14, cy - r * 0.30],
              fill=(255, 255, 255, 150))


def plane(d, cx, cy, s):
    d.polygon([(cx + s * 0.55, cy - s * 0.05),
               (cx - s * 0.5, cy - s * 0.30),
               (cx - s * 0.18, cy + s * 0.02)],
              fill=mix(hx("F4F9FC"), WHITE, 0.3))
    d.polygon([(cx + s * 0.55, cy - s * 0.05),
               (cx - s * 0.18, cy + s * 0.02),
               (cx - s * 0.34, cy + s * 0.30)],
              fill=mix(hx("F4F9FC"), hx("3A5A78"), 0.25))


def ic_national():
    img = base_icon("38090C", "8A1F24", "9E2A26")
    d = ImageDraw.Draw(img)
    firework(d, 480, 130, 72, "E8B84B", 190, 12, 0.2)
    firework(d, 650, 230, 48, "F2E6C8", 170, 10, 1.1)
    firework(d, 330, 210, 38, "F28B6B", 160, 10, 0.6)
    # flag
    pole_x, base, h = 150, 680, 300
    top = base - h
    fw, fh = h * 0.52, h * 0.30
    flag = []
    seg = 10
    for i in range(seg + 1):
        f = i / seg
        flag.append((pole_x + fw * f,
                     top + math.sin(f * 4.2) * fh * 0.10 * f))
    for i in range(seg, -1, -1):
        f = i / seg
        flag.append((pole_x + fw * f,
                     top + fh + math.sin(f * 4.2 + 0.7)
                     * fh * 0.10 * f))
    box = [pole_x, top - 12, pole_x + fw, top + fh + 12]
    shape_grad(img, poly_mask(flag), box,
               [(0.0, hx("D92B2B")), (0.55, hx("C0272D")),
                (1.0, hx("9E1B20"))])
    d = ImageDraw.Draw(img)
    d.ellipse([pole_x + fw * 0.14 - 8, top + fh * 0.30 - 8,
               pole_x + fw * 0.14 + 8, top + fh * 0.30 + 8],
              fill=hx("F5C15C"))
    for sfx, sfy in ((0.30, 0.16), (0.34, 0.30),
                     (0.33, 0.45), (0.28, 0.58)):
        d.ellipse([pole_x + fw * sfx - 4, top + fh * sfy - 4,
                   pole_x + fw * sfx + 4, top + fh * sfy + 4],
                  fill=hx("F5C15C"))
    d.rectangle([pole_x - 3, top - 8, pole_x + 3, base],
                fill=hx("D8D2C4"))
    d.ellipse([pole_x - 7, top - 16, pole_x + 7, top - 2],
              fill=hx("F5C15C"))
    # gate silhouette
    gate(d, 470, 690, 380, "1A0303")
    save(img, "national")


def gate(d, cx, base, w, color):
    x0 = cx - w / 2
    c = hx(color)
    d.rectangle([x0 + w * 0.06, base - w * 0.16,
                 x0 + w * 0.94, base], fill=c)
    d.rectangle([x0 + w * 0.22, base - w * 0.30,
                 x0 + w * 0.78, base - w * 0.16], fill=c)
    d.polygon([(x0 + w * 0.16, base - w * 0.30),
               (x0 + w * 0.84, base - w * 0.30),
               (x0 + w * 0.74, base - w * 0.375),
               (x0 + w * 0.26, base - w * 0.375)], fill=c)
    d.rectangle([x0 + w * 0.32, base - w * 0.44,
                 x0 + w * 0.68, base - w * 0.375], fill=c)
    d.polygon([(x0 + w * 0.27, base - w * 0.44),
               (x0 + w * 0.73, base - w * 0.44),
               (x0 + w * 0.65, base - w * 0.50),
               (x0 + w * 0.35, base - w * 0.50)], fill=c)
    for i in (-1, 0, 1):
        d.ellipse([cx + i * w * 0.20 - w * 0.045,
                   base - w * 0.115, cx + i * w * 0.20
                   + w * 0.045, base],
                  fill=(245, 193, 92, 120))


# ================= 24 节气图标 =================

def sprout(img, cx, base, s, green, ice=False):
    d = ImageDraw.Draw(img)
    if ice:
        for dxf, swf in ((-0.30, 0.10), (-0.08, 0.16),
                         (0.16, 0.09), (0.34, 0.13)):
            sx = cx + dxf * s
            sw = s * swf
            d.polygon([(sx - sw / 2, base), (sx, base - sw * 0.7),
                       (sx + sw / 2, base)],
                      fill=(220, 235, 242, 150))
    d.line([cx, base, cx, base - s * 0.62],
           fill=mix(hx(green), BLACK, 0.3), width=max(4, int(s * 0.045)))
    for side in (-1, 1):
        # leaf: pointed oval centered at (ccx, ccy),
        # axis tilted up-outward by 38 degrees.
        ccx = cx + side * s * 0.26
        ccy = base - s * 0.79
        ang = math.radians(side * -38)
        ca, sa = math.cos(ang), math.sin(ang)
        hl, hw = s * 0.30, s * 0.115
        pts = []
        for t in range(17):
            a = math.pi * t / 16
            lx, ly = math.cos(a) * hl, math.sin(a) * hw
            pts.append((ccx + lx * ca - ly * sa,
                        ccy + lx * sa + ly * ca))
        for t in range(15, -1, -1):
            a = math.pi * t / 16
            lx, ly = math.cos(a) * hl, -math.sin(a) * hw
            pts.append((ccx + lx * ca - ly * sa,
                        ccy + lx * sa + ly * ca))
        d.polygon(pts, fill=mix(hx(green), BLACK, 0.10))
        inner = []
        for t in range(17):
            a = math.pi * t / 16
            lx, ly = math.cos(a) * hl * 0.58, math.sin(a) * hw * 0.55
            inner.append((ccx + lx * ca - ly * sa,
                          ccy + lx * sa + ly * ca))
        for t in range(15, -1, -1):
            a = math.pi * t / 16
            lx, ly = math.cos(a) * hl * 0.58, -math.sin(a) * hw * 0.55
            inner.append((ccx + lx * ca - ly * sa,
                          ccy + lx * sa + ly * ca))
        d.polygon(inner, fill=mix(hx(green), WHITE, 0.28))
        tipx = ccx + hl * ca * 0.92
        tipy = ccy + hl * sa * 0.92
        d.line([cx, base - s * 0.62, tipx, tipy],
               fill=mix(hx(green), BLACK, 0.40) + (170,),
               width=max(3, int(s * 0.018)))
    d.ellipse([cx - s * 0.07, base - s * 0.98,
               cx + s * 0.07, base - s * 0.60],
              fill=mix(hx(green), WHITE, 0.22))


def ic_lichun():
    img = base_icon("1E3328", "40604C", "4E7A5E")
    sprout(img, 384, 620, 330, "6FA287", ice=True)
    save(img, "lichun")


def ic_yushui():
    img = base_icon("16283A", "3A5E7E", "446E92")
    d = ImageDraw.Draw(img)
    # big drop
    cx, top, h = 384, 150, 300
    pts = []
    for i in range(25):
        t = i / 24
        a = math.pi * t
        pts.append((cx + h * 0.42 * math.sin(a) * (1 - t * 0.3),
                    top + h * (0.62 * t + 0.38 * (1 - math.cos(a)) / 2 * 0)))
    drop = [(cx, top)]
    for i in range(21):
        t = i / 20
        a = math.pi * (0.15 + 0.85 * t)
        drop.append((cx + h * 0.34 * math.sin(a),
                     top + h * (0.30 + 0.72 * (1 - math.cos(a)) / 2)))
    for i in range(20, -1, -1):
        t = i / 20
        a = math.pi * (0.15 + 0.85 * t)
        drop.append((cx - h * 0.34 * math.sin(a),
                     top + h * (0.30 + 0.72 * (1 - math.cos(a)) / 2)))
    box = [cx - h * 0.36, top, cx + h * 0.36, top + h]
    shape_grad(img, poly_mask(drop), box,
               [(0.0, hx("DCEBF5")), (0.55, hx("8FB4CC")),
                (1.0, hx("4E7FA0"))], horizontal=False)
    d = ImageDraw.Draw(img)
    d.ellipse([cx - h * 0.16, top + h * 0.55,
               cx - h * 0.02, top + h * 0.69],
              fill=(255, 255, 255, 170))
    for k in range(3):
        rx = 90 + k * 62
        d.arc([cx - rx, 640 - rx * 0.30, cx + rx,
               640 + rx * 0.30], 0, 360,
              fill=(220, 235, 245, 150 - k * 34), width=6)
    save(img, "yushui")


def ic_jingzhe():
    img = base_icon("331D1A", "7A4438", "8A5040")
    blossom_branch(img, 60, 240, 560, "3A2418", "F3B8A6",
                   "D96C5F", 40, 6)
    blossom_branch(img, 330, 430, 380, "3A2418", "F3B8A6",
                   "D96C5F", 32, 4)
    save(img, "jingzhe")


def ic_chunfen():
    img = base_icon("1E3320", "4A7040", "557D49")
    d = ImageDraw.Draw(img)
    swallow(d, 300, 260, 190, "0A1408")
    swallow(d, 420, 350, 120, "0A1408")
    kite(img, 590, 240, 120, "E88A5C", 470, 640)
    save(img, "chunfen")


def swallow(d, cx, cy, s, color):
    c = hx(color) + (235,)
    pts = [(cx + s * 0.30, cy - s * 0.02),
           (cx + s * 0.05, cy - s * 0.14),
           (cx - s * 0.18, cy - s * 0.04),
           (cx - s * 0.44, cy - s * 0.30),
           (cx - s * 0.52, cy - s * 0.34),
           (cx - s * 0.38, cy - s * 0.06),
           (cx - s * 0.20, cy + s * 0.03),
           (cx - s * 0.34, cy + s * 0.20),
           (cx - s * 0.16, cy + s * 0.07),
           (cx - s * 0.10, cy + s * 0.22),
           (cx + s * 0.10, cy + s * 0.10)]
    d.polygon(pts, fill=c)


def kite(img, cx, cy, s, color, gx, gy):
    d = ImageDraw.Draw(img)
    pts = []
    for k in range(17):
        t = k / 16
        pts.append((gx + (cx - gx) * t,
                    gy + (cy + s * 0.34 - gy) * t
                    - math.sin(t * math.pi) * 30))
    d.line(pts, fill=(244, 249, 252, 130), width=3)
    d.polygon([(cx, cy - s * 0.36), (cx - s * 0.34, cy),
               (cx, cy + s * 0.36)], fill=mix(hx(color), WHITE, 0.18))
    d.polygon([(cx, cy - s * 0.36), (cx + s * 0.34, cy),
               (cx, cy + s * 0.36)],
              fill=mix(hx(color), BLACK, 0.15))


def ic_qingmingt():
    img = base_icon("20301F", "4C6647", "587A54")
    d = ImageDraw.Draw(img)
    d.rectangle([0, 640, SS, SS], fill=hx("33482F"))
    willow(img, 350, 665, 480, "2A2015", "8FAE84")
    for i in range(11):
        x = 40 + i * 70
        d.line([x, 40 + (i % 4) * 36, x - 12, 165 + (i % 4) * 36],
               fill=(169, 191, 160, 90), width=4)
    save(img, "qingmingt")


def ic_guyu():
    img = base_icon("2E1E2A", "6E4458", "7D5066")
    d = ImageDraw.Draw(img)
    peony(d, 330, 400, 150, "E3A9C6")
    peony(d, 480, 490, 100, "C99BB2")
    blossom_branch(img, 420, 130, 300, "33222A", "E3A9C6",
                   "A05B7A", 28, 4)
    save(img, "guyu")


def peony(d, cx, cy, r, petal):
    for ring, (rr, n) in enumerate(((1.0, 7), (0.74, 6),
                                    (0.48, 5))):
        for i in range(n):
            a = math.pi * 2 * i / n + ring * 0.45
            px = cx + math.cos(a) * r * rr * 0.42
            py = cy + math.sin(a) * r * rr * 0.42
            w2 = r * rr * 0.44
            h2 = r * rr * 0.26
            pts = []
            for t in range(0, 360, 45):
                ta = math.radians(t)
                ex = w2 * math.cos(ta)
                ey = h2 * math.sin(ta)
                pts.append((px + ex * math.cos(a)
                            - ey * math.sin(a),
                            py + ex * math.sin(a)
                            + ey * math.cos(a)))
            d.polygon(pts, fill=mix(hx(petal), WHITE,
                                    ring * 0.16))
    d.ellipse([cx - r * 0.13, cy - r * 0.13,
               cx + r * 0.13, cy + r * 0.13],
              fill=hx("F2C14E"))


def ic_lixia():
    img = base_icon("14301C", "356B3A", "3F7A44")
    d = ImageDraw.Draw(img)
    d.rectangle([0, 560, SS, SS], fill=hx("2A5A6E"))
    for row in range(2):
        y = 610 + row * 55
        for i in range(6):
            x = ((i * 211 + row * 97) % 690) + 30
            d.line([x, y, x + 46, y],
                   fill=(220, 240, 245, 80), width=4)
    lotus(img, 330, 590, 260, "F2A8C0", "4E9A51")
    lotus_bud(img, 570, 610, 130, "F2A8C0", "4E9A51")
    save(img, "lixia")


def lotus_bud(img, cx, wy, s, petal, leaf):
    d = ImageDraw.Draw(img)
    pts = [(cx, wy - s * 0.62)]
    for i in range(1, 9):
        t = i / 8
        pts.append((cx + s * 0.20 * math.sin(t * 2.4),
                    wy - s * 0.62 + t * s * 0.60))
    for i in range(7, -1, -1):
        t = i / 8
        pts.append((cx - s * 0.20 * math.sin(t * 2.4),
                    wy - s * 0.62 + t * s * 0.60))
    box = [cx - s * 0.2, wy - s * 0.62, cx + s * 0.2, wy]
    shape_grad(img, poly_mask(pts), box,
               [(0.0, mix(hx(petal), WHITE, 0.20)),
                (1.0, mix(hx(petal), hx("7A2A4A"), 0.25))],
               horizontal=False)
    d = ImageDraw.Draw(img)
    d.pieslice([cx - s * 0.5, wy - s * 0.22, cx + s * 0.5,
                wy + s * 0.22], 160, 380,
               fill=mix(hx(leaf), BLACK, 0.15))


def ic_xiaoman():
    img = base_icon("2E2410", "77622A", "8A7030")
    wheat(img, 250, 660, 400, "E3C565", -0.04)
    wheat(img, 360, 660, 450, "F5DC7E", 0.02)
    wheat(img, 470, 660, 380, "D9B95C", 0.08)
    save(img, "xiaoman")


def ic_mangzhong():
    img = base_icon("2A2008", "6E5516", "7D621C")
    wheat(img, 290, 670, 470, "F0CE7E", -0.05)
    wheat(img, 430, 670, 430, "D9B45B", 0.06)
    d = ImageDraw.Draw(img)
    for i in range(8):
        x = 70 + i * 88
        d.line([x, 90 + (i % 3) * 30, x - 10, 165 + (i % 3) * 30],
               fill=(240, 206, 126, 80), width=4)
    save(img, "mangzhong")


def ic_xiazhi():
    img = base_icon("0E2E24", "2F6B50", "38805E")
    d = ImageDraw.Draw(img)
    d.rectangle([0, 570, SS, SS], fill=hx("27586A"))
    lotus(img, 350, 600, 290, "F2A8C0", "2E8B6E")
    d.line([768, 110, 640, 165], fill=hx("3A2A14"), width=7)
    d.line([640, 165, 590, 155], fill=hx("3A2A14"), width=6)
    cicada(d, 615, 180, 62)
    save(img, "xiazhi")


def cicada(d, cx, cy, s):
    d.ellipse([cx - s * 0.10, cy - s * 0.62,
               cx + s * 0.30, cy + s * 0.30],
              fill=(234, 242, 232, 105))
    d.ellipse([cx - s * 0.20, cy - s * 0.34,
               cx + s * 0.20, cy + s * 0.36],
              fill=hx("4A3418"))
    d.ellipse([cx - s * 0.21, cy - s * 0.46,
               cx + s * 0.21, cy - s * 0.24],
              fill=hx("33240E"))
    d.ellipse([cx - s * 0.17, cy - s * 0.40,
               cx - s * 0.08, cy - s * 0.31],
              fill=hx("8A2A1A"))
    d.ellipse([cx + s * 0.08, cy - s * 0.40,
               cx + s * 0.17, cy - s * 0.31],
              fill=hx("8A2A1A"))


def ic_xiaoshu():
    img = base_icon("16304A", "3E6E9E", "4A7CA8")
    d = ImageDraw.Draw(img)
    for ccx, ccy, cr in ((480, 150, 52), (600, 120, 38)):
        d.ellipse([ccx - cr, ccy - cr * 0.6, ccx + cr,
                   ccy + cr * 0.6], fill=(244, 249, 252, 90))
    bamboo(img, 250, 670, 460, "4E9A7A")
    bamboo(img, 580, 670, 330, "4E9A7A")
    save(img, "xiaoshu")


def bamboo(img, x, base, h, green):
    d = ImageDraw.Draw(img)
    for off, hh in ((0, 1.0), (0.16, 0.78), (-0.13, 0.62)):
        sx = x + off * h
        sh = h * hh
        sw = h * 0.020
        d.rectangle([sx - sw / 2, base - sh, sx + sw / 2, base],
                    fill=mix(hx(green), BLACK, 0.12) + (225,))
        for k in (1, 2, 3):
            ny = base - sh * k / 3.4
            d.rectangle([sx - sw * 0.62, ny, sx + sw * 0.62,
                         ny + h * 0.008],
                        fill=mix(hx(green), WHITE, 0.25) + (160,))
            pts = []
            for t in range(13):
                a = math.radians(-14 + t * 2.3)
                pts.append((sx + math.cos(a) * h * 0.085,
                            ny + math.sin(a) * h * 0.02))
            for t in range(12, -1, -1):
                a = math.radians(-14 + t * 2.3)
                pts.append((sx + math.cos(a) * h * 0.085,
                            ny - math.sin(a) * h * 0.02))
            d.polygon(pts, fill=mix(hx(green), WHITE, 0.12)
                      + (205,))


def ic_dashu():
    img = base_icon("38180A", "A85A28", "C47434")
    glow(img, 440, 430, 190, hx("F2A65C"), 100)
    d = ImageDraw.Draw(img)
    d.ellipse([440 - 105, 430 - 105, 440 + 105, 430 + 105],
              fill=hx("FBD9A0"))
    d.ellipse([440 - 88, 430 - 88, 440 + 88, 430 + 88],
              fill=hx("F2A65C"))
    d.polygon([(0, 620), (200, 580), (420, 615), (620, 575),
               (SS, 610), (SS, SS), (0, SS)], fill=hx("40200C"))
    for i in range(20):
        fx = (i * 0.75488 % 1) * SS
        bh = 40 + ((i * 0.61803) % 1) * 55
        d.polygon([(fx - 5, SS), (fx + 9, SS - bh),
                   (fx + 5, SS)], fill=hx("241203"))
    for i in range(10):
        fx = ((i * 0.61803) % 1) * 640 + 60
        fy = 480 + ((i * 0.75488) % 1) * 160
        glow(img, fx, fy, 16, hx("D8F76A"), 120)
        d = ImageDraw.Draw(img)
        d.ellipse([fx - 4, fy - 4, fx + 4, fy + 4],
                  fill=hx("D8F76A"))
    save(img, "dashu")


def ic_liqiu():
    img = base_icon("2E1E0C", "7A521C", "8A5E24")
    maple(img, 360, 360, 330, "D9A75E")
    maple(img, 590, 180, 130, "E8B45E")
    save(img, "liqiu")


def ic_chushu():
    img = base_icon("232C3E", "55688A", "647691")
    d = ImageDraw.Draw(img)
    geese(d, 350, 200, 84, "E8EEF6")
    reed(img, 590, 660, 280, "A9B8CC", "E4ECF4")
    save(img, "chushu")


def geese(d, cx, cy, s, color):
    for i, (ox, oy) in enumerate(((0, 0), (-0.9, 0.42),
                                  (0.9, 0.42), (-1.8, 0.84),
                                  (1.8, 0.84))):
        gx = cx + ox * s
        gy = cy + oy * s
        gs = s * (1 - i * 0.09)
        # two wing arcs meeting at body center (top)
        wing_l = [(gx - gs / 2 + gs * 0.5 * (k / 8),
                   gy + gs * 0.16 * (1 - k / 8)
                   - math.sin((k / 8) * math.pi) * gs * 0.10)
                  for k in range(9)]
        wing_r = [(gx + gs / 2 - gs * 0.5 * (k / 8),
                   gy + gs * 0.16 * (1 - k / 8)
                   - math.sin((k / 8) * math.pi) * gs * 0.10)
                  for k in range(9)]
        d.line(wing_l, fill=hx(color) + (225,),
               width=max(5, int(s * 0.085)))
        d.line(wing_r, fill=hx(color) + (225,),
               width=max(5, int(s * 0.085)))


def reed(img, x, base, h, stem, plume):
    d = ImageDraw.Draw(img)
    d.line([x, base, x + h * 0.05, base - h],
           fill=hx(stem), width=max(5, int(h * 0.020)))
    for i in range(11):
        f = i / 10
        sy = base - h * (1 - f * 0.42)
        ln = h * (0.13 - f * 0.05)
        d.line([x + h * 0.05 * (1 - f * 0.4), sy,
                x + h * 0.05 - ln, sy - ln * 0.35],
               fill=hx(plume) + (200,),
               width=max(3, int(h * 0.011)))
        d.line([x + h * 0.05 * (1 - f * 0.4), sy,
                x + h * 0.05 + ln, sy - ln * 0.35],
               fill=hx(plume) + (200,),
               width=max(3, int(h * 0.011)))


def ic_bailu():
    img = base_icon("1E2E28", "4E6E5E", "5C7E6C")
    reed(img, 215, 665, 300, "5E7A52", "D9E4DA")
    reed(img, 290, 665, 230, "5E7A52", "D9E4DA")
    dew(img, 520, 470, 95)
    save(img, "bailu")


def dew(img, cx, cy, r):
    d = ImageDraw.Draw(img)
    d.arc([cx - r * 2.1, cy - r * 0.2, cx + r * 2.1,
           cy + r * 2.3], 190, 330, fill=hx("5E7A52"),
          width=max(5, int(r * 0.14)))
    pts = [(cx, cy - r * 1.25)]
    for i in range(1, 13):
        t = i / 12
        a = math.pi * t
        pts.append((cx + r * 0.95 * math.sin(a) * (0.4 + 0.6 * t),
                    cy - r * 1.25 + r * 1.6 * t))
    for i in range(11, -1, -1):
        t = i / 12
        a = math.pi * t
        pts.append((cx - r * 0.95 * math.sin(a) * (0.4 + 0.6 * t),
                    cy - r * 1.25 + r * 1.6 * t))
    box = [cx - r, cy - r * 1.25, cx + r, cy + r * 0.9]
    shape_grad(img, poly_mask(pts), box,
               [(0.0, hx("F2F8FA")), (0.5, hx("BFD8E2")),
                (1.0, hx("7FA0B4"))], horizontal=False)
    d = ImageDraw.Draw(img)
    d.ellipse([cx - r * 0.5, cy - r * 0.5, cx - r * 0.1,
               cy - r * 0.1], fill=(255, 255, 255, 200))


def ic_qiufen():
    img = base_icon("241A06", "8A6A24", "9A782C")
    d = ImageDraw.Draw(img)
    glow(img, 590, 165, 80, hx("F7E8C4"), 80)
    d = ImageDraw.Draw(img)
    d.ellipse([590 - 48, 165 - 48, 590 + 48, 165 + 48],
              fill=hx("F7E8C4"))
    for i in range(9):
        fx = 60 + i * 62
        wheat(img, fx, 680, 150, "F5DC7E",
              (fx / SS - 0.4) * 0.12)
    wheat(img, 610, 680, 300, "F5DC7E", 0.04)
    save(img, "qiufen")


def ic_hanlu():
    img = base_icon("2C1710", "74402C", "84492F")
    maple(img, 280, 330, 300, "D96A3E")
    d = ImageDraw.Draw(img)
    d.line([560, 640, 552, 545], fill=hx("4A6428"), width=7)
    chrys(img, 552, 520, 62, "F2D8C8", "D98A3E", 0.7)
    save(img, "hanlu")


def ic_shuangjiang():
    img = base_icon("2E1408", "7E3E1C", "8E4A22")
    d = ImageDraw.Draw(img)
    d.line([60, 90, 330, 130], fill=hx("33200F"), width=12)
    d.line([330, 130, 560, 190], fill=hx("33200F"), width=10)
    for fx, fy, fr in ((215, 205, 62), (390, 235, 52),
                       (545, 280, 58)):
        d.line([fx - 30, fy - 80, fx, fy - fr],
               fill=hx("33200F"), width=7)
        shape_grad(img, ell_mask([fx - fr, fy - fr,
                                  fx + fr, fy + fr]),
                   [fx - fr, fy - fr, fx + fr, fy + fr],
                   [(0.0, hx("F08A3E")), (0.55, hx("E06818")),
                    (1.0, hx("B84A0C"))], horizontal=False)
        d = ImageDraw.Draw(img)
        for k in range(4):
            a = math.pi / 2 * k + 0.4
            d.ellipse([fx + math.cos(a) * fr * 0.30 - 8,
                       fy - fr * 0.88 + math.sin(a) * fr * 0.16 - 8,
                       fx + math.cos(a) * fr * 0.30 + 8,
                       fy - fr * 0.88 + math.sin(a) * fr * 0.16 + 8],
                      fill=hx("4A6428"))
        d.ellipse([fx - fr * 0.56, fy - fr * 0.58,
                   fx - fr * 0.12, fy - fr * 0.14],
                  fill=(255, 255, 255, 120))
    for i in range(14):
        fx = ((i * 0.75488) % 1) * SS
        fy = 620 + ((i * 0.61803) % 1) * 110
        pr = 7
        d.line([fx - pr, fy, fx + pr, fy],
               fill=(247, 239, 226, 130), width=3)
        d.line([fx, fy - pr, fx, fy + pr],
               fill=(247, 239, 226, 130), width=3)
    save(img, "shuangjiang")


def ic_lidong():
    img = base_icon("2A2622", "5C5044", "6E6052")
    d = ImageDraw.Draw(img)
    d.ellipse([30, 560, 738, 800], fill=hx("E8E2D8"))
    d.ellipse([200, 610, 800, 810], fill=hx("F2EDE4"))
    pine_snow(d, 330, 600, 330)
    for i in range(16):
        fx = ((i * 0.75488) % 1) * SS
        fy = ((i * 0.61803) % 1) * 420
        r = 3 + (i % 3) * 1.6
        d.ellipse([fx - r, fy - r, fx + r, fy + r],
                  fill=(255, 255, 255, 170))
    save(img, "lidong")


def pine_snow(d, cx, base, h):
    tiers = ((0.10, 0.55, 1.0), (0.40, 0.78, 0.72),
             (0.66, 0.97, 0.44))
    d.rectangle([cx - h * 0.02, base - h * 0.10,
                 cx + h * 0.02, base], fill=hx("3A2A18"))
    for tb, tt, tw in tiers:
        yb = base - h * tb
        yt = base - h * tt
        half = h * 0.34 * tw
        d.polygon([(cx, yt), (cx + half, yb), (cx - half, yb)],
                  fill=hx("2E4A34"))
        d.polygon([(cx, yt), (cx + half * 0.8, yb - (yb - yt) * 0.18),
                   (cx - half * 0.8, yb - (yb - yt) * 0.18)],
                  fill=(240, 246, 250, 190))


def ic_xiaoxue():
    img = base_icon("1E2E42", "44607E", "506E8C")
    d = ImageDraw.Draw(img)
    d.ellipse([30, 580, 738, 810], fill=hx("DCE7F0"))
    pine_snow(d, 400, 620, 360)
    for i in range(22):
        fx = ((i * 0.75488) % 1) * SS
        fy = ((i * 0.61803) % 1) * 500
        r = 3 + (i % 3) * 1.8
        d.ellipse([fx - r, fy - r, fx + r, fy + r],
                  fill=(255, 255, 255, 180))
    save(img, "xiaoxue")


def ic_dongzhi():
    img = base_icon("2C130C", "743C26", "84492E")
    glow(img, 580, 170, 90, hx("D98A6B"), 80)
    bowl_dumpling(img, 360, 600, 400, detailed=True)
    save(img, "dongzhi")


def ic_xiaohan():
    img = base_icon("1C2438", "47587C", "55688E")
    d = ImageDraw.Draw(img)
    d.ellipse([30, 600, 738, 810], fill=hx("E4EAF2"))
    blossom_branch(img, 50, 260, 580, "241A20", "F4F0F6",
                   "D98AA6", 38, 6)
    blossom_branch(img, 400, 420, 330, "241A20", "F4F0F6",
                   "D98AA6", 30, 4)
    for i in range(12):
        fx = ((i * 0.75488) % 1) * SS
        fy = ((i * 0.61803) % 1) * 380
        r = 2.6 + (i % 3) * 1.4
        d.ellipse([fx - r, fy - r, fx + r, fy + r],
                  fill=(255, 255, 255, 150))
    save(img, "xiaohan")


def ic_dahan():
    img = base_icon("2A1A12", "6E4230", "7D4E36")
    lantern(img, 300, 90, 290, "C8362B", "F5C15C")
    lantern(img, 560, 170, 175, "C8362B", "F5C15C")
    d = ImageDraw.Draw(img)
    d.ellipse([30, 620, 738, 820], fill=hx("EDE6DA"))
    for i in range(10):
        fx = ((i * 0.75488) % 1) * SS
        fy = ((i * 0.61803) % 1) * 330
        r = 2.6 + (i % 3) * 1.4
        d.ellipse([fx - r, fy - r, fx + r, fy + r],
                  fill=(255, 255, 255, 150))
    save(img, "dahan")


ALL = [ic_spring, ic_yuanxiao, ic_qingming, ic_duanwu,
       ic_qixi, ic_zhongqiu, ic_chongyang, ic_christmas,
       ic_newyear, ic_labour, ic_children, ic_national,
       ic_lichun, ic_yushui, ic_jingzhe, ic_chunfen,
       ic_qingmingt, ic_guyu, ic_lixia, ic_xiaoman,
       ic_mangzhong, ic_xiazhi, ic_xiaoshu, ic_dashu,
       ic_liqiu, ic_chushu, ic_bailu, ic_qiufen,
       ic_hanlu, ic_shuangjiang, ic_lidong, ic_xiaoxue,
       ic_dongzhi, ic_xiaohan, ic_dahan]

if __name__ == "__main__":
    for fn in ALL:
        fn()
    print("DONE", len(ALL))
