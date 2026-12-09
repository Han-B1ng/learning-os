#!/usr/bin/env python3
"""
Generates valid RGBA PNG, Windows ICO, and macOS ICNS application icons for Tauri v2
using only the Python standard library (zero external dependencies).
"""

from __future__ import annotations

import math
import os
import struct
import zlib
from pathlib import Path


def clamp(value: float, lo: float = 0.0, hi: float = 255.0) -> int:
    return int(max(lo, min(hi, round(value))))


def dist_to_segment(px: float, py: float, ax: float, ay: float, bx: float, by: float) -> float:
    dx, dy = bx - ax, by - ay
    length_sq = dx * dx + dy * dy
    if length_sq == 0.0:
        return math.hypot(px - ax, py - ay)
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / length_sq))
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def rounded_rect_sdf(x: float, y: float, half_size: float, radius: float) -> float:
    qx = abs(x) - (half_size - radius)
    qy = abs(y) - (half_size - radius)
    return math.hypot(max(qx, 0.0), max(qy, 0.0)) + min(max(qx, qy), 0.0) - radius


def render_icon_rgba(size: int) -> bytes:
    """Renders a Linear-inspired dark indigo squircle with a 3-node knowledge graph glyph."""
    pixels = bytearray(size * size * 4)

    # Normalized graph nodes in [-1, 1] coordinate space
    n_top = (0.0, -0.34)
    n_left = (-0.34, 0.28)
    n_right = (0.34, 0.28)
    edges = [(n_top, n_left), (n_top, n_right), (n_left, n_right)]
    node_radius = 0.135
    edge_half_width = 0.042
    aa = 2.2 / size

    for py in range(size):
        ny = (py + 0.5) / size * 2.0 - 1.0
        for px in range(size):
            nx = (px + 0.5) / size * 2.0 - 1.0

            sdf = rounded_rect_sdf(nx, ny, half_size=0.90, radius=0.28)
            if sdf > aa:
                continue

            alpha = max(0.0, min(1.0, 0.5 - sdf / aa))

            # Dark Linear slate-to-indigo background gradient
            grad = (nx + 1.0) * 0.25 + (ny + 1.0) * 0.25
            r = 14.0 + grad * 22.0
            g = 17.0 + grad * 26.0
            b = 26.0 + grad * 58.0

            # Subtle radial glow in center
            radial = max(0.0, 1.0 - math.hypot(nx, ny + 0.1) * 0.85)
            r += radial * 34.0
            g += radial * 42.0
            b += radial * 92.0

            # Subtle inner border highlight
            border_dist = abs(sdf + 0.025)
            if border_dist < 0.025:
                border_strength = (1.0 - border_dist / 0.025) * 0.35
                r += 110.0 * border_strength
                g += 125.0 * border_strength
                b += 225.0 * border_strength

            # Draw graph edges
            min_edge = min(
                dist_to_segment(nx, ny, a[0], a[1], b_pt[0], b_pt[1])
                for a, b_pt in edges
            )
            if min_edge < edge_half_width + aa:
                e_alpha = max(0.0, min(1.0, (edge_half_width + aa - min_edge) / (2.0 * aa)))
                r = r * (1.0 - e_alpha) + 148.0 * e_alpha
                g = g * (1.0 - e_alpha) + 163.0 * e_alpha
                b = b * (1.0 - e_alpha) + 255.0 * e_alpha

            # Draw graph nodes (top = indigo, left = emerald, right = sky)
            node_specs = [
                (n_top, (129.0, 140.0, 248.0)),
                (n_left, (52.0, 211.0, 153.0)),
                (n_right, (96.0, 165.0, 250.0)),
            ]
            for (cx, cy), (nr, ng, nb) in node_specs:
                d = math.hypot(nx - cx, ny - cy)
                if d < node_radius + aa:
                    n_alpha = max(0.0, min(1.0, (node_radius + aa - d) / (2.0 * aa)))
                    r = r * (1.0 - n_alpha) + nr * n_alpha
                    g = g * (1.0 - n_alpha) + ng * n_alpha
                    b = b * (1.0 - n_alpha) + nb * n_alpha

            idx = (py * size + px) * 4
            pixels[idx] = clamp(r)
            pixels[idx + 1] = clamp(g)
            pixels[idx + 2] = clamp(b)
            pixels[idx + 3] = clamp(alpha * 255.0)

    return bytes(pixels)


def png_chunk(chunk_type: bytes, data: bytes) -> bytes:
    crc = zlib.crc32(chunk_type + data) & 0xFFFFFFFF
    return struct.pack(">I", len(data)) + chunk_type + data + struct.pack(">I", crc)


def encode_rgba_png(width: int, height: int, rgba: bytes) -> bytes:
    signature = b"\x89PNG\r\n\x1a\n"
    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    raw = bytearray()
    stride = width * 4
    for y in range(height):
        raw.append(0)  # Filter type 0 (None)
        raw.extend(rgba[y * stride : (y + 1) * stride])
    idat = zlib.compress(bytes(raw), level=9)
    return signature + png_chunk(b"IHDR", ihdr) + png_chunk(b"IDAT", idat) + png_chunk(b"IEND", b"")


def encode_ico(entries: list[tuple[int, bytes]]) -> bytes:
    """Encodes PNG-backed ICO container supported by Windows Vista+ and Tauri."""
    header = struct.pack("<HHH", 0, 1, len(entries))
    offset = 6 + 16 * len(entries)
    dir_entries = bytearray()
    payload = bytearray()
    for size, png_bytes in entries:
        dim = 0 if size >= 256 else size
        dir_entries.extend(
            struct.pack("<BBBBHHII", dim, dim, 0, 0, 1, 32, len(png_bytes), offset)
        )
        payload.extend(png_bytes)
        offset += len(png_bytes)
    return header + bytes(dir_entries) + bytes(payload)


def encode_icns(entries: list[tuple[bytes, bytes]]) -> bytes:
    """Encodes a standard PNG-backed Apple ICNS container for macOS Tauri v2 bundles."""
    body = bytearray()
    for ostype, png_bytes in entries:
        if len(ostype) != 4:
            raise ValueError(f"ICNS chunk type must be 4 bytes, got {ostype!r}")
        body.extend(ostype)
        body.extend(struct.pack(">I", 8 + len(png_bytes)))
        body.extend(png_bytes)
    total_size = 8 + len(body)
    return b"icns" + struct.pack(">I", total_size) + bytes(body)


def main() -> None:
    icons_dir = Path(__file__).resolve().parent.parent / "src-tauri" / "icons"
    icons_dir.mkdir(parents=True, exist_ok=True)

    rendered: dict[int, bytes] = {}
    for size in (32, 128, 256, 512):
        rendered[size] = encode_rgba_png(size, size, render_icon_rgba(size))

    targets = {
        "32x32.png": rendered[32],
        "128x128.png": rendered[128],
        "128x128@2x.png": rendered[256],
        "icon.png": rendered[256],
        "icon.ico": encode_ico([(32, rendered[32]), (256, rendered[256])]),
        "icon.icns": encode_icns(
            [
                (b"icp5", rendered[32]),
                (b"ic07", rendered[128]),
                (b"ic08", rendered[256]),
                (b"ic09", rendered[512]),
            ]
        ),
    }

    for filename, content in targets.items():
        path = icons_dir / filename
        path.write_bytes(content)
        print(f"Generated {path.relative_to(icons_dir.parent.parent)} ({len(content)} bytes)")


if __name__ == "__main__":
    main()
