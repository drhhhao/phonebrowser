"""PhoneBrowser V4 已有代理抽屉与卡片重排打板渲染"""
import pathlib
import shutil
import subprocess
import tempfile
from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE / "out"
OUT.mkdir(exist_ok=True)
ARTIFACT_DIR = pathlib.Path(r"C:\Users\Administrator\.gemini\antigravity\brain\e751c119-4c8e-4e16-b87f-69f7c04d4e73")
CHROME = r"C:\Program Files\Google\Chrome\Application\chrome.exe"
PROFILE = tempfile.mkdtemp(prefix="pb-proxy-sheet-")

FNAME = "7-已有代理抽屉与卡片重排.png"
W, H = 1346, 1112
SCALE = 1.5

try:
    url = (HERE / "proof.html").as_uri()
    raw = OUT / FNAME
    subprocess.run([
        CHROME,
        "--headless=new",
        "--disable-gpu",
        "--hide-scrollbars",
        f"--force-device-scale-factor={SCALE}",
        f"--user-data-dir={PROFILE}",
        f"--window-size={W},{H}",
        "--virtual-time-budget=1200",
        f"--screenshot={raw}",
        url,
    ], check=True, capture_output=True)
    im = Image.open(raw).convert("RGB")
    dest_local = HERE / FNAME
    im.save(dest_local, optimize=True)
    if ARTIFACT_DIR.exists():
        shutil.copy2(dest_local, ARTIFACT_DIR / FNAME)
    print(f"Rendered {FNAME}: {im.size[0]}x{im.size[1]} ({dest_local.stat().st_size // 1024} KB)")
finally:
    shutil.rmtree(PROFILE, ignore_errors=True)
