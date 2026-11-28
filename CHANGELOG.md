# Changelog

What changed in each release, for the people who use Jotter. The release workflow copies a
version's section into its GitHub release, and fails without one ([RELEASING.md](RELEASING.md)).
A section starts with `## MAJOR.MINOR.PATCH (YYYY-MM-DD)`. The Android app's own, shorter,
changelog for F-Droid is in `fastlane/metadata/android/en-US/changelogs/`.

## Unreleased

## 0.1.0 (2026-11-29)

The first release, and an early pre-release: expect rough edges, and keep a backup of your
notes. It has not yet been tried on real phones (only an emulator), with real WebDAV
providers over a secure (TLS) connection, with real desktop keyrings or over a real
Tailscale network. Jotter does not encrypt your notes: anyone who can read your sync folder,
WebDAV server or USB stick can read them. The desktop window has been seen only on a
virtual display. More in
[Known risks and gaps](https://github.com/flypatang/jotter/blob/v0.1.0/docs/milestones/review.md#3-known-risks-and-gaps).

If you have a test build of Jotter on your phone, it cannot be updated to this one:
uninstalling it deletes its notes, so sync them or use **Export database** first.

- Linux: the desktop app as an AppImage for x86_64, with its own Java runtime and the
  `jotter` command inside. It needs FUSE, as AppImages do. The command also comes alone as a
  zip, for Java 21 or newer.
- Android: the app, for Android 8.0 and newer, as an APK from the Releases page. F-Droid
  comes later.
- Markdown notes with tasks, tags, pinning, archive, trash and full-text search. On Android,
  share text from another app to save it as a note.
- Sync between your devices with no Jotter server or Jotter account: through a WebDAV
  server (such as Nextcloud, mailbox.org or a NAS), through your PC as a hub over Tailscale,
  or, on Linux, through a folder such as a USB stick. The Android app also syncs in the
  background, about every 15 minutes (not yet tested on a real phone).
- When two devices change the same lines of a note, Jotter keeps both and lets you choose
  one, keep both or combine them by hand. Other changes merge by themselves.
- Import notes from Google Keep and export them as Markdown files, with the `jotter`
  command on Linux.
- Back up your notes with **Export database**, in the apps or the command, also while
  Jotter runs. A copy is restored on a Linux computer; the Android app cannot load one yet.
