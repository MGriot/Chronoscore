"""Copy the offscreen renders (build/render-smoke, from RenderSmokeTest) into docs/images.

Dialog renders are cropped to the dialog itself; everything is downscaled for the repo. The store
screenshots (fastlane, phoneScreenshots/1.png and on) are picked from the same images.
Run after `./gradlew :composeApp:desktopTest`:  python tools/make_doc_images.py [captures_dir]

The Italian docs use docs/images/it, without store screenshots. Render the screens in Italian first
(_JAVA_OPTIONS wins over the English the Gradle tests ask for), then pass --lang it:
    _JAVA_OPTIONS="-Duser.language=it -Duser.country=IT" \\
        ./gradlew :composeApp:desktopTest --tests "*RenderSmokeTest*"
    python tools/make_doc_images.py --lang it [captures_dir]
Run the tests once more without it afterwards, so the renders are English again.

captures_dir holds pictures the renders can't make, copied in when given:
- android-*.png: screenshots from a real Android device;
- guest-*.png: the party table's guest page (party.html) in a phone-sized browser, 390 px wide
  at 2x, for example `msedge --headless=new --window-size=390,844 --force-device-scale-factor=2
  --screenshot=guest-seat.png <the host's address>`.
"""
import argparse
from pathlib import Path

from PIL import Image, ImageChops

ROOT = Path(__file__).resolve().parent.parent
RENDERS = ROOT / "composeApp/build/render-smoke"
OUT = ROOT / "docs/images"
STORE = ROOT / "fastlane/metadata/android/en-US/images/phoneScreenshots"

TABLES = {
    "kit_desktop_colored": "desktop-colored",
    "kit_desktop_neutral": "desktop-neutral",
    "kit_table_neutral": "phone-neutral",
    "kit_table_colored": "phone-colored",
    "phone_8": "phone-8-players",
    "feature_board_game_timer_phone": "phone-timer",
    "feature_darts_501_phone": "phone-darts",
    "feature_darts_cricket_phone": "phone-cricket",
    "feature_teams_phone": "phone-teams",
    "feature_winner_phone": "phone-winner",
    "feature_commander_phone": "phone-commander",
    "feature_sheet_phone": "phone-sheet",
    "feature_chess_clock_phone": "phone-chess-clock",
    "feature_commander_desktop": "desktop-commander",
    "feature_sheet_desktop": "desktop-sheet",
}
DIALOGS = [
    "start", "new_game", "new_game_players", "keypad", "utilities", "log", "recap", "menu", "appearance", "edit_all",
    "counters_all", "library", "editor", "hand_scopa", "options", "stats", "commander",
]
# Renders with a language suffix, whatever language the rest is in.
NAMED_DIALOGS = {
    "dialog_invite": "dialog-invite",
    "dialog_invite_bluetooth": "dialog-invite-bluetooth",
}
# Store screenshots, in order.
STORE_SHOTS = [
    "phone-neutral", "phone-darts", "phone-sheet", "phone-timer", "phone-commander", "dialog-start",
    "dialog-invite", "guest-seat",
]


def save(img: Image.Image, out: Path, name: str, max_width: int):
    if img.width > max_width:
        img = img.resize((max_width, round(img.height * max_width / img.width)), Image.LANCZOS)
    img.convert("RGB").save(out / f"{name}.png", optimize=True)


def crop_to_content(img: Image.Image) -> Image.Image:
    """Trim the flat scrim around a dialog render."""
    rgb = img.convert("RGB")
    bg = Image.new("RGB", rgb.size, rgb.getpixel((0, 0)))
    box = ImageChops.difference(rgb, bg).getbbox()
    return rgb.crop(box) if box else rgb


def store_shot(img: Image.Image) -> Image.Image:
    """Stores refuse screenshots more than twice as tall as wide: widen those with the background."""
    rgb = img.convert("RGB")
    if rgb.height <= 2 * rgb.width:
        return rgb
    wide = Image.new("RGB", ((rgb.height + 1) // 2, rgb.height), rgb.getpixel((0, 0)))
    wide.paste(rgb, ((wide.width - rgb.width) // 2, 0))
    return wide


def main():
    parser = argparse.ArgumentParser(description="Make the documentation images from the test renders.")
    parser.add_argument("captures_dir", nargs="?", type=Path)
    parser.add_argument("--lang", choices=["en", "it"], default="en", help="language the renders are in")
    args = parser.parse_args()
    out = OUT if args.lang == "en" else OUT / args.lang

    out.mkdir(parents=True, exist_ok=True)
    for src, name in TABLES.items():
        save(Image.open(RENDERS / f"{src}.png"), out, name, 960)
    for d in DIALOGS:
        save(crop_to_content(Image.open(RENDERS / f"dialog_{d}.png")), out, f"dialog-{d.replace('_', '-')}", 480)
    for src, name in NAMED_DIALOGS.items():
        save(crop_to_content(Image.open(RENDERS / f"{src}_{args.lang}.png")), out, name, 480)
    if args.captures_dir:
        for shot in sorted(args.captures_dir.glob("android-*.png")):
            save(Image.open(shot), out, shot.stem, 540)
        for shot in sorted(args.captures_dir.glob("guest-*.png")):
            save(Image.open(shot), out, shot.stem, 420)
    if args.lang == "en":
        STORE.mkdir(parents=True, exist_ok=True)
        for i, name in enumerate(STORE_SHOTS, start=1):
            if (OUT / f"{name}.png").exists():
                store_shot(Image.open(OUT / f"{name}.png")).save(STORE / f"{i}.png", optimize=True)
    print("\n".join(sorted(p.name for p in out.glob("*.png"))))


if __name__ == "__main__":
    main()
