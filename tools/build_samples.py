# Copyright 2026 YiJin (易劲)
# SPDX-License-Identifier: Apache-2.0
"""Rebuild the original offline examples. Optional argument: CC0 Bearing.3mf from NOTICE."""
from hashlib import sha1
from math import cos, sin, tau, dist
from pathlib import Path
import sys
from xml.etree import ElementTree as xml
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

ASSETS = Path(__file__).resolve().parents[1] / "app/src/main/assets"
CORE = "http://schemas.microsoft.com/3dmanufacturing/core/2015/02"


def package(name, model):
    types = '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">' \
            '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>' \
            '<Default Extension="model" ContentType="application/vnd.ms-package.3dmanufacturing-3dmodel+xml"/></Types>'
    rels = '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' \
           '<Relationship Target="/3D/3dmodel.model" Id="rel0" ' \
           'Type="http://schemas.microsoft.com/3dmanufacturing/2013/01/3dmodel"/></Relationships>'
    with ZipFile(ASSETS / name, "w") as archive:
        for path, data in [("[Content_Types].xml", types), ("_rels/.rels", rels), ("3D/3dmodel.model", model)]:
            archive.writestr(ZipInfo(path), data, compress_type=ZIP_DEFLATED, compresslevel=9)


def palette(colors):
    return "".join(f'<base name="{name}" displaycolor="#{rgb}FF"/>' for name, rgb in colors)


def bearing(source):
    data = source.read_bytes()
    if sha1(f"blob {len(data)}\0".encode() + data).hexdigest() != "83211a411cac7f13298a53b47b1d34c4f842403b":
        raise ValueError("Expected the original Bearing.3mf linked in NOTICE")
    with ZipFile(source) as archive:
        model = archive.read("3D/3dmodel.model").decode()
    colors = [("Steel", "44ADB8"), ("Brass", "FFAD43"), ("Ceramic", "EAF3E6")]
    model = model.replace('<base name="White" displaycolor="#FFFFFFFF" />', palette(colors))
    for i, label in enumerate(["Ring", "Sun"] + [f"Planet {i+1}" for i in range(6)]):
        key = f'<object id="{i+2}" type="model" pid="1"'
        model = model.replace(key + ' pindex="0"', key + f' pindex="{[0, 2, 1][min(i, 2)]}" name="{label}"')
        model = model.replace(f'<object id="{i+10}"', f'<object id="{i+10}" name="{label}"')
    xml.fromstring(model)
    package("bearing.3mf", model)


def lighthouse():
    colors = [("Ivory", "FFF2D8"), ("Vermilion", "F05139"), ("Slate", "294263"),
              ("Amber", "FFC446"), ("Lagoon", "299AAC"), ("Sea pine", "319779"), ("Stone", "8298A4")]
    parts = {}

    # Closed frustums, including horizontal portholes. Combine details by selectable part.
    def drum(label, color, x, y, z, h, r, top=None, n=48, aspect=1, face=False, phase=0):
        verts, faces = parts.setdefault((label, color), ([], []))
        start = len(verts)
        for d, radius in [(0, r), (h, top if top is not None else r)]:
            for i in range(n):
                a = tau*i/n + phase
                u, v = radius*cos(a), radius*sin(a)*aspect
                verts.append((x+u, y-d, z+v) if face else (x+u, y+v, z+d))
        for i in range(n):
            a, b = start+i, start+(i+1) % n
            faces.extend([(a, b, b+n), (a, b+n, a+n)])
        for i in range(1, n-1):
            faces.extend([(start, start+i+1, start+i), (start+n, start+n+i, start+n+i+1)])

    def box(label, color, x, y, z, w, depth, h):
        drum(label, color, x, y, z, h, w/2**.5, n=4, aspect=depth/w, phase=tau/8)

    drum("Sea", 4, 0, 0, 0, 2.5, 31, 32)
    drum("Island", 6, 0, 0, 2.5, 4, 29, 25, 12)
    drum("Meadow", 5, 0, 0, 6.5, 1, 25, 24, 12)
    drum("Foundation", 2, -4, 0, 7.5, 3, 13, 12)
    for i in range(5):
        drum("Tower" if i % 2 == 0 else "Stripes", i % 2, -4, 0, 10.5+9*i, 9, 11-.8*i, 10.2-.8*i)
    box("Entrance", 2, -4, -10, 10.5, 5, 2, 7)
    drum("Entrance", 2, -4, -9, 17.5, 2, 2.5, face=True)
    for i in range(3):
        box("Steps", 0, -4, -12-1.4*i, 7.5, 7+i, 1.5, 3-i)
    for i in range(3):
        z, y = 24+i*9, -9.8+.8*i
        drum("Portholes", 2, -4, y+1, z, 1.6, 2.2, face=True)
        drum("Glass", 3, -4, y-.6, z, .35, 1.45, face=True)
    drum("Gallery", 2, -4, 0, 55.5, 3, 7.5, 11)
    drum("Gallery", 2, -4, 0, 58.5, 1, 11)
    drum("Beacon", 3, -4, 0, 59.5, 9, 6, n=12)
    for i in range(12):
        a = tau*i/12
        drum("Lantern frame", 2, -4+6*cos(a), 6*sin(a), 59.5, 9, .53, n=8)
        drum("Railings", 0, -4+10*cos(a), 10*sin(a), 59.5, 4, .36, n=8)
        drum("Railings", 0, -4+10*cos(a), 10*sin(a), 63, .75, .65, n=8)
    drum("Eaves", 2, -4, 0, 68.5, 1, 8)
    drum("Roof", 1, -4, 0, 69.5, 7, 8, 1.1, n=12)
    drum("Finial", 3, -4, 0, 76.5, 3, 1.2, .3)
    box("Cottage", 0, 13, 0, 7.5, 11, 12, 10)
    drum("Cottage roof", 1, 13, 0, 17.5, 5, 10, 2, n=4, phase=tau/8)
    box("Chimney", 2, 16, 2, 18, 2, 2, 5.5)
    box("Cottage windows", 2, 13, -6, 13, 5, .6, 3)
    for x, y, h in [(-18, 6, 19), (-17, -6, 13), (5, 15, 14), (15, -11, 10)]:
        drum("Trunks", 2, x, y, 7.5, 4, 1, n=8)
        for i in range(3):
            drum("Pines", 5, x, y, 10+h*.21*i, h*.45, h*(.28-.05*i), .15, n=8)

    resources = [f'<basematerials id="1">{palette(colors)}</basematerials>']
    build = []
    for idx, ((name, color), (verts, faces)) in enumerate(parts.items(), 2):
        points = "".join(f'<vertex x="{x:.4f}" y="{y:.4f}" z="{z:.4f}"/>' for x, y, z in verts)
        tris = "".join(f'<triangle v1="{a}" v2="{b}" v3="{c}"/>' for a, b, c in faces)
        resources.append(f'<object id="{idx}" name="{name}" type="model" pid="1" pindex="{color}">'
                         f'<mesh><vertices>{points}</vertices><triangles>{tris}</triangles></mesh></object>')
        build.append(f'<item objectid="{idx}"/>')
    package("lighthouse.3mf", f'<model xmlns="{CORE}" unit="millimeter" xml:lang="en-US">'
            f'<resources>{"".join(resources)}</resources><build>{"".join(build)}</build></model>')

def polar(a, r):
    return 50+r*cos(a), 50+r*sin(a)


def lamp(t):
    # The flutes rotate and grow deeper towards the waist.
    for inset in (0, .43):
        points = []
        for i in range(144):
            a = tau*i/144
            r = 14+3*cos(t*tau)+1.85*sin(12*a-1.6*tau*t)*(.5+.5*sin(t*tau/2))
            points.append(polar(a, r-inset))
        yield points


def rook(t):
    if t <= .89:
        profile = [(0, 13), (.04, 14), (.09, 14), (.14, 11), (.17, 11), (.19, 12),
                   (.22, 12), (.26, 9), (.47, 7.5), (.62, 7.2), (.65, 8.5), (.69, 8.5),
                   (.71, 8), (.78, 12), (.81, 12.8), (.84, 12.8), (.85, 12), (.89, 12)]
        for (a, r1), (b, r2) in zip(profile, profile[1:]):
            if t <= b:
                r = r1+(r2-r1)*(t-a)/(b-a)
                for inset in (0, .43):
                    yield [polar(tau*i/96, r-inset) for i in range(96)]
                break
    else:
        # Distinct crenellations make the travel moves visible at the crown.
        for tooth in range(6):
            angles = [tau*(tooth+i/20)/6 for i in range(12)]
            yield [polar(a, 12) for a in angles] + [polar(a, 8.5) for a in reversed(angles)]


def toolpaths(name, layers, section):
    lines = ["; LayerTrace viewer sample only. Do not run on a printer.",
             "; layer_height = 0.24", "; line_width = 0.43", "; nozzle_diameter = 0.4",
             "; filament_type = PLA", "G90", "M83"]
    for k in range(1, layers+1):
        lines.append(f"G0 Z{k*.24:.2f} F1200")
        for j, points in enumerate(section(k/layers)):
            x, y = points[0]
            lines.append(f"G0 X{x:.3f} Y{y:.3f} F7200")
            lines.append(";TYPE:Outer wall" if j != 1 or len(points) < 30 else ";TYPE:Inner wall")
            for i, (u, v) in enumerate(points[1:]+points[:1]):
                e = dist((x, y), (u, v))*.43*.24/(tau*.875**2/2)
                lines.append(f"G1 X{u:.3f} Y{v:.3f} E{e:.4f}" + (" F2400" if i == 0 else ""))
                x, y = u, v
    (ASSETS / name).write_text("\n".join(lines)+"\n", encoding="ascii", newline="\n")


if __name__ == "__main__":
    lighthouse()
    toolpaths("wave-lamp.gcode", 144, lamp)
    toolpaths("castle-rook.gcode", 160, rook)
    if len(sys.argv) > 1:
        bearing(Path(sys.argv[1]))
