import json
import os
import random
import subprocess
from datetime import datetime, timezone
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "output"
WORK = OUT / "work"
W, H, FPS, SCENE_SECONDS = 1080, 1920, 25, 9
OUT.mkdir(exist_ok=True)
WORK.mkdir(exist_ok=True)

def run(args):
    subprocess.run(args, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)

def font(size, bold=False):
    path = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
    return ImageFont.truetype(path, size)

def wrap(draw, text, fnt, max_width):
    words, lines, current = text.split(), [], ""
    for word in words:
        trial = (current + " " + word).strip()
        if draw.textbbox((0, 0), trial, font=fnt)[2] <= max_width:
            current = trial
        else:
            if current: lines.append(current)
            current = word
    if current: lines.append(current)
    return lines

def make_scene(index, heading, body, category, date_seed):
    random.seed(date_seed * 31 + index)
    img = Image.new("RGB", (W, H), (8, 13, 34))
    px = img.load()
    c1 = (10 + index * 5, 20 + index * 7, 58 + index * 9)
    c2 = (40 + index * 8, 12 + index * 4, 72 + index * 5)
    for y in range(H):
        t = y / H
        col = tuple(int(c1[k] * (1-t) + c2[k] * t) for k in range(3))
        for x in range(W):
            px[x, y] = col
    d = ImageDraw.Draw(img, "RGBA")
    for _ in range(38):
        x, y, r = random.randint(0,W), random.randint(0,H), random.randint(3,12)
        d.ellipse((x-r,y-r,x+r,y+r), fill=(120,180,255,random.randint(15,65)))
    d.rounded_rectangle((66, 100, W-66, 178), radius=34, fill=(255,255,255,22), outline=(255,255,255,55), width=2)
    d.text((98, 118), category.upper(), font=font( thirty:=30, True), fill=(160,220,255,255))
    d.text((70, 285), f"EPISODE {index+1:02d}", font=font(30, True), fill=(255,190,100,255))
    title_font = font(68, True)
    lines = wrap(d, heading, title_font, W-150)
    y = 420
    for line in lines[:4]:
        d.text((72,y), line, font=title_font, fill=(255,255,255,255), stroke_width=2, stroke_fill=(0,0,0,90))
        y += 88
    d.rounded_rectangle((68, 900, W-68, 1510), radius=44, fill=(0,0,0,70), outline=(255,255,255,50), width=2)
    body_font = font(48, False)
    lines = wrap(d, body, body_font, W-180)
    y = 1000
    for line in lines[:8]:
        d.text((112,y), line, font=body_font, fill=(239,245,255,255))
        y += 66
    d.text((72, 1715), "CERITA • FAKTA • TEKNOLOGI", font=font(27, True), fill=(180,205,235,230))
    d.text((72, 1780), "AI CONTENT FACTORY", font=font(25, True), fill=(130,170,220,220))
    path = WORK / f"scene_{index}.png"
    img.save(path, optimize=True)
    return path

def main():
    now = datetime.now(timezone.utc)
    day = int(now.strftime("%j"))
    year = now.year
    topics = json.loads((ROOT / "content_factory/topics.json").read_text(encoding="utf-8"))
    topic = topics[(day - 1) % len(topics)]
    scenes = [topic["hook"]] + topic["scenes"][1:]
    if len(scenes) != 5: raise ValueError("Topik harus memiliki 5 scene")
    audio_parts, video_parts = [], []
    for i, text in enumerate(scenes):
        wav = WORK / f"voice_{i}.wav"
        voice = os.environ.get("TTS_VOICE", "id")
        result = subprocess.run(["espeak-ng", "-v", voice, "-s", "150", "-p", "48", "-w", str(wav), text], stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
        if result.returncode != 0:
            subprocess.run(["espeak-ng", "-v", "en", "-s", "145", "-w", str(wav), text], check=True)
        audio_parts.append(wav)
        png = make_scene(i, topic["title"] if i == 0 else f"Bagian {i+1}", text, topic["category"], day)
        mp4 = WORK / f"part_{i}.mp4"
        run(["ffmpeg","-y","-loop","1","-i",str(png),"-i",str(wav),
             "-vf",f"zoompan=z='min(zoom+0.00045,1.07)':d={SCENE_SECONDS*FPS}:s={W}x{H}:fps={FPS},format=yuv420p",
             "-af","apad","-t",str(SCENE_SECONDS),"-r",str(FPS),"-c:v","libx264","-preset","ultrafast",
             "-crf","24","-c:a","aac","-b:a","96k","-shortest",str(mp4)])
        video_parts.append(mp4)
    concat = WORK / "concat.txt"
    concat.write_text("".join(f"file '{p.as_posix()}'\n" for p in video_parts), encoding="utf-8")
    final = OUT / "daily-video.mp4"
    run(["ffmpeg","-y","-f","concat","-safe","0","-i",str(concat),"-c","copy","-movflags","+faststart",str(final)])
    caption = f"{topic['title']}\nKategori: {topic['category']}\nDurasi target: 45 detik | Format: 9:16\n\n#fakta #cerita #teknologi #edukasi #kontenharian"
    (OUT / "caption.txt").write_text(caption, encoding="utf-8")
    (OUT / "info.txt").write_text(f"Tanggal UTC: {now.date()}\nJudul: {topic['title']}\nKategori: {topic['category']}\nDurasi target: 45 detik\n", encoding="utf-8")
    probe = subprocess.run(["ffprobe","-v","error","-show_entries","format=duration","-of","default=noprint_wrappers=1:nokey=1",str(final)],capture_output=True,text=True,check=True)
    duration = float(probe.stdout.strip())
    if not 40 <= duration <= 50: raise RuntimeError(f"Durasi video di luar target: {duration:.1f}s")
    print(f"VIDEO_READY={final} DURATION={duration:.1f}s TITLE={topic['title']}")

if __name__ == "__main__":
    main()
