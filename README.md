# SimplestCut

[Русская версия](README.ru.md)

A one-button time tracker for Android. Press the button: the current segment ends and the next one starts at that very moment. Name the segments right away or later, and the stats show where your time went over a day, a week or any period.

**Download:** [SimplestCut.apk](https://github.com/Ni1cky/SimpleCutTimeTracker/releases/latest/download/SimplestCut.apk) (Android 8 or newer). A new build installs over the old one and keeps your data.

**Interface prototype:** https://ni1cky.github.io/SimpleCutTimeTracker/ (in Russian)

## How it works

- **The big round button** puts a boundary at the moment you press it: the running segment closes and a new one opens. Nothing to choose, nothing to type.
- **Stop** takes two presses within a few seconds, so it never happens by accident. The next press of the big button then starts a fresh segment.
- **Labels come later.** Open a day and tap "label in order": the app walks you through every unnamed segment. Labels used the same day come first, closest in time first, so switching back to what you did before is one tap. Pin the labels you use every day.
- **Fix mistakes:** move a boundary, split a segment, swipe left twice to delete (with undo).
- **Stats** for a day, the current week or any range: a timeline, a share column sorted from biggest to smallest, a donut chart and a table with the average per day. Segments that cross midnight are split between the two days.
- **Home-screen widget** and an **ongoing notification** with the same two buttons, usable on the lock screen without unlocking.
- **Auto-stop** after 24 hours (adjustable), so a forgotten segment does not run forever.
- **Your data stays on your phone.** No account, no internet. Export to CSV at any time.

## Building

The APK is built by GitHub Actions on every push to `master` and published to [Releases](https://github.com/Ni1cky/SimpleCutTimeTracker/releases/latest). To build locally: `gradle :app:assembleRelease` with JDK 17 and the Android SDK.

The signing key is kept in the repository on purpose: this is a personal, sideloaded app, and a fixed key is what lets every new build install over the previous one without losing data.
