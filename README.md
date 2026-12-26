# DingyiNiu Listening App

A WAV player for Android designed for language learners. Split recordings at natural pauses, practice short clips in random order, and check the transcript or translation as you listen.

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
![Platform: Android](https://img.shields.io/badge/Platform-Android-green.svg)
[![Release](https://img.shields.io/github/v/release/lantern734/DingyiNiu-ListeningAPP)](https://github.com/lantern734/DingyiNiu-ListeningAPP/releases/latest)

## Download

Download the APK from the [latest release](https://github.com/lantern734/DingyiNiu-ListeningAPP/releases/latest).

The app includes a one-minute `Welcome.wav` with very quiet background noise. You can use it to try the editing tools before working with your own recordings. To start listening to your own files, tap **+ Add Folder** and select a folder containing WAV files.

## WAV Editing Operations

The editing tools change files on your device. Keep a backup of important recordings. Splitting, merging, and deleting WAV files leave their TXT files untouched.

### 1. Split ✂️

Select a track and tap **✂️**. The app splits the recording at the midpoint of each qualifying silence. For example, `Lesson.wav` becomes `Lesson_1.wav`, `Lesson_2.wav`, and so on.

**Press and hold ✂️** to change the minimum silence duration. The default is **0.2 seconds**. Increase it if the app splits sentences too often. Speech with clear pauses works best. Background music or noise can make pauses difficult to detect.

Splitting preserves the original audio samples.

### 2. Merge 🔗

Tap **🔗** to combine the selected file with the one immediately below it in the same folder. The result keeps the first file's name. Files are listed in natural filename order, so `Lesson_2.wav` comes before `Lesson_10.wav`. Shuffle does not change which files are merged.

Merging is lossless when both files have the same sample rate, bit depth, and channel count. This includes segments from the same split. If the formats differ, the app uses the higher value for each property and reports the resulting format.

### 3. Delete 🗑️

Tap **🗑️** to remove the selected WAV from the folder and the track list.

### 4. Undo ↩️

Tap **↩️** to undo the most recent split, merge, or deletion. If you have moved to another folder, the app restores the files in their original folder without interrupting your current playback.

Undo history is kept in memory. Use it before switching libraries or closing the app. Wait for an edit to finish before changing folders, switching libraries, or starting a challenge.

## Shortcuts

The playback notification has **Previous** and **Next** buttons. Compatible headset controls also support pausing and resuming playback, including while the app is in the background.

Keyboard shortcuts work while the app is in the foreground.

| Action | Shortcut | Action | Shortcut |
| --- | ---: | --- | ---: |
| Split | 9 | Merge | 0 |
| Delete | Del | Undo | Ctrl + Z |
| Toggle Favorite 1 | 1 | Toggle Favorite 2 | 2 |
| Toggle Favorite 3 | 3 | Toggle Favorite 4 | 4 |
| Previous track | ← | Next track | → |
| Pause / Resume | Space | | |

WAV editing shortcuts are unavailable during **Challenge Mode**.

## For Language Learning

The app was originally built for a listening exercise. The goal is to locate a randomly selected passage in a full transcript by ear within two plays.

1. Choose a recording with a transcript. Dictionary example sentences, speeches, interviews, dialogues, and listening exams all work well. If you need a transcript, you can generate one locally with [Buzz](https://github.com/chidiwilliams/buzz).
2. Split the recording into clips of about **2 to 7 seconds**. Merge fragments until each clip expresses a complete idea.
3. Keep the full transcript open separately and turn on shuffle. Leave the in-app text hidden while you listen. Find each clip in the full transcript, then use the clip's TXT files to check your answer if available.
4. Aim for **two plays per clip** and up to **150 clips per session**. If the exercise feels too difficult, listen in order once or twice while reading the transcript before trying again.

Headset controls let you keep reading without switching apps. On a tablet, you can also use split-screen mode with the full transcript on one side and the player on the other.

The author's suggested starting point is B1-level material, with two or three example sentences per word meaning when using dictionary audio. In the author's experience, practicing 12 hours of recordings can take 360 to 480 hours. The time needed and the progress you make will vary.

## 🎯 Challenge Mode

Use **Challenge Mode** to review recordings you have already practiced. Choose **50**, **100**, **200**, or **All**. The app draws from the current library and counts tracks with identical filenames only once.

Tracks with lower scores are more likely to appear in future challenges. Adding a track to favorites also increases its chance of appearing. Higher-scoring tracks appear less often.

Try to understand each clip before moving on. Tap **View Scores** in the challenge setup to review stored scores, then **Back** to return.

## Libraries

Use separate libraries for different languages, courses, or sets of recordings. Each library has its own folders, favorites, translation suffix, challenge scores, and saved playback position.

Tap **📚** to switch libraries. To create one, choose **+ New library from folder** and select a folder on your device. The app uses subfolders named `1`, `2`, `3`, and `4` for favorites, creating any that are missing. It also adds the other immediate subfolders to the library.

- Tap **1**, **2**, **3**, or **4** in the player to add the current track to that favorites folder. Tap again to remove the copy. A track can belong to several favorites folders.
- Use **✎** to rename a library. To remove a library, switch to another one first, then tap **×**. This removes its settings and scores but keeps the audio files.

## Transcripts and Translations

Place plain text files in the same folder as the WAV. For example, if your translation suffix is `JA`, use these filenames.

| File | Contents |
| --- | --- |
| `Lesson_01.wav` | Audio |
| `Lesson_01.txt` | Original transcript |
| `Lesson_01_JA.txt` | Translation |

Tap **📝** beside the track name to show the original. For translations, press and hold **🌐**, enter a suffix such as `JA` without the underscore, and tap **Save**. Then tap **🌐** to show the translation. The suffix starts blank. Clear it and save to remove the setting.

Each button cycles independently through **current track → all tracks → off**. When both are on, the original appears above the translation in one panel.

- **Double-tap** the original or translation to edit its TXT file. You can also double-tap a missing-file message to create the file.
- **Press and hold** the text panel to copy the visible text. If both texts are shown, the original comes first.

The app displays the files you provide. It does not generate transcripts or translations automatically.

### Sync TXT files across folders

If you edit a transcript in one folder and want the change in your favorites too, open **📚**, tap **↻** beside the library, and confirm. The app looks for WAV files with identical names and copies the most recently modified transcript to the other folders. It handles translations separately using that library's saved suffix. With no suffix set, only originals are synced.

**Use the same WAV filename only for copies of the same recording.** Sync can overwrite older text, and copying a file can change its modification time. Refreshing an individual folder updates its file list without syncing text across folders.

## For Developers

The app is built with [Capacitor](https://capacitorjs.com/). The player and editing logic are in `www/index.html`. Android code handles file access, clipboard support, media buttons, and the playback notification.

### Build from source

```bash
git clone https://github.com/lantern734/DingyiNiu-ListeningAPP.git
cd DingyiNiu-ListeningAPP
npm install
npx cap sync android
npx cap open android
```

Build the APK in Android Studio.

### Project structure

```text
DingyiNiu-ListeningAPP/
├── www/
│   ├── index.html
│   └── Welcome.wav
├── android/
│   └── app/src/main/java/com/wavplayer/app/
│       ├── MainActivity.java
│       ├── SafPlugin.java
│       ├── MediaButtonPlugin.java
│       └── MediaPlaybackService.java
├── capacitor.config.json
└── package.json
```

## License

[MIT License](LICENSE)

## Feedback

For bugs or suggestions, please open an [issue](https://github.com/lantern734/DingyiNiu-ListeningAPP/issues).
