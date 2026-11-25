"""Render the Figma brand heart (assets/images/brand/heart-logo.svg) to a PNG for the native splash.

Pure Python (no Pillow). Usage: python scripts/render-splash-logo.py <width> <out.png>
The geometry is copied from the Figma export (viewBox 44 x 39.875).
"""
import struct
import sys
import zlib

VB_W, VB_H = 44.0, 39.875
BLUE = (0x1D, 0x58, 0xC9)
WHITE = (255, 255, 255)

# Heart outline: M22 37.8125 C... (cubic segments from the SVG path)
HEART = [
    ((22, 37.8125), (20.625, 36.7812), (4.125, 26.125), (4.125, 14.0938)),
    ((4.125, 14.0938), (4.125, 7.975), (8.8, 3.4375), (14.4375, 3.4375)),
    ((14.4375, 3.4375), (17.7375, 3.4375), (20.35, 5.01875), (22, 7.5625)),
    ((22, 7.5625), (23.65, 5.01875), (26.2625, 3.4375), (29.5625, 3.4375)),
    ((29.5625, 3.4375), (35.2, 3.4375), (39.875, 7.975), (39.875, 14.0938)),
    ((39.875, 14.0938), (39.875, 26.125), (23.375, 36.7812), (22, 37.8125)),
]
PULSE = [(8.25, 20.625), (15.8125, 20.625), (19.25, 13.0625), (24.75, 28.1875), (28.1875, 20.625), (35.75, 20.625)]
PULSE_W = 2.75


def bezier(p0, p1, p2, p3, n=40):
    pts = []
    for i in range(n + 1):
        t = i / n
        u = 1 - t
        pts.append((
            u**3 * p0[0] + 3 * u * u * t * p1[0] + 3 * u * t * t * p2[0] + t**3 * p3[0],
            u**3 * p0[1] + 3 * u * u * t * p1[1] + 3 * u * t * t * p2[1] + t**3 * p3[1],
        ))
    return pts


def heart_polygon():
    poly = []
    for seg in HEART:
        poly.extend(bezier(*seg)[:-1])
    return poly


def inside(poly, x, y):
    c = False
    j = len(poly) - 1
    for i in range(len(poly)):
        xi, yi = poly[i]
        xj, yj = poly[j]
        if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi) + xi:
            c = not c
        j = i
    return c


def seg_dist(px, py, a, b):
    ax, ay = a
    bx, by = b
    dx, dy = bx - ax, by - ay
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
    return ((px - ax - t * dx) ** 2 + (py - ay - t * dy) ** 2) ** 0.5


def main():
    width = int(sys.argv[1])
    out = sys.argv[2]
    height = round(width * VB_H / VB_W)
    scale = width / VB_W
    poly = heart_polygon()
    ss = 3  # supersamples per axis
    rows = []
    for y in range(height):
        row = bytearray([0])  # PNG filter type 0
        for x in range(width):
            cov_heart = 0
            cov_pulse = 0
            for sy in range(ss):
                for sx in range(ss):
                    vx = (x + (sx + 0.5) / ss) / scale
                    vy = (y + (sy + 0.5) / ss) / scale
                    if inside(poly, vx, vy):
                        cov_heart += 1
                        if min(seg_dist(vx, vy, PULSE[i], PULSE[i + 1]) for i in range(len(PULSE) - 1)) <= PULSE_W / 2:
                            cov_pulse += 1
            n = ss * ss
            if cov_heart == 0:
                row += bytes((0, 0, 0, 0))
                continue
            a = cov_heart / n
            w = cov_pulse / cov_heart
            r, g, b = (round(BLUE[k] * (1 - w) + WHITE[k] * w) for k in range(3))
            row += bytes((r, g, b, round(a * 255)))
        rows.append(bytes(row))

    def chunk(tag, data):
        return struct.pack('>I', len(data)) + tag + data + struct.pack('>I', zlib.crc32(tag + data) & 0xFFFFFFFF)

    png = b'\x89PNG\r\n\x1a\n'
    png += chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0))
    png += chunk(b'IDAT', zlib.compress(b''.join(rows), 9))
    png += chunk(b'IEND', b'')
    with open(out, 'wb') as f:
        f.write(png)
    print(f'wrote {out} {width}x{height}')


if __name__ == '__main__':
    main()
