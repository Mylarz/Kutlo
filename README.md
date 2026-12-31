# Pulse 0.2 for Android 10+

Open a short local video. Drag across the timeline to scrub. Set in and Set out adjust the current layer. Select Video trim in Layers to trim the whole export. Tap the time display to jump to the trim start.

Add text at the playhead. The initial layer lasts up to three seconds. Choose Solid, Word by word (even intervals), or Glow. Drag directly on the preview to position the selected layer. Tap Start and drag, then tap End and drag to animate it. Swipe the bottom toolbar horizontally for more actions. Layers lists all captions, including overlapping ones.

Pulse saves one draft locally using a reference to the original clip. Opening a new clip replaces the draft. Keep the original file available. Export writes H.264 MP4 to Movies/Pulse with no watermark. Only AAC audio is copied. Choose 720p30, 1080p30 or 1080p60. Resolution depends on the source aspect ratio and size. Lower frame rate footage repeats frames at 60 fps. Keep the app open. Frame extraction is CPU intensive and intended for short clips. Hardware codec support varies. Device playback and export remain untested.

## Timing lyrics

1. Select a text layer and set its in and out points around the vocal phrase.
2. Choose Tap sync, then Start playback. Playback begins up to 1.2 seconds before the layer.
3. Tap once per word as you hear it. The last tap saves the timings. Retry resets an unfinished take. Auto timing restores evenly spaced words.
4. Play back from the layer start. Editing the wording or trimming away a tap resets the timing.

Undo and redo retain up to 50 edits while the draft is open. Duplicate starts a fresh caption after the selected one when space permits. It copies styling and motion and resets word timing.

## Phone checks before release

Install over 0.1, confirm draft restoration, sync a multiline phrase, undo and redo it, reopen the app, and compare the preview with a short export for each preset. Check portrait rotation, AAC sync and export cancellation.

## Build
Use JDK 17, Gradle 8.9, Android SDK 35 and Build Tools 35.0.0. Set ANDROID_HOME and run gradle :app:assembleDebug from this folder. The supplied APK was built directly with Android SDK tools and a separate test key. A locally signed build requires uninstalling the test APK first, which removes the draft.

Run the model tests from this folder with a JDK.

    javac -d out app/src/main/java/studio/pulse/Cue.java tests/Timing.java
    java -ea -cp out studio.pulse.Timing
