"""Send the selected PixelMusic APK and its announcement as one Telegram post."""

import asyncio
import html
import os
from pathlib import Path

from pyrogram import Client
from pyrogram.enums import ParseMode
from pyrogram.types import InlineKeyboardButton, InlineKeyboardMarkup


def announcement(kind, version, commit, changelog, release_url):
    labels = {
        "stable": "PixelMusic release",
        "beta": "PixelMusic beta",
        "commit": "PixelMusic commit build",
        "nightly": "PixelMusic nightly",
    }
    title = f"{labels[kind]} v{version}"
    escaped_title = html.escape(title)
    if kind == "commit":
        return f"<b>{escaped_title}</b>\nCommit <code>{html.escape(commit[:7])}</code>"

    lines = changelog.strip().removeprefix("<blockquote>").removesuffix("</blockquote>")
    lines = [html.unescape(line.strip()) for line in lines.splitlines() if line.strip()]
    summary = []
    # Telegram document captions are limited to 1,024 characters after entity parsing.
    remaining = 950 - len(title.encode("utf-16-le")) // 2
    for line in lines:
        rendered = f"• {line}\n"
        length = len(rendered.encode("utf-16-le")) // 2
        if length > remaining:
            summary.append("See the GitHub release for the full changelog." if release_url else "…")
            break
        remaining -= length
        summary.append(rendered.rstrip())
    return f"<b>{escaped_title}</b>" + ("\n\n" + html.escape("\n".join(summary)) if summary else "")


async def publish():
    kind = os.environ["ANNOUNCEMENT_KIND"]
    apk = Path(os.environ["APK_PATH"])
    if not apk.is_file():
        raise FileNotFoundError(apk)

    release_url = os.environ.get("RELEASE_URL", "")
    if kind == "stable" and not release_url:
        raise ValueError("A published GitHub release is required for the stable announcement")
    thread = os.environ.get("TELEGRAM_THREAD_ID", "").strip()
    if kind == "beta" and not thread:
        raise ValueError("A Telegram topic is required for beta announcements")

    caption = announcement(
        kind, os.environ["VERSION_NAME"], os.environ["COMMIT_SHA"],
        os.environ.get("CHANGELOG", ""), release_url,
    )
    markup = InlineKeyboardMarkup([[InlineKeyboardButton("GitHub Release", url=release_url)]]) if release_url else None
    async with Client(
        "pixelmusic_publisher",
        api_id=int(os.environ["TELEGRAM_API_ID"]),
        api_hash=os.environ["TELEGRAM_API_HASH"],
        bot_token=os.environ["TELEGRAM_BOT_TOKEN"],
        in_memory=True,
        sleep_threshold=60,
    ) as app:
        message = await app.send_document(
            chat_id=os.environ["TELEGRAM_CHAT_ID"],
            document=str(apk),
            caption=caption,
            parse_mode=ParseMode.HTML,
            message_thread_id=int(thread) if thread else None,
            reply_markup=markup,
            force_document=True,
        )
        print(f"Posted {apk.name} to Telegram (message {message.id})")


if __name__ == "__main__":
    asyncio.run(publish())
