"""PhoneBrowser 去运行期换 IP + 浏览器内多开容器切换与防关联 打板渲染脚本 (HTML -> Chrome headless -> PNG)"""
import pathlib
import shutil
import subprocess
import tempfile
from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE / "out"
OUT.mkdir(exist_ok=True)
CHROME = r"C:\Program Files\Google\Chrome\Application\chrome.exe"
PROFILE = tempfile.mkdtemp(prefix="pb-multicontainer-proof-")

# (board_id, filename, logical_w, logical_h, scale)
BOARDS = [
    ("0", "0-总览展板-五屏全景.png", 1356, 1980, 1.5),
    ("1", "1-画面1-底栏升级与精简环境盾-新旧对照.png", 1356, 1146, 1.5),
    ("2", "2-画面2-多开容器切换抽屉.png", 462, 926, 2.0),
    ("3", "3-画面3-热接力切号过渡页.png", 462, 926, 2.0),
    ("4", "4-画面4-同IP强阻断底部抽屉.png", 462, 926, 2.0),
    ("5", "5-画面5-首页三态卡片与关闭态换IP.png", 888, 1006, 2.0),
    ("6", "6-动效分镜-热接力切号三步流转.png", 1356, 1146, 1.5),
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
