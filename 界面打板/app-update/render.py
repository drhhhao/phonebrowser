"""PhoneBrowser 应用自动检测更新与更新说明弹窗打板渲染脚本"""
import pathlib
import shutil
import subprocess
import tempfile
from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE / "out"
OUT.mkdir(exist_ok=True)
CHROME = r"C:\Program Files\Google\Chrome\Application\chrome.exe"
PROFILE = tempfile.mkdtemp(prefix="pb-update-proof-")

# (board_id, filename, logical_w, logical_h, scale)
BOARDS = [
    ("1", "1-应用更新总览-四态全景.png", 1764, 1108, 1.5),
    ("2", "2-双态对比-监控页与异常兜底.png", 1764, 1108, 1.5),
    ("frame-monitor", "3-独立帧-监控页-版本与更新双态.png", 880, 954, 2.0),
    ("frame-a", "4-独立帧-更新抽屉-态A发现新版本.png", 462, 954, 2.0),
    ("frame-b", "5-独立帧-更新抽屉-态B下载与校验中.png", 462, 954, 2.0),
    ("frame-c", "6-独立帧-更新抽屉-态C待安装与失败兜底.png", 880, 954, 2.0),
]


def render_board(board_id: str, filename: str, w: int, h: int, scale: float):
    url = (HERE / "proof.html").as_uri() + f"?board={board_id}"
    raw_path = OUT / filename
    cmd = [
        CHROME,
        "--headless=new",
        "--disable-gpu",
        "--hide-scrollbars",
        f"--force-device-scale-factor={scale}",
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
    print(f"Rendered {filename}: {im.size[0]}x{im.size[1]} ({dest_local.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    try:
        for bid, fname, w, h, scale in BOARDS:
            render_board(bid, fname, w, h, scale)
    finally:
        shutil.rmtree(PROFILE, ignore_errors=True)
