# Pulse 0.1 for Android 10+

Open a short local video. Drag across the timeline to scrub. Set in and Set out adjust the current layer. Select Video trim in Layers to trim the whole export. Tap the time display to jump to the trim start.

Add text at the playhead. The initial layer lasts up to three seconds. Choose Solid, Word by word (even intervals), or Glow. Drag directly on the preview to position the selected layer. Tap Start and drag, then tap End and drag to animate it. Swipe the bottom toolbar horizontally for more actions. Layers lists all captions, including overlapping ones.

Pulse saves one draft locally using a reference to the original clip. Opening a new clip replaces the draft. Keep the original file available. Export writes H.264 MP4 to Movies/Pulse with no watermark. Only AAC audio is copied. The output uses 30 fps and a maximum long edge of 1280 pixels. Keep the app open. Frame extraction is CPU intensive and intended for short clips. Hardware codec support varies. Device playback and export remain untested.

## Build
Use JDK 17, Gradle 8.9, Android SDK 35 and Build Tools 35.0.0. Set ANDROID_HOME and run gradle :app:assembleDebug from this folder. The supplied APK was built directly with Android SDK tools and a separate test key. A locally signed build requires uninstalling the test APK first, which removes the draft.

Run the model tests from this folder with a JDK.

    javac -d out app/src/main/java/studio/pulse/Cue.java tests/Timing.java
    java -ea -cp out studio.pulse.Timing
