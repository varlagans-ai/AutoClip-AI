# AI Content Factory (MVP)

Automated daily 9:16 Indonesian short video generator. It currently uses a curated rotating topic library, local procedural visuals, FFmpeg motion, and espeak-ng speech. It does not call a paid AI API.

## Schedule
GitHub Actions runs daily at 08:00 WIB (01:00 UTC), and can also be started manually from the Actions tab.

## Telegram delivery
Create a Telegram bot with BotFather, send the bot a message, then add these repository Actions secrets:
- TELEGRAM_BOT_TOKEN
- TELEGRAM_CHAT_ID

Never commit bot tokens into the repository. If secrets are absent, the MP4 is still saved as a GitHub Actions artifact for 7 days.

## Current MVP limitations
- Topic selection rotates through the local curated topic library; it is not yet live AI research or autonomous fact verification.
- Voice uses espeak-ng Indonesian where available; voice quality is synthetic.
- Visuals are procedural motion graphics, not full text-to-video generation.
- The first version makes a 45-second video and checks its duration before upload.
- GitHub-hosted runners are scheduled jobs, not an always-on server. Scheduled runs can be delayed or skipped under platform load.
- No social-media auto-publishing is enabled.

## Run locally
Install Python 3.11, Pillow, FFmpeg, and espeak-ng, then run:
`python content_factory/video_factory.py`
