"""
Publish PixelMusic APKs to a Telegram channel using Pyrogram (MTProto).

Why Pyrogram instead of the Bot HTTP API?
  - Bot HTTP API (sendDocument via curl): hard 50 MB limit per file.
  - Pyrogram via MTProto + api_id/api_hash: up to 2 GB per file.

Required env vars:
  TELEGRAM_API_ID       - from my.telegram.org (integer)
  TELEGRAM_API_HASH     - from my.telegram.org (string)
  TELEGRAM_BOT_TOKEN    - BotFather token
  TELEGRAM_CHAT_ID      - e.g. "@PixelMusicApp"
  TELEGRAM_THREAD_ID    - (optional) message thread id for topics
  VERSION_NAME          - app version string
  COMMIT_SHA            - full commit SHA
  IS_RELEASE            - "true" when announcing a release (optional)
  IS_PRERELEASE         - "true" when the release is a prerelease (optional)
"""

import asyncio
import datetime
import html
import json
import os
import subprocess
import sys
import urllib.error
import urllib.request

from pyrogram import Client
from pyrogram.enums import ParseMode


def bot_api_call(bot_token: str, method: str, payload: dict) -> dict:
    url = f"https://api.telegram.org/bot{bot_token}/{method}"
    req = urllib.request.Request(
        url,
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        data = json.loads(resp.read().decode("utf-8"))
    if not data.get("ok"):
        raise RuntimeError(f"Telegram {method} failed: {data}")
    return data["result"]


def resolve_bot_file_id(bot_token: str, chat_id: int | str, message_id: int) -> dict:
    """Forwards a Pyrofork-uploaded document once inside the same chat to get a genuine
    Bot API file_id (works for files up to 2 GB), then deletes the temp forwarded copy.
    """
    fwd = bot_api_call(
        bot_token,
        "forwardMessage",
        {
            "chat_id": chat_id,
            "from_chat_id": chat_id,
            "message_id": message_id,
            "disable_notification": True,
        },
    )
    temp_msg_id = fwd["message_id"]
    doc = fwd.get("document") or {}
    try:
        bot_api_call(bot_token, "deleteMessage", {"chat_id": chat_id, "message_id": temp_msg_id})
    except Exception as exc:
        print(f"  Warning: could not delete temp forwarded message {temp_msg_id}: {exc}", flush=True)
    if not doc.get("file_id"):
        raise RuntimeError(f"forwardMessage did not return document.file_id for message {message_id}")
    return doc


def notify_bot_webhook(worker_url: str, secret: str, payload: dict) -> dict:
    endpoint = f"{worker_url.rstrip('/')}/webhook/release"
    req = urllib.request.Request(
        endpoint,
        data=json.dumps(payload).encode("utf-8"),
        headers={
            "Content-Type": "application/json",
            "X-Webhook-Secret": secret,
            "User-Agent": "PixelMusic-Android-Release-CI/1.0",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=60) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        detail = exc.read().decode("utf-8", errors="replace")[:300]
        raise RuntimeError(f"Bot webhook HTTP {exc.code}: {detail}") from exc


def detect_android_variant(file_name: str) -> str:
    lower = file_name.lower()
    if "arm64-v8a" in lower or "arm64" in lower:
        return "arm64-v8a"
    if "vivo" in lower:
        return "vivo"
    if "universal" in lower:
        return "universal"
    if "armeabi-v7a" in lower or "armeabi" in lower or "armv7" in lower:
        return "armeabi-v7a"
    if "x86_64" in lower or "x86-64" in lower:
        return "x86_64"
    return "apk"


def format_changelog_line(line):
    line_clean = line.strip()
    if not line_clean:
        return ""
    
    # If the line already starts with a bullet point/emoji/dash, keep it
    if line_clean.startswith(('•', '-', '*')):
        return line_clean
        
    lower_line = line_clean.lower()
    
    # Choose emoji based on keywords
    if any(k in lower_line for k in ['perf', 'speed', 'fast', 'optimis', 'optimiz', 'instant', 'lag-free']):
        emoji = "⚡"
    elif any(k in lower_line for k in ['search', 'find', 'query']):
        emoji = "🔍"
    elif any(k in lower_line for k in ['shuffle', 'play', 'mix']):
        emoji = "🔀"
    elif any(k in lower_line for k in ['db', 'database', 'migration', 'schema', 'sqlite', 'room']):
        emoji = "💾"
    elif any(k in lower_line for k in ['backup', 'restore', 'zip', 'export', 'import']):
        emoji = "📦"
    elif any(k in lower_line for k in ['gradle', 'build', 'ci', 'workflow', 'jitpack', 'depend', 'version']):
        emoji = "🔧"
    elif any(k in lower_line for k in ['fix', 'bug', 'crash', 'error', 'resolve', 'issue']):
        emoji = "🐛"
    elif any(k in lower_line for k in ['feat', 'add', 'new', 'introduce', 'implement']):
        emoji = "✨"
    elif any(k in lower_line for k in ['ui', 'ux', 'layout', 'design', 'theme', 'color', 'screen', 'font', 'card']):
        emoji = "🎨"
    else:
        emoji = "✨" # Default emoji
        
    if ":" in line_clean:
        parts = line_clean.split(":", 1)
        prefix = parts[0].strip()
        suffix = parts[1].strip()
        if suffix:
            suffix = suffix[0].upper() + suffix[1:]
        return f"• {emoji} <b>{prefix}:</b> {suffix}"
    else:
        if line_clean:
            line_clean = line_clean[0].upper() + line_clean[1:]
        return f"• {emoji} {line_clean}"



def get_commit_info():
    try:
        author = subprocess.check_output(
            ["git", "log", "-1", "--pretty=format:%an"]
        ).decode("utf-8").strip()
        message = subprocess.check_output(
            ["git", "log", "-1", "--pretty=format:%B"]
        ).decode("utf-8").strip()
        message = "\n".join(line for line in message.split("\n") if line.strip())
    except Exception:
        author = "Unknown"
        message = "New release build"
    return html.escape(author), html.escape(message)


async def publish():
    api_id     = int(os.environ["TELEGRAM_API_ID"])
    api_hash   = os.environ["TELEGRAM_API_HASH"]
    bot_token  = os.environ["TELEGRAM_BOT_TOKEN"]
    chat_id    = os.environ["TELEGRAM_CHAT_ID"]
    thread_id  = os.environ.get("TELEGRAM_THREAD_ID", "").strip()
    version    = os.environ["VERSION_NAME"]
    commit_sha = os.environ["COMMIT_SHA"]
    is_release = os.environ.get("IS_RELEASE", "false").strip().lower() == "true"
    is_prerelease = os.environ.get("IS_PRERELEASE", "false").strip().lower() == "true"

    commit_author, commit_message = get_commit_info()

    apks = [
        ("app/build/outputs/apk/release/app-arm64-v8a-release.apk",   "app-mobile-arm64-release.apk",    f"📱 <b>ARM64-v8a — v{version}</b>"),
        ("app/build/outputs/apk/release/app-vivo-release.apk",        "app-vivo-release.apk",            f"🔥 <b>Vivo / Oppo / iQOO — v{version}</b>"),
        ("app/build/outputs/apk/release/app-universal-release.apk",   "app-mobile-universal-release.apk",f"📱 <b>Universal — v{version}</b>"),
        ("app/build/outputs/apk/release/app-armeabi-v7a-release.apk", "app-mobile-armeabi-release.apk",  f"📱 <b>ARMeabi-v7a — v{version}</b>"),
        ("app/build/outputs/apk/release/app-x86_64-release.apk",      "app-mobile-x86_64-release.apk",   f"💻 <b>x86_64 — v{version}</b>"),
    ]

    # Filter to files that actually exist
    existing_apks = []
    for apk_path, display_name, caption in apks:
        if os.path.exists(apk_path):
            size_mb = os.path.getsize(apk_path) / (1024 * 1024)
            print(f"  Found: {apk_path} ({size_mb:.1f} MB)", flush=True)
            existing_apks.append((apk_path, display_name, caption))
        else:
            print(f"  Skipped (not found): {apk_path}", flush=True)

    if not existing_apks:
        print("ERROR: No APK files found to publish!", flush=True)
        sys.exit(1)

    apks = existing_apks

    try:
        reply_to = int(thread_id) if thread_id else None
    except (ValueError, TypeError):
        reply_to = None

    async with Client(
        name="pixelmusic_publisher",
        api_id=api_id,
        api_hash=api_hash,
        bot_token=bot_token,
        in_memory=True,
        workers=8,
        max_concurrent_transmissions=4,
        sleep_threshold=60,
    ) as app:
        # Get changelog from environment, fallback to commit message if empty
        changelog = os.environ.get("CHANGELOG", "").strip()
        if not changelog:
            changelog = f"<blockquote>{commit_message}</blockquote>"

        if is_release:
            worker_url = os.environ.get(
                "BOT_WORKER_URL",
                "https://pixelmusic-telegram-bot.rajatsolanki1210.workers.dev",
            ).strip()
            webhook_secret = os.environ.get("RELEASE_WEBHOOK_SECRET", "").strip()
            admin_ids_raw = os.environ.get("TELEGRAM_ADMIN_IDS", "").strip()
            admin_ids = [int(x.strip()) for x in admin_ids_raw.split(",") if x.strip().isdigit()]
            if not admin_ids:
                print("ERROR: TELEGRAM_ADMIN_IDS is empty; cannot DM release APKs to admins.", flush=True)
                sys.exit(1)

            changelog_md = os.environ.get("CHANGELOG_MD", "").strip()
            if not changelog_md:
                clean_html = changelog.replace("<br>", "\n").replace("<br/>", "\n").replace("<br />", "\n")
                clean_html = clean_html.replace("<blockquote>", "").replace("</blockquote>", "")
                changelog_md = "\n".join(f"- {ln.strip()}" for ln in clean_html.splitlines() if ln.strip())

            channel = "test" if is_prerelease else "stable"
            tag = f"v{version}" if not version.lower().startswith("v") else version
            cached_builds = []

            # Pick the first reachable admin DM (falls back cleanly if an admin hasn't /started the bot)
            primary_admin_id = None
            for aid in admin_ids:
                try:
                    bot_api_call(
                        bot_token,
                        "sendMessage",
                        {
                            "chat_id": aid,
                            "text": f"📦 <b>PixelMusic {html.escape(tag)} ({channel})</b>\nUploading {len(apks)} APK(s)...",
                            "parse_mode": "HTML",
                            "disable_notification": True,
                        },
                    )
                    if primary_admin_id is None:
                        primary_admin_id = aid
                except Exception as exc:
                    print(f"  Warning: could not message admin {aid}: {exc}", flush=True)

            if primary_admin_id is None:
                print("ERROR: None of the configured TELEGRAM_ADMIN_IDS could be messaged by the bot.", flush=True)
                sys.exit(1)

            other_admins = [aid for aid in admin_ids if aid != primary_admin_id]
            print(
                f"Uploading {len(apks)} release APK(s) to primary admin DM {primary_admin_id} "
                f"(and copying by file_id to {other_admins})...",
                flush=True,
            )

            for apk_path, display_name, _cap in apks:
                size_bytes = os.path.getsize(apk_path)
                size_mb = size_bytes / (1024 * 1024)
                print(f"Uploading {display_name} ({size_mb:.1f} MB)...", flush=True)

                max_retries = 3
                sent_msg = None
                for attempt in range(1, max_retries + 1):
                    try:
                        sent_msg = await app.send_document(
                            chat_id=primary_admin_id,
                            document=apk_path,
                            file_name=display_name,
                            caption=None,
                            force_document=True,
                            disable_notification=True,
                        )
                        print(f"  OK — sent {display_name} to admin {primary_admin_id} (msg {sent_msg.id})", flush=True)
                        break
                    except Exception as e:
                        print(f"  [Attempt {attempt}/{max_retries}] Failed to upload {display_name}: {e}", flush=True)
                        if attempt == max_retries:
                            raise e
                        await asyncio.sleep(5 * attempt)

                doc = resolve_bot_file_id(bot_token, primary_admin_id, sent_msg.id)
                file_id = doc["file_id"]

                # Send instantly to the other admin DM(s) via Bot API file_id (zero re-upload!)
                for aid in other_admins:
                    try:
                        bot_api_call(
                            bot_token,
                            "sendDocument",
                            {"chat_id": aid, "document": file_id, "disable_notification": True},
                        )
                        print(f"  Copied {display_name} to admin {aid} via file_id", flush=True)
                    except Exception as exc:
                        print(f"  Warning: could not copy {display_name} to admin {aid}: {exc}", flush=True)

                variant = detect_android_variant(display_name)
                cached_builds.append(
                    {
                        "channel": channel,
                        "variant": variant,
                        "version": tag,
                        "fileId": file_id,
                        "fileName": display_name,
                        "fileSize": doc.get("file_size") or size_bytes,
                        "mimeType": doc.get("mime_type") or "application/vnd.android.package-archive",
                    }
                )
                print(f"  Indexed Bot API file_id for {channel}:{variant} ({tag})", flush=True)

            if not webhook_secret:
                print(
                    "::warning::RELEASE_WEBHOOK_SECRET is not set; APKs were sent to admin DMs "
                    "but @thePixelMusicBot was NOT notified to cache/announce them.",
                    flush=True,
                )
            else:
                payload = {
                    "channel": channel,
                    "repo": "ianshulyadav/PixelMusic",
                    "tag": tag,
                    "release": {
                        "tag_name": tag,
                        "name": f"PixelMusic {tag}",
                        "body": changelog_md,
                        "html_url": f"https://github.com/ianshulyadav/PixelMusic/releases/tag/{tag}",
                        "published_at": datetime.datetime.now(datetime.timezone.utc).isoformat().replace("+00:00", "Z"),
                        "prerelease": is_prerelease,
                    },
                    "cachedBuilds": cached_builds,
                    "skipBroadcast": False,
                }
                result = notify_bot_webhook(worker_url, webhook_secret, payload)
                print(f"Bot webhook response: {json.dumps(result)}", flush=True)

        else:
           
            devices = []
            abis = []
            if any("wear" in path for path, _, _ in apks):
                devices.append("wearos")
            if any("app" in path for path, _, _ in apks):
                devices.append("mobile")
            
            for path, _, _ in apks:
                if "arm64" in path:
                    abis.append("arm64")
                elif "armeabi" in path:
                    abis.append("armeabi")
                elif "x86_64" in path:
                    abis.append("x86_64")
                elif "universal" in path:
                    abis.append("universal")
                elif "wear" in path:
                    abis.append("wear")

            devices_str = ", ".join(devices)
            abis_str = ", ".join(abis)
            files_count = len(apks)

            text = (
                f"🎵 <b>PixelMusic Nightly Build</b> 🎵\n\n"
                f"Commit by: {commit_author}\n"
                f"Commit message:\n<blockquote>{commit_message}</blockquote>\n"
                f"Commit hash: #{commit_sha[:7]}\n"
                f"Device: {devices_str}\n"
                f"ABI: {abis_str}\n"
                f"Files: {files_count}\n"
                f"Version: Android >= 11\n\n"
                f"💡 <b>Which APK to install?</b>\n"
                f"<blockquote>• <b>arm64-v8a:</b> Modern phones (recommended)\n"
                f"• <b>vivo:</b> Vivo / Oppo / iQOO (OriginOS / ColorOS lockscreen card & battery whitelist)\n"
                f"• <b>universal:</b> Works on all phones (larger size)\n"
                f"• <b>armeabi-v7a:</b> Older / budget phones\n"
                f"• <b>x86_64:</b> Emulators & Chromebooks</blockquote>"
            )

            print("Sending nightly build text message...", flush=True)
            await app.send_message(
                chat_id=chat_id,
                text=text,
                parse_mode=ParseMode.HTML,
                reply_to_message_id=reply_to,
                disable_web_page_preview=True,
            )

            for apk_path, display_name, cap in apks:
                size_mb = os.path.getsize(apk_path) / (1024 * 1024)
                print(f"Uploading nightly build {display_name} ({size_mb:.1f} MB)...", flush=True)

                max_retries = 3
                for attempt in range(1, max_retries + 1):
                    try:
                        await app.send_document(
                            chat_id=chat_id,
                            document=apk_path,
                            file_name=display_name,
                            caption=None,
                            parse_mode=ParseMode.HTML,
                            reply_to_message_id=reply_to,
                            force_document=True,
                        )
                        print(f"  OK — sent {display_name}", flush=True)
                        break
                    except Exception as e:
                        print(f"  [Attempt {attempt}/{max_retries}] Failed to upload {display_name}: {e}", flush=True)
                        if attempt == max_retries:
                            raise e
                        await asyncio.sleep(5 * attempt)

    print("All APKs published successfully.", flush=True)


if __name__ == "__main__":
    asyncio.run(publish())
