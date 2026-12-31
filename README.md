# Kutlo 0.6 for Android 10+

Open a short local video. Drag across the timeline to scrub. Pinch to zoom around the fixed playhead. Drag up or down to find other layers. Select Trim for video or More for captions to set in and out points. Select Video trim in Layers to trim the whole export. Tap the time display to jump to the trim start.

Add text at the playhead. The initial layer lasts up to three seconds. Choose Solid, Word by word (even intervals), or Glow. Drag directly on the preview to position the selected layer. Under More, choose Start position and drag, then End position and drag. The bottom tools change with your selected layer. Layers lists all captions, including overlapping ones.

Kutlo stores each project separately on this device. Choose New project to import a clip. Tap the project title to return home. Use the three dots to rename or duplicate a project. The previous Pulse draft appears as First edit. The Android package stays studio.pulse for updates. Keep the original file available. Export writes H.264 MP4 to Movies/Kutlo with no watermark. Only AAC audio is copied. Choose 720p30, 1080p30 or 1080p60. Resolution depends on the source aspect ratio and size. Lower frame rate footage repeats frames at 60 fps. Keep the app open. Frame extraction is CPU intensive and intended for short clips. Hardware codec support varies. Device playback and export remain untested.

## Export status

Keep Kutlo open. The timer starts immediately. Preparation shows the current task. Rendering shows frames submitted to the encoder. Kutlo checks the MP4 video track and duration before publishing the file. Wait for Export complete and use Open video to review playback. If an error appears, the dialog offers a 720p retry. Unrotated short clips can use timestamp-indexed batch reads. Other clips use scaled frame retrieval.

## Join clips

Select Join clips on the project screen. Choose multiple files, use the arrows to reorder them and remove unwanted clips before joining. Clips need matching codec configuration, dimensions and rotation. Use matching AAC tracks or silent clips throughout. Kutlo copies the streams into a single new MP4 in app storage. Budget space for the sum of the file sizes. The sources stay unchanged. Cuts appear on V1. Changing clip order after joining requires a new join.

## Markers and caption keyframes

Tap Beat during playback to mark the current time. Tap within 45 ms of a marker to remove it. Use Previous marker and Next marker in Trim or More to jump between beats, cuts and selected keyframes. Beat markers save directly outside undo history.

Select a caption and move the playhead inside it. Use Key to save scale, rotation and opacity. Drag the caption at the saved time to place it. Add more points to interpolate between them using the easing graph. The caption returns to its base transform at the end. Letter spacing and glow radius apply across the entire caption. Select Glow in Edit for the radius control to have an effect.

## Tracks and effects

Tap the mint V1 row to select the base video or a purple caption to select its text. Small dots indicate saved word timings. Drag to scrub. The lower rows show the video overlay and decoded audio peaks.

- Audio imports one AAC soundtrack in an M4A container at the playhead. It replaces the original sound throughout the project. Outside the track the result is silent. Choose Restore original sound to remove it.
- Overlay adds one muted clip at the playhead. Choose Size and position to place it in a corner or the center. Each added track runs to its own end or the base trim boundary. Move start here changes the offset.
- Effects applies to the selected caption. Import a local TTF or OTF, invert the footage inside letters, or add motion blur to moving text. In Easing graph drag the left or right side vertically to change the two curve controls. The time coordinates stay fixed.
- Keep source media and fonts available. Track changes save directly and are outside the caption and trim undo history. Preview uses separate players, so check the saved file for sync. Inversion reads preview frames and may reduce playback speed.

## Overlay motion

Import a muted clip from Overlay, then choose Speed, masks and transitions. The two linear ramps vary between 0.5× and 1.5× over the source clip while preserving total duration. Masks include rounded corners and a capsule. Fade and wipe operate at both edges of the visible overlay for up to 350 ms. Color options include monochrome, amber, cool blue and vivid. These controls affect only the second video. Preview speed support depends on the device. Export calculates each frame from the ramp.

## Timing lyrics

1. Select a text layer and set its in and out points around the vocal phrase.
2. Choose Tap sync, then Start playback. Playback begins up to 1.2 seconds before the layer.
3. Tap the large button once per word as you hear it. The caption starts blank and grows live. Taps during the lead-in or after the original caption end extend the layer within the video trim. The last tap saves the timings and replays the result. Retry resets an unfinished take. Auto timing restores evenly spaced words.
4. Play back from the layer start. Editing the wording or trimming away a tap resets the timing.

Undo and redo retain up to 50 edits while the draft is open. Duplicate starts a fresh caption after the selected one when space permits. It copies styling and motion and resets word timing.

## Phone checks before release

Install over 0.5, confirm draft restoration, sync a multiline phrase, undo and redo it, reopen the app, and compare the preview with a short export for each preset. Check portrait rotation, AAC sync and export cancellation.

## Build
Use JDK 17, Gradle 8.9, Android SDK 35 and Build Tools 35.0.0. Set ANDROID_HOME and run gradle :app:assembleDebug from this folder. The supplied APK was built directly with Android SDK tools and a separate test key. A locally signed build requires uninstalling the test APK first, which removes local projects.

Run the model tests from this folder with a JDK.

    javac -d out app/src/main/java/studio/pulse/Cue.java app/src/main/java/studio/pulse/TrackTime.java tests/Timing.java
    java -ea -cp out studio.pulse.Timing

Run python tests/contrast.py to check the main text and timeline palette against the contrast thresholds.
