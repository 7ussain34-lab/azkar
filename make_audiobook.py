#!/usr/bin/env python3
"""Turn azkar.json into an Arabic audiobook: one MP3 for أذكار الصباح and one
for أذكار المساء, with a chapter for each dhikr.

Each dhikr is read aloud and repeated as many times as its count, with a short
pause between repetitions so listeners can recite along.

Needs ffmpeg and `pip install edge-tts` (Microsoft neural voices, free, no key).

Usage:
  python make_audiobook.py                         # both sessions -> audiobook/
  python make_audiobook.py --session sabah
  python make_audiobook.py --voice ar-SA-ZariyahNeural   # female voice
  python make_audiobook.py --max-repeat 10         # cap long repetitions (e.g. 100x)
  python make_audiobook.py --telegram              # also post the MP3s to Telegram
"""
import argparse
import asyncio
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.error
import urllib.request
import uuid
from pathlib import Path

HERE = Path(__file__).resolve().parent

SESSIONS = {
    "sabah": {"title": "أذكار الصباح", "file": "azkar-sabah.mp3"},
    "masa": {"title": "أذكار المساء", "file": "azkar-masa.mp3"},
}
RATE = 24000            # Hz, mono
PAUSE_REPEAT = 1.2      # seconds between repetitions of the same dhikr
PAUSE_ITEM = 2.5        # seconds between two different adhkar
PAUSE_ANNOUNCE = 0.8    # seconds after "الذكر الأول ... ثلاث مرات"

ORDINALS = ["الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع",
            "الثامن", "التاسع", "العاشر", "الحادي عشر", "الثاني عشر", "الثالث عشر",
            "الرابع عشر", "الخامس عشر", "السادس عشر", "السابع عشر", "الثامن عشر",
            "التاسع عشر", "العشرون", "الحادي والعشرون", "الثاني والعشرون",
            "الثالث والعشرون", "الرابع والعشرون", "الخامس والعشرون"]
UNITS = {1: "واحدة", 2: "اثنتين", 3: "ثلاث", 4: "أربع", 5: "خمس", 6: "ست",
         7: "سبع", 8: "ثماني", 9: "تسع", 10: "عشر"}
TENS = {20: "عشرين", 25: "خمسا وعشرين", 33: "ثلاثا وثلاثين", 100: "مئة"}


def times_spoken(count: int) -> str:
    if count == 1:
        return "مرة واحدة"
    if count == 2:
        return "مرتين"
    if count in UNITS:
        return f"{UNITS[count]} مرات"
    return f"{TENS.get(count, count)} مرة"


def spoken_text(text: str) -> str:
    """Strip things that should not be read aloud: verse markers and references."""
    text = re.sub(r"\[[^\]]*\]", "", text)        # [البقرة: 255]
    text = text.replace("۝", "،")
    text = re.sub(r"\s*\n\s*", "، ", text)
    return re.sub(r"[،\s]+$", "", text).strip()


def run(cmd: list) -> None:
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)


def duration(path: Path) -> float:
    out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration",
                          "-of", "csv=p=0", str(path)], check=True,
                         capture_output=True, text=True).stdout
    return float(out.strip())


class Builder:
    def __init__(self, voice: str, rate: str, work: Path):
        self.voice, self.rate, self.work = voice, rate, work
        self.cache = {}

    async def _edge(self, text: str, mp3: Path) -> None:
        import edge_tts  # imported here so --help works without it
        for attempt in range(4):
            try:
                await edge_tts.Communicate(text, self.voice, rate=self.rate).save(str(mp3))
                return
            except Exception as err:  # network hiccups
                if attempt == 3:
                    raise
                print(f"  retrying TTS ({err})", file=sys.stderr)
                await asyncio.sleep(2 * (attempt + 1))

    def speech(self, text: str) -> Path:
        """Speak `text` once and return a WAV clip (cached per unique text)."""
        if text in self.cache:
            return self.cache[text]
        key = hashlib.sha1(f"{self.voice}|{self.rate}|{text}".encode()).hexdigest()[:16]
        mp3, wav = self.work / f"{key}.mp3", self.work / f"{key}.wav"
        asyncio.run(self._edge(text, mp3))
        run(["ffmpeg", "-y", "-i", str(mp3), "-ac", "1", "-ar", str(RATE), str(wav)])
        self.cache[text] = wav
        return wav

    def silence(self, seconds: float) -> Path:
        wav = self.work / f"silence-{seconds:.2f}.wav"
        if not wav.exists():
            run(["ffmpeg", "-y", "-f", "lavfi", "-i", f"anullsrc=r={RATE}:cl=mono",
                 "-t", f"{seconds}", str(wav)])
        return wav


def build_session(session: str, items: list, b: Builder, out_dir: Path,
                  max_repeat: int) -> Path:
    info = SESSIONS[session]
    picked = [it for it in items if it.get("only") in (None, session)]
    clips, chapters, t = [], [], 0.0

    def add(path: Path) -> None:
        nonlocal t
        clips.append(path)
        t += duration(path)

    intro = f"{info['title']}. بسم الله، والحمد لله، والصلاة والسلام على رسول الله"
    chapters.append((0.0, info["title"]))
    add(b.speech(intro))
    add(b.silence(PAUSE_ITEM))

    for i, it in enumerate(picked):
        text = spoken_text(it.get("text") or it[session])
        count = it["count"]
        repeats = min(count, max_repeat) if max_repeat else count
        name = it.get("title") or text.split("،")[0][:40]
        chapters.append((t, f"{i + 1}. {name} ({count}×)"))
        print(f"  {i + 1:2}/{len(picked)} {name} ×{repeats}")

        announce = f"الذكر {ORDINALS[i] if i < len(ORDINALS) else i + 1}"
        if it.get("title"):
            announce += f"، {it['title']}"
        announce += f"، {times_spoken(count)}"
        add(b.speech(announce))
        add(b.silence(PAUSE_ANNOUNCE))
        clip = b.speech(text)
        for r in range(repeats):
            add(clip)
            add(b.silence(PAUSE_REPEAT if r < repeats - 1 else PAUSE_ITEM))

    chapters.append((t, "الخاتمة"))
    add(b.speech("تقبل الله منا ومنكم"))
    add(b.silence(1.0))

    concat = b.work / f"{session}.txt"
    concat.write_text("".join(f"file '{p}'\n" for p in clips), encoding="utf-8")
    meta = b.work / f"{session}.ffmeta"
    lines = [";FFMETADATA1", f"title={info['title']}", "artist=حصن المسلم",
             "album=أذكار الصباح والمساء", "genre=Audiobook", ""]
    for n, (start, title) in enumerate(chapters):
        end = chapters[n + 1][0] if n + 1 < len(chapters) else t
        lines += ["[CHAPTER]", "TIMEBASE=1/1000", f"START={int(start * 1000)}",
                  f"END={int(end * 1000)}", f"title={title}", ""]
    meta.write_text("\n".join(lines), encoding="utf-8")

    out = out_dir / info["file"]
    run(["ffmpeg", "-y", "-f", "concat", "-safe", "0", "-i", str(concat),
         "-i", str(meta), "-map_metadata", "1", "-map_chapters", "1",
         "-ac", "1", "-c:a", "libmp3lame", "-b:a", "64k", "-id3v2_version", "3", str(out)])
    print(f"  -> {out} ({t / 60:.1f} min, {out.stat().st_size / 1e6:.1f} MB)")
    return out


def send_telegram(path: Path, title: str) -> None:
    token, chat = os.environ.get("TELEGRAM_BOT_TOKEN"), os.environ.get("TELEGRAM_CHAT")
    if not token or not chat:
        raise SystemExit("Set TELEGRAM_BOT_TOKEN and TELEGRAM_CHAT to post to Telegram.")
    boundary = uuid.uuid4().hex
    fields = {"chat_id": chat, "title": title, "performer": "حصن المسلم",
              "caption": f"🎧 {title}"}
    body = b"".join(
        f"--{boundary}\r\nContent-Disposition: form-data; name=\"{k}\"\r\n\r\n{v}\r\n".encode()
        for k, v in fields.items())
    body += (f"--{boundary}\r\nContent-Disposition: form-data; name=\"audio\"; "
             f"filename=\"{path.name}\"\r\nContent-Type: audio/mpeg\r\n\r\n").encode()
    body += path.read_bytes() + f"\r\n--{boundary}--\r\n".encode()
    req = urllib.request.Request(f"https://api.telegram.org/bot{token}/sendAudio", data=body,
                                 headers={"Content-Type": f"multipart/form-data; boundary={boundary}"})
    try:
        with urllib.request.urlopen(req, timeout=300) as resp:
            json.load(resp)
    except urllib.error.HTTPError as err:
        raise SystemExit(f"Telegram error {err.code}: {err.read().decode('utf-8', 'replace')}")
    print(f"  posted {path.name} to Telegram")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--session", choices=["sabah", "masa", "both"], default="both")
    parser.add_argument("--voice", default="ar-SA-HamedNeural",
                        help="edge-tts voice, e.g. ar-SA-HamedNeural, ar-SA-ZariyahNeural, "
                             "ar-EG-ShakirNeural")
    parser.add_argument("--rate", default="-10%", help="speaking speed, e.g. -10%% or +0%%")
    parser.add_argument("--max-repeat", type=int, default=0,
                        help="cap repetitions per dhikr (0 = full count)")
    parser.add_argument("--out", default=str(HERE / "audiobook"))
    parser.add_argument("--telegram", action="store_true", help="post the MP3s to Telegram")
    args = parser.parse_args()

    if not shutil.which("ffmpeg"):
        print("ffmpeg is required.", file=sys.stderr)
        return 1
    items = json.loads((HERE / "azkar.json").read_text(encoding="utf-8"))["items"]
    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    sessions = ["sabah", "masa"] if args.session == "both" else [args.session]

    with tempfile.TemporaryDirectory() as tmp:
        b = Builder(args.voice, args.rate, Path(tmp))
        for s in sessions:
            print(SESSIONS[s]["title"])
            out = build_session(s, items, b, out_dir, args.max_repeat)
            if args.telegram:
                send_telegram(out, SESSIONS[s]["title"])
    return 0


if __name__ == "__main__":
    sys.exit(main())
