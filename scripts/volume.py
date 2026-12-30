#!/usr/bin/env python3
"""Carga miles de capturas inventadas en un emulador y mide Shoebox con ellas.

  python3 scripts/volume.py emulator-5580 load 10000     crea y copia las imágenes
  python3 scripts/volume.py emulator-5580 measure [app]  arranque, desplazamiento y ritmo de lectura (cerca de un minuto)

Solo en emuladores: llena Pictures/Screenshots. Necesita Pillow.
"""
import datetime
import multiprocessing
import os
import random
import re
import subprocess
import sys
import tarfile
import tempfile
import time

WORDS = "factura pedido reunión viaje hotel receta banco concierto mensaje código entrada luz agua cena tren libro casa mañana viernes total".split()
APPS = ["Chrome", "WhatsApp", "Gmail", "Maps", "Instagram", "Slack"]


def draw(job):
    from PIL import Image, ImageDraw, ImageFont
    folder, i, at = job
    rnd = random.Random(i)
    image = Image.new("RGB", (720, 1600), tuple(rnd.randrange(200, 256) for _ in range(3)))
    pen = ImageDraw.Draw(image)
    font = ImageFont.load_default(34)
    for _ in range(3):
        x, y = rnd.randrange(600), rnd.randrange(1400)
        pen.rectangle((x, y, x + rnd.randrange(60, 400), y + rnd.randrange(60, 400)), fill=tuple(rnd.randrange(120, 256) for _ in range(3)))
    for line in range(14):
        pen.text((40, 120 + line * 90), " ".join(rnd.choices(WORDS, k=4)) + f" {rnd.randrange(9999)}", font=font, fill="#111")
    image.save(f"{folder}/Screenshot_{at:%Y%m%d_%H%M%S}_{rnd.choice(APPS)}.jpg", quality=60)


def adb(device, *command):
    return subprocess.run(["adb", "-s", device, *command], capture_output=True, text=True).stdout


def load(device, count):
    now = datetime.datetime.now().replace(microsecond=0)
    with tempfile.TemporaryDirectory() as folder:
        jobs = [(folder, i, now - datetime.timedelta(minutes=37 * (i + 1))) for i in range(count)]
        with multiprocessing.Pool(max(1, (os.cpu_count() or 4) - 4)) as pool:
            pool.map(draw, jobs, chunksize=50)
        archive = folder + ".tar"
        with tarfile.open(archive, "w") as tar:
            for name in os.listdir(folder):
                tar.add(f"{folder}/{name}", name)
        adb(device, "push", archive, "/data/local/tmp/volume.tar")
        os.remove(archive)
    print(adb(device, "shell", "mkdir -p /sdcard/Pictures/Screenshots && cd /sdcard/Pictures/Screenshots && tar xf /data/local/tmp/volume.tar; rm /data/local/tmp/volume.tar; "
              "content call --method scan_volume --uri content://media --arg external_primary; ls | wc -l"))


def pending(device, app):
    """Lo que dice la app en Inicio mientras lee: "Reading 9 000 screenshots…"."""
    adb(device, "shell", "uiautomator dump /data/local/tmp/u.xml")
    found = re.search(r'text="(?:Reading|Leyendo) ([\d., \u00a0\u202f]+)', adb(device, "shell", "cat /data/local/tmp/u.xml"))
    return int(re.sub(r"\D", "", found[1])) if found else None


def measure(device, app):
    start = ["shell", f"am start -W -n {app}/dev.martinvergara.capturas.MainActivity"]
    times = []
    for _ in range(5):
        adb(device, "shell", f"am force-stop {app}")
        time.sleep(1)
        times.append(int(re.search(r"TotalTime: (\d+)", adb(device, *start))[1]))
        time.sleep(1)
    print("arranque en frío (ms):", sorted(times), "mediana", sorted(times)[2])
    size = re.search(r"(\d+)x(\d+)", adb(device, "shell", "wm size"))
    w, h = int(size[1]), int(size[2])
    adb(device, "shell", f"dumpsys gfxinfo {app} reset; for i in 1 2 3 4 5 6 7 8; do input swipe {w // 2} {h * 2 // 3} {w // 2} {h // 5} 150; sleep 0.3; done")
    for line in re.findall(r"(?:Janky frames:|50th percentile|90th percentile|99th percentile).*", adb(device, "shell", f"dumpsys gfxinfo {app}")):
        print("desplazamiento:", line)
    print("memoria:", re.search(r"TOTAL PSS:\s+(\d+)", adb(device, "shell", f"dumpsys meminfo {app}"))[1], "KB")
    adb(device, "shell", f"am force-stop {app}")
    adb(device, *start)
    time.sleep(3)
    before, t = pending(device, app), time.time()
    if before:
        time.sleep(30)
        after = pending(device, app) or 0
        rate = (before - after) / (time.time() - t)
        print(f"lectura: {rate:.1f} por segundo, quedan {after}" + (f", unos {after / rate / 60:.0f} min" if rate > 0 else ""))
    else:
        print("lectura: nada pendiente")


if __name__ == "__main__":
    if len(sys.argv) < 3 or not sys.argv[1].startswith("emulator-"):
        sys.exit(__doc__)
    if sys.argv[2] == "load":
        load(sys.argv[1], int(sys.argv[3]))
    else:
        measure(sys.argv[1], sys.argv[3] if len(sys.argv) > 3 else "dev.martinvergara.capturas")
