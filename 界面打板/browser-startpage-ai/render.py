"""PhoneBrowser 起始页 · 搜索浮层 · 多标签与书签抽屉 打板渲染脚本 (HTML -> Chrome headless -> PNG)"""
import pathlib
import shutil
import subprocess
import tempfile
from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE / "out"
OUT.mkdir(exist_ok=True)
CHROME = r"C:\Program Files\Google\Chrome\Application\chrome.exe"
PROFILE = tempfile.mkdtemp(prefix="pb-startpage-proof-")

BOARDS = [
    ("1", "1-起始页与下拉搜索联想浮层.png"),
    ("2", "2-多标签网格-书签抽屉与图标规范.png"),
]

W, H = 1764, 1136
SCALE = 1.5  # 2646 x 1704 crisp retina PNG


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
    print(f"Rendered {filename}: {im.size[0]}x{im.size[1]} ({dest_local.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    try:
        for bid, fname in BOARDS:
            render_board(bid, fname)
    finally:
        shutil.rmtree(PROFILE, ignore_errors=True)
