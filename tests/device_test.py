"""Prüft die installierte APK auf einem Gerät oder Emulator gegen Transkriptor (Attrappe statt Whisper).

Aufruf: python tests/device_test.py <adb> <gerät> <apk> <ordner von Transkriptor> <aufnahmen> <ausgabeordner> [--lang en]
<aufnahmen> enthält dialog_de.mp3, .mp4, .mkv und .webm (erzeugt von tools/make_test_media.py in Transkriptor).
Mit --screenshots entstehen stattdessen die Bilder für docs/screenshots/<sprache>.
"""
import argparse
import json
import os
import re
import subprocess
import sys
import time
import traceback
import xml.etree.ElementTree as ET
from pathlib import Path

ap = argparse.ArgumentParser()
for name in ("adb", "serial", "apk", "project", "media", "out"):
    ap.add_argument(name)
ap.add_argument("--lang", default="en")
ap.add_argument("--package", default="app.transkriptorremote")
ap.add_argument("--pc-app", default="Transkriptor")
ap.add_argument("--no-language-screen", action="store_true")
ap.add_argument("--screenshots", action="store_true")
A = ap.parse_args()
ADB, SERIAL, APK, PROJECT, OUT, PKG = A.adb, A.serial, A.apk, A.project, Path(A.out), A.package
OUT.mkdir(parents=True, exist_ok=True)
CLS = "app.transkriptorremote"  # Klassen behalten ihren Namen, auch wenn eine Ausgabe eine andere Paketkennung hat
PORT = 48777
RES = Path(__file__).resolve().parents[1] / "app/src/main/res"
TEXTS = {n.get("name"): (n.text or "").replace("\\'", "'").replace('\\"', '"') for n in ET.parse(RES / ("values" if A.lang == "en" else f"values-{A.lang}") / "strings.xml").getroot()}
NATIVE = dict(re.findall(r'"(\w\w)" to "([^"]+)"', (RES.parent / "java/app/transkriptorremote/Language.kt").read_text(encoding="utf-8")))
MEDIA = Path(A.media)


def t(name, *args):
    """Text der App in der geprüften Sprache."""
    s = TEXTS[name]
    for i, a in enumerate(args, 1):
        s = s.replace(f"%{i}$s", str(a)).replace(f"%{i}$d", str(a))
    return s


results = []


def adb(*a, raw=False, timeout=60, check=False):
    r = subprocess.run([ADB, "-s", SERIAL, *a], capture_output=True, timeout=timeout)
    if check and r.returncode:
        raise RuntimeError(r.stderr.decode("utf-8", "replace"))
    return r.stdout if raw else r.stdout.decode("utf-8", "replace") + r.stderr.decode("utf-8", "replace")


def sh(cmd, **k):
    return adb("shell", cmd, **k)


def ok(name, cond, info=""):
    results.append((name, bool(cond)))
    print(("ok     " if cond else "FEHLER ") + name + ("" if cond else f"  {str(info)[:600]}"), flush=True)
    if not cond:
        shot("fehler-" + re.sub(r"\W+", "-", name)[:40])


def shot(name):
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True))


def nodes():
    for _ in range(4):
        sh("uiautomator dump /sdcard/ui.xml")
        data = adb("exec-out", "cat", "/sdcard/ui.xml", raw=True)
        try:
            return [n.attrib for n in ET.fromstring(data.decode("utf-8")).iter("node")]
        except (ET.ParseError, UnicodeDecodeError):
            time.sleep(0.5)
    return []


def find(text, exact=True, last=False):
    hits = [n for n in nodes() if any((v == text) if exact else (text in v) for v in (n["text"], n["content-desc"]))]
    return (hits[-1] if last else hits[0]) if hits else None


def wait(text, timeout=25, exact=False):
    end = time.time() + timeout
    while time.time() < end:
        n = find(text, exact)
        if n:
            return n
        time.sleep(0.4)
    raise AssertionError(f"„{text}“ erscheint nicht; sichtbar: {[n['text'] for n in nodes() if n['text']]}")


def tap(text, exact=True, last=False, timeout=25):
    wait(text, timeout, exact)
    n = find(text, exact, last)
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n["bounds"]))
    sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
    time.sleep(0.8)


def until(name, fn, timeout=30):
    end = time.time() + timeout
    v = None
    while time.time() < end:
        v = fn()
        if v:
            ok(name, True)
            return v
        time.sleep(0.5)
    ok(name, False, v)
    return None


class Pc:
    def __init__(self, seconds=14, **env):
        self.p = subprocess.Popen([sys.executable, "-X", "utf8", "tools/remote_demo.py", str(OUT / "pc"), str(seconds), str(PORT)], cwd=PROJECT, stdin=subprocess.PIPE,
                                  stdout=subprocess.PIPE, stderr=open(OUT / "pc.err", "wb"), env={**os.environ, **env})
        while b"READY" not in self.p.stdout.readline():
            if self.p.poll() is not None:
                raise RuntimeError("Transkriptor startet nicht")

    def cmd(self, c):
        self.p.stdin.write((c + "\n").encode())
        self.p.stdin.flush()
        return self.p.stdout.readline().decode("utf-8").strip()

    def received(self, name):
        """Auf dem PC angekommene Aufnahme."""
        return next((p for p in (OUT / "pc/data/inbox").glob(f"*/{name}")), None)


def seconds(path):
    """Länge der Tonspur einer empfangenen Datei, gelesen wie im echten Lauf."""
    code = "import sys; from transkriptor import engine; print(len(engine.decode(sys.argv[1])) / 16000)"
    r = subprocess.run([sys.executable, "-X", "utf8", "-c", code, str(path)], capture_output=True, cwd=PROJECT)
    try:
        return float(r.stdout.split()[-1])
    except (IndexError, ValueError):
        return 0.0 if print(r.stderr.decode("utf-8", "replace")[-500:]) else 0.0


def share(name, content, mime="audio/mpeg", start_wait=None):
    f = OUT / "share.tmp"
    f.write_bytes(content)
    adb("push", str(f), f"/sdcard/Download/{name}")
    sh(f"content call --uri content://media --method scan_volume --arg external_primary")
    q = ""
    for _ in range(20):
        q = sh(f"content query --uri content://media/external/file --projection _id:_display_name --where \"_display_name='{name}'\"")
        if "_id=" in q:
            break
        time.sleep(0.5)
    fid = re.search(r"_id=(\d+)", q).group(1)
    sh(f"am start -n {PKG}/{CLS}.ShareActivity -a android.intent.action.SEND -d content://media/external/file/{fid} -t {mime} --eu android.intent.extra.STREAM content://media/external/file/{fid} --grant-read-uri-permission")
    wait(start_wait or t("send_title"))


def allow():
    """Frage nach der Benachrichtigungs-Erlaubnis bestätigen, falls sie erscheint."""
    for _ in range(8):
        hit = next((n for n in nodes() if n["text"].lower() in ("zulassen", "allow")), None)
        if hit:
            tap(hit["text"])
            return
        time.sleep(0.5)


def front():
    sh(f"am start -n {PKG}/{CLS}.MainActivity")
    time.sleep(1)


def run():
    print("Android", sh("getprop ro.build.version.release").strip(), "API", sh("getprop ro.build.version.sdk").strip())
    adb("uninstall", PKG)
    ok("Installation", "Success" in adb("install", "-r", APK, timeout=180))
    adb("reverse", f"tcp:{PORT}", f"tcp:{PORT}")
    pc = Pc()
    try:
        sh("logcat -c")
        for _ in range(20):  # kurz nach dem Hochfahren kennt Android die neue App noch nicht
            if "Error" not in sh(f"am start -W -n {PKG}/{CLS}.MainActivity"):
                break
            time.sleep(3)
        if not A.no_language_screen:
            wait(NATIVE["en"])
            shot("00-sprache")
            tap(NATIVE[A.lang])
        wait(t("pair_title"))
        shot("01-koppeln")
        ok("App startet", True)

        # Scanner öffnen
        sh(f"pm grant {PKG} android.permission.CAMERA")
        tap(t("scan"))
        time.sleep(3)
        ok("Scanner öffnet", "CaptureActivity" in sh("dumpsys activity activities | grep -i ResumedActivity"))
        sh("input keyevent BACK")
        time.sleep(1)

        # Code eintippen
        link = pc.cmd("pair")
        tap(t("paste"))
        wait(t("paste_label"))
        tap(t("paste_label"), exact=False)
        sh(f"input text '{link}'")
        time.sleep(1)
        shot("02-code")
        tap(t("connect"))
        until("Kopplung per eingegebenem Code", lambda: find(t("empty_title")), 20)
        shot("03-leer")
        sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")

        # Aufnahme teilen: Sprache und Sprecher je Aufnahme
        share("Besprechung.mp3", (MEDIA / "dialog_de.mp3").read_bytes())
        tap(t("lang_de"))
        tap(t("diarize"))
        shot("04-teilen")
        tap(t("send"))
        front()
        until("Transkription läuft", lambda: find(t("file_of", 1, 1)) and find(t("st_transcribing"), exact=False), 25)
        until("Vordergrunddienst läuft", lambda: "isForeground=true" in sh(f"dumpsys activity services {PKG}/{CLS}.service.LinkService"), 10)

        # Videos während des Laufs: nur die Tonspur
        for name, src, mime in (("Vortrag.mp4", "dialog_de.mp4", "video/mp4"), ("Webinar.mkv", "dialog_de.mkv", "video/x-matroska"), ("Clip.webm", "dialog_de.webm", "video/webm")):
            data = (MEDIA / src).read_bytes()
            share(name, data, mime)
            if name == "Vortrag.mp4":
                shot("05-video-teilen")
            tap(t("send"))
            got = until(f"{name} kommt an", lambda: pc.received(name), 25)
            if got:
                length = seconds(got)
                ok(f"{name}: Tonspur vollständig ({got.stat().st_size} statt {len(data)} Bytes, {length:.1f} s)", 28 < length < 33 and got.stat().st_size <= len(data) * 1.02)
        front()
        until("geteilte Videos eingereiht", lambda: find(t("queued"), exact=False), 20)
        shot("06-laeuft")
        tap(t("pause"))
        until("Pause", lambda: find(t("resume")) and find(t("paused_state"), exact=False), 10)
        tap(t("resume"))
        share("bild.xyz", b"nichts", "audio/x-unbekannt")
        tap(t("send"))
        front()

        # Im Hintergrund fertig werden
        sh("input keyevent HOME")
        time.sleep(2)
        note = sh("dumpsys notification --noredact")
        ok("Fortschritt als Benachrichtigung", t("converting_title", 1, 1)[:18] in note, re.findall(r"android.title=.*", note)[:6])
        until("Meldung „Transkription fertig“ im Hintergrund", lambda: t("done_title") in sh("dumpsys notification --noredact | grep android.title"), 200)
        sh("cmd statusbar expand-notifications")
        time.sleep(1.5)
        shot("07-benachrichtigung")
        sh("cmd statusbar collapse")
        until("Dienst beendet sich danach", lambda: "isForeground=true" not in sh(f"dumpsys activity services {PKG}/{CLS}.service.LinkService"), 40)

        # Transkripte lesen
        front()
        shot("08-fertig")
        tap(t("tab_library"))
        wait("Besprechung.mp3")
        shot("09-transkripte")
        tap("Besprechung.mp3")
        until("Transkript lesbar, Sprecher getrennt", lambda: find("Guten Morgen zusammen", exact=False) and (find("Sprecher 2") or find("Speaker 2")), 15)
        shot("10-lesen")
        tap(t("copy"))
        time.sleep(1)
        tap(t("share_text"))
        time.sleep(2.5)
        shot("11-text-teilen")
        ok("Text teilen öffnet die App-Auswahl", re.search(r"Chooser|Resolver", sh("dumpsys activity activities | grep -i ResumedActivity")), sh("dumpsys activity activities | grep -i ResumedActivity"))
        sh("input keyevent BACK")
        time.sleep(1.5)
        for item, ext in (("save_txt", "txt"), ("save_pdf", "pdf")):
            tap(t("more"))
            if ext == "txt":
                shot("12-menue")
            tap(t(item))
            until(f"{ext.upper()} in Downloads", lambda: f".{ext}" in sh(f"ls '/sdcard/Download/{A.pc_app}/'"), 25)
        size = sh(f"stat -c %s '/sdcard/Download/{A.pc_app}/Besprechung.pdf'").strip()
        ok("PDF vollständig", size == str((OUT / "pc/out/Besprechung.pdf").stat().st_size), size)
        tap(t("more"))
        tap(t("share_pdf"))
        time.sleep(2.5)
        ok("PDF teilen öffnet die App-Auswahl", re.search(r"Chooser|Resolver", sh("dumpsys activity activities | grep -i ResumedActivity")))
        sh("input keyevent BACK")
        time.sleep(1)
        sh("input keyevent BACK")
        wait("Vortrag.mp4")
        tap(t("search"), exact=True)
        sh("input text 'acht%sProzent'")
        time.sleep(2)
        shot("13-suche")
        ok("Suche im Text", find("Besprechung.mp3") and find("Vortrag.mp4"))
        sh("input text 'xyz'")
        until("Suche ohne Treffer", lambda: find(t("no_hits")), 8)
        sh("input keyevent BACK")
        time.sleep(1)
        if not find(t("tab_queue")):
            front()

        # Abbruch mitten im Senden: PC kurz weg, danach geht es an derselben Stelle weiter
        import wave, io
        buf = io.BytesIO()
        with wave.open(buf, "wb") as w:
            w.setnchannels(2), w.setsampwidth(2), w.setframerate(48000)
            w.writeframes(bytes(range(256)) * (400 * 4096))
        big = buf.getvalue()
        share("Lang.wav", big, "audio/x-wav")
        if find(t("start_now")):
            tap(t("start_now"))
        tap(t("send"))
        part = lambda: next(iter((OUT / "pc/data/inbox").glob("*.part")), None)  # noqa: E731
        end = time.time() + 60
        while time.time() < end and not (part() and part().stat().st_size > 10_000_000):
            time.sleep(0.05)
        pc.cmd("stop")
        time.sleep(1.5)
        before = part().stat().st_size if part() else -1
        front()
        until("Ausfall wird gemeldet", lambda: find(t("off_unreachable")), 25)
        tap(t("tab_queue"))
        shot("14-abgebrochen")
        time.sleep(3)
        kept = part().stat().st_size if part() else -1
        pc.cmd("start")
        got = until("Übertragung kommt nach dem Abbruch an", lambda: pc.received("Lang.wav"), 120)
        ok(f"… fortgesetzt bei {before / 1e6:.0f} von {len(big) / 1e6:.0f} MB, Datei unversehrt", got and 0 < before < len(big) and kept == before and got.read_bytes() == big, (before, kept))

        # Offline: Texte bleiben lesbar, Neues wartet und übersteht einen Neustart
        adb("reverse", "--remove-all")
        pc.cmd("stop")
        until("Verbindung weg", lambda: find(t("off_unreachable")), 25)
        share("Spaeter.mp3", (MEDIA / "dialog_de.mp3").read_bytes())
        shot("15-teilen-offline")
        tap(t("start_now"))
        tap(t("send"))
        front()
        ok("Sendung wartet", wait(t("transfer_waiting")))
        sh(f"am force-stop {PKG}")
        sh(f"am start -W -n {PKG}/{CLS}.MainActivity")
        ok("wartende Sendung übersteht App-Neustart", wait("Spaeter.mp3"))
        shot("16-wartet")
        tap(t("tab_library"))
        tap("Besprechung.mp3")
        until("Transkript ohne PC lesbar", lambda: find("Guten Morgen zusammen", exact=False), 10)
        sh("input keyevent BACK")
        pc.cmd("start")
        adb("reverse", f"tcp:{PORT}", f"tcp:{PORT}")
        until("Sendung wird nachgeholt und transkribiert", lambda: (OUT / "pc/out/Spaeter.txt").exists(), 90)

        # Einstellungen, Drehen, dunkles Design
        tap(t("tab_settings"))
        wait(t("model"))
        shot("17-einstellungen")
        tap(t("model"))
        time.sleep(1)
        shot("18-modelle")
        tap("small")
        until("Modell am PC geändert", lambda: '"model": "small"' in (OUT / "pc/config/settings.json").read_text(encoding="utf-8"), 10)
        sh("input swipe 500 1700 500 500 300")
        time.sleep(1)
        shot("19-einstellungen-unten")
        sh("cmd uimode night yes")
        time.sleep(2)
        tap(t("tab_queue"))
        time.sleep(1)
        shot("20-dunkel")
        sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1")
        time.sleep(3)
        shot("21-quer")
        ok("Drehen ohne Absturz", find(t("tab_queue")))
        sh("settings put system user_rotation 0; cmd uimode night no; settings put system font_scale 1.5")
        time.sleep(3)
        shot("22-grosse-schrift")
        sh("settings put system font_scale 1.0")
        time.sleep(2)

        # Kopplung aufheben löscht die Texte auf dem Handy
        tap(t("tab_settings"))
        for _ in range(4):
            if find(t("unpair")):
                break
            sh("input swipe 500 1700 500 500 300")
            time.sleep(1)
        tap(t("unpair"))
        time.sleep(0.5)
        tap(t("unpair"), last=True)
        until("Kopplung aufgehoben", lambda: find(t("pair_title")), 15)
        ok("PC kennt das Handy nicht mehr", '"devices": []' in (OUT / "pc/data/remote/devices.json").read_text(encoding="utf-8"))
    finally:
        log = adb("logcat", "-d", "-v", "brief", timeout=90)
        (OUT / "logcat.txt").write_text(log, encoding="utf-8")
        crash = [ln for ln in log.splitlines() if "FATAL EXCEPTION" in ln or f"ANR in {PKG}" in ln]
        ok("keine Abstürze im Systemprotokoll", not crash, crash[:3])
        pc.p.kill()


def screenshots():
    """Sechs Bilder mit erfundenen Aufnahmen; die Uhr in der Statusleiste steht fest."""
    first, second, third = {"de": ("Besprechung.mp3", "Interview.mp3", "Vorlesung.mkv"), "fr": ("Conseil.mp3", "Entretien.mp3", "Cours.mkv")}.get(
        A.lang, ("Meeting.mp3", "Interview.mp3", "Lecture.mkv"))
    spoken = A.lang if A.lang in ("de", "fr") else "en"
    adb("uninstall", PKG)
    ok("Installation", "Success" in adb("install", "-r", APK, timeout=180))
    adb("reverse", f"tcp:{PORT}", f"tcp:{PORT}")
    sh("cmd overlay enable com.android.internal.systemui.navbar.gestural")
    sh("settings put global sysui_demo_allowed 1")
    for extra in ("enter", "clock -e hhmm 1000", "battery -e level 100 -e plugged false", "network -e wifi show -e level 4 -e fully true -e mobile hide", "notifications -e visible false"):
        sh(f"am broadcast -a com.android.systemui.demo -e command {extra}")
    pc = Pc(36, TRANSKRIPTOR_DEMO_LAN="1", TRANSKRIPTOR_DEMO_LANG=spoken, TRANSKRIPTOR_DEMO_CFG=json.dumps({"ui_language": A.lang, "model": "large-v3", "diarize": True}))
    try:
        sh(f"am start -W -n {PKG}/{CLS}.MainActivity")
        tap(NATIVE[A.lang])
        wait(t("pair_title"))
        time.sleep(1)
        shot("01-pair")
        sh(f"pm grant {PKG} android.permission.CAMERA; pm grant {PKG} android.permission.POST_NOTIFICATIONS")
        link = pc.cmd("pair")
        tap(t("paste"))
        tap(t("paste_label"), exact=False)
        sh(f"input text '{link}'")
        time.sleep(1)
        tap(t("connect"))
        wait(t("empty_title"))
        share(first, (MEDIA / "dialog_de.mp3").read_bytes())
        tap(t("send"))
        front()
        until("erste Aufnahme fertig", lambda: (OUT / f"pc/out/{Path(first).stem}.pdf").exists(), 60)
        share(second, (MEDIA / "dialog_de.mp3").read_bytes())
        time.sleep(1)
        shot("02-send")
        tap(t("send"))
        share(third, (MEDIA / "dialog_de.mkv").read_bytes(), "video/x-matroska")
        tap(t("send"))
        front()
        time.sleep(8)  # Meldungen über das Senden verschwinden lassen
        until("läuft", lambda: (lambda s: t("queued") in s and t("st_transcribing") in s and re.search(r"[2-9]\d\s?%", s))(" ".join(n["text"] for n in nodes())), 60)
        shot("03-recordings")
        until("alles fertig", lambda: (OUT / f"pc/out/{Path(third).stem}.pdf").exists(), 150)
        tap(t("tab_library"))
        wait(third)
        time.sleep(2)
        shot("04-transcripts")
        tap(first)
        time.sleep(3)
        shot("05-read")
        sh("input keyevent BACK")
        tap(t("tab_settings"))
        wait(t("model"))
        time.sleep(1)
        shot("06-settings")
    finally:
        pc.p.kill()


try:
    screenshots() if A.screenshots else run()
except Exception as e:  # noqa: BLE001
    traceback.print_exc(file=sys.stdout)
    ok("Ablauf vollständig", False, e)
bad = [n for n, g in results if not g]
print(f"{len(results) - len(bad)}/{len(results)} bestanden", bad or "")
sys.exit(1 if bad else 0)
