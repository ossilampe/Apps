"""Nachgestellte Part-DB-API mit erfundenen Daten, nur zum Ausprobieren der App im Emulator (http://10.0.2.2:8099, Token tcp_test)."""
import json, re, struct, zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

def ref(i, n, path=None, parent=None):
    r = {"id": i, "name": n, "full_path": path or n}
    if parent: r["parent"] = f"/api/x/{parent['id']}"
    return r

A = ref(1, "Schrank A")
LOC = [A] + [ref(i + 1, f"Fach A{i}", f"Schrank A → Fach A{i}", A) for i in range(1, 5)] + [ref(6, "Schrank B")]
CAT = [ref(1, "Halbleiter"), ref(2, "Transistoren", "Halbleiter → Transistoren", {"id": 1, "name": "Halbleiter"}), ref(3, "Widerstände")]
FOOT = [ref(1, "TO-92"), ref(2, "SOT-23"), ref(3, "0805")]
MAN = [ref(1, "Beispiel GmbH")]
PARTS = []

def part(name, desc, cat, foot, lots, minimum=0, **more):
    pid = len(PARTS) + 1
    PARTS.append({"id": pid, "name": name, "description": desc, "comment": "", "ipn": None, "category": CAT[cat], "footprint": FOOT[foot],
        "manufacturer": MAN[0], "manufacturer_product_number": name, "tags": "Test", "minamount": minimum, "partUnit": None,
        "partLots": [{"id": pid * 10 + n, "amount": a, "instock_unknown": a is None, "storage_location": LOC[l], "description": "", "reserved_amount": 0} | ({"amount": 0} if a is None else {})
                     for n, (l, a) in enumerate(lots)], **more})

pic = {"id": 1, "name": "Foto", "picture": True, "internal_path": "/media/foto.png", "thumbnail_url": "//10.0.2.2:8099/media/foto.png", "attachment_type": ref(1, "Bilder")}
sheet = {"id": 2, "name": "Datenblatt BC547", "picture": False, "internal_path": "/media/blatt.pdf", "thumbnail_url": None, "attachment_type": ref(2, "Datenblätter")}
part("BC547B", "NPN-Transistor, 45 V, 100 mA", 1, 0, [(3, 84)], 20, master_picture_attachment=pic, attachments=[pic, sheet],
     parameters=[{"name": "Uce max.", "value_max": 45, "unit": "V"}, {"name": "Ic max.", "value_max": 100, "unit": "mA"}])
part("BC547C", "NPN-Transistor, hohe Verstärkung", 1, 0, [(4, 6)], 20)
part("BC847B", "NPN-Transistor, SMD", 1, 1, [(2, 210), (5, 40)])
part("Widerstand 10k", "Metallschicht 1 %", 2, 2, [(1, None)])
for i in range(1, 71): part(f"Widerstand Nr. {i:02}", "Zum Testen langer Listen", 2, 2, [(5, i)])

def png(w=240, h=180):
    raw = b"".join(b"\0" + b"".join((b"\x30\x30\x30" if 70 < x < 170 and 40 < y < 110 else b"\xc0\xc0\xc0" if y >= 110 and x in (90, 91, 120, 121, 150, 151) else b"\xff\xff\xff") for x in range(w)) for y in range(h))
    c = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    return b"\x89PNG\r\n\x1a\n" + c(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) + c(b"IDAT", zlib.compress(raw)) + c(b"IEND", b"")

def full(p):
    lots = p["partLots"]
    return p | {"total_instock": sum(l["amount"] for l in lots if not l["instock_unknown"])}

def like(v, pat):
    rx = re.escape(re.sub(r"\\(.)", lambda m: chr(0xE000 + ord(m[1])), pat)).replace("%", ".*").replace("_", ".")
    return re.fullmatch(re.sub("[\ue000-\ue0ff]", lambda m: re.escape(chr(ord(m[0]) - 0xE000)), rx), v or "", re.I | re.S)

def under(groups, v):
    i = int(v.rstrip("+"))
    return {i} | {g["id"] for g in groups if v.endswith("++") and g.get("parent", "").endswith(f"/{i}")}

class H(BaseHTTPRequestHandler):
    def out(self, data, code=200, kind="application/json"):
        body = data if isinstance(data, bytes) else json.dumps(data).encode()
        self.send_response(code); self.send_header("Content-Type", kind); self.send_header("Content-Length", str(len(body))); self.end_headers(); self.wfile.write(body)

    def handle_any(self):
        u = urlparse(self.path); q = {k: v[0] for k, v in parse_qs(u.query).items()}; path = u.path
        if self.headers.get("Authorization") != "Bearer tcp_test": return self.out({"detail": "Unauthorized"}, 401)
        if path == "/media/foto.png": return self.out(png(), kind="image/png")
        if path == "/media/blatt.pdf": return self.out(b"%PDF-1.4\n%%EOF", kind="application/pdf")
        size, page = int(q.get("itemsPerPage", 30)), int(q.get("page", 1))
        cut = lambda l: self.out(l[(page - 1) * size: page * size])
        if path == "/api/tokens/current": return self.out({"name": "Test", "level": 2})
        groups = {"categories": CAT, "storage_locations": LOC, "manufacturers": MAN, "footprints": FOOT}
        name, _, i = path.removeprefix("/api/").partition("/")
        if name in groups:
            if i: return self.out(next((g for g in groups[name] if g["id"] == int(i)), {}))
            return cut(groups[name])
        if name == "parts":
            if i:
                p = next((p for p in PARTS if p["id"] == int(i)), None)
                return self.out(full(p)) if p else self.out({}, 404)
            l = [full(p) for p in PARTS]
            for f in ("name", "description", "comment", "ipn", "manufacturer_product_number"):
                if f in q: l = [p for p in l if like(p[f], q[f])]
            if "tags" in q: l = [p for p in l if q["tags"].lower() in p["tags"].lower().split(",")]
            if "minamount[gt]" in q: l = [p for p in l if p["minamount"] > 0]
            for f in ("category", "footprint", "manufacturer"):
                if f in q: ids = under(groups["categories" if f == "category" else f + "s"], q[f]); l = [p for p in l if p[f]["id"] in ids]
            if "storage_location" in q:
                ids = under(LOC, q["storage_location"]); l = [p for p in l if any(x["storage_location"]["id"] in ids for x in p["partLots"])]
            return cut(sorted(l, key=lambda p: p["name"].lower()))
        if name == "part_lots" and i:
            for p in PARTS:
                for x in p["partLots"]:
                    if x["id"] == int(i):
                        if self.command == "PATCH":
                            x.update(json.loads(self.rfile.read(int(self.headers["Content-Length"])))); print("PATCH", i, x["amount"], q.get("_comment"), flush=True)
                        return self.out(x | {"part": {"id": p["id"], "name": p["name"]}})
        return self.out([] if name == "part_lots" and not i else {}, 200 if name == "part_lots" and not i else 404)

    do_GET = do_PATCH = handle_any

ThreadingHTTPServer(("127.0.0.1", 8099), H).serve_forever()
