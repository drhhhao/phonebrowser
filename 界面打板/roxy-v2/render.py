"""PhoneBrowser V4 界面改版打板渲染脚本 (HTML -> Chrome headless -> PNG)"""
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
PROFILE = tempfile.mkdtemp(prefix="pb-proof-")

BOARDS = [
    ("1", "1-首页卡组交互与精简监控.png"),
    ("2", "2-创建窗口-基础机型代理.png"),
    ("3", "3-创建窗口-账号指纹偏好.png"),
]

# Logical dimensions: width 1764px, height 1096px (board auto-fits around ~1078px; we'll check exact fit)
W, H = 1764, 1112
SCALE = 1.5  # 2646 x 1626 crisp retina PNG

def render_board(board_id: str, filename: str):
    url = (HERE / "proof.html").as_uri() + f"?board={board_id}"
    raw_path = OUT / filename
    cmd = [
        CHROME,
        "--headless=new",
        "--disable-gpu",
        "--hide-scrollbars",
        f"--force-device-scale-factor={SCALE}",
        f"--user-data-dir={PROFILE}",
        f"--window-size={W},{H}",
        "--virtual-time-budget=1200",
        f"--screenshot={raw_path}",
        url,
    ]
    subprocess.run(cmd, check=True, capture_output=True)
    im = Image.open(raw_path).convert("RGB")
    dest_local = HERE / filename
    im.save(dest_local, optimize=True)
    if ARTIFACT_DIR.exists():
        shutil.copy2(dest_local, ARTIFACT_DIR / filename)
    print(f"Rendered {filename}: {im.size[0]}x{im.size[1]} ({dest_local.stat().st_size // 1024} KB)")

if __name__ == "__main__":
    try:
        for bid, fname in BOARDS:
            render_board(bid, fname)
    finally:
        shutil.rmtree(PROFILE, ignore_errors=True)
