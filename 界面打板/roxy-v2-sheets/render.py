"""PhoneBrowser V4 抽屉式搜索弹窗系统打板渲染脚本"""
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
PROFILE = tempfile.mkdtemp(prefix="pb-sheets-")

BOARDS = [
    ("4", "4-抽屉式搜索弹窗-时区与语言.png", 1764, 1112),
    ("5", "5-抽屉式弹窗-国家分组与通用选项.png", 1764, 1112),
    ("6", "6-抽屉弹窗动效分镜与新旧对照.png", 1764, 1056),
]

SCALE = 1.5  # Crisp retina PNG

def render_board(board_id: str, filename: str, w: int, h: int):
    url = (HERE / "proof.html").as_uri() + f"?board={board_id}"
    raw_path = OUT / filename
    cmd = [
        CHROME,
        "--headless=new",
        "--disable-gpu",
        "--hide-scrollbars",
        f"--force-device-scale-factor={SCALE}",
        f"--user-data-dir={PROFILE}",
        f"--window-size={w},{h}",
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
        for bid, fname, w, h in BOARDS:
            render_board(bid, fname, w, h)
    finally:
        shutil.rmtree(PROFILE, ignore_errors=True)
