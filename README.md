# Onyx FTL

Unofficial modified fork of [Onyx](https://github.com/groversam1211-ux/Onyx), an offline, ad-free Android video player by Sameer (`groversam1211-ux`). Not affiliated with or endorsed by the upstream author.

Upstream source is kept as is. All changes are applied at build time by `patch.py`.

## Download

[Latest release](https://github.com/BlazeFTL/Onyx-FTL/releases/latest). Most phones need `arm64-v8a`.

This fork uses the same package ID as official Onyx but a different signing key. Back up your settings and uninstall official Onyx before installing.

## Changes from upstream

### Player
- Volume boost up to 400%, on by default, louder and with a limiter.
- Surround audio is downmixed to stereo when no HDMI output is connected.
- Leaving a landscape video is instant, with no white screen.
- **Tools > Hide Shortcuts** hides items from the quick shortcuts ribbon.

### Library
- Folder path shown below folder details, with an on/off setting.
- Choose which actions appear in a video's three-dot menu.
- Smaller LAST, NEW and PIN tags.
- Subtitle badge sits beside video details instead of on the thumbnail.

### Subtitles
- Better detection of sidecar and embedded subtitles.
- Correct file names for manually loaded subtitles.

### Updates and builds
- The in-app updater follows this fork's releases.
- Weekly upstream sync with automatic release.
- One APK per ABI, with optional size reduction.

## Building

Requires JDK 21, Android SDK 37 and Gradle 9.4.1. Run on a clean checkout, because `patch.py` edits the source in place.

```bash
python3 patch.py
gradle assembleRelease
```

The release APK is unsigned.

## Workflows

- **Build Release APK**: builds on every push to `main`. Run it manually with **Make a release** to publish.
- **Sync Upstream**: runs every Monday. It merges upstream, checks that the patches apply, and publishes a release if upstream has new commits. This README and the workflows are always kept from the fork.

If a sync push is rejected because upstream changed a workflow, add a `SYNC_TOKEN` secret: a personal access token with `repo` and `workflow` scopes.

## License

GPL-3.0, see [LICENSE](LICENSE). The Onyx name, icon and artwork belong to the upstream author, see [TRADEMARKS.md](TRADEMARKS.md).
