# Kutlo Beta 0.19 for Android 10+

Install over 0.18 to keep your drafts. Add text and Edit text retain their original sheet. Other tools open inside the workspace. Use Back to return.

## 0.19 Studio

See the [Studio guide](FEATURES-0.19.md) for batch tools, subtitle files, caption review and preview guides. Compact layouts give actions separate space and adapt to the keyboard.

## 0.18 motion and navigation

Buttons compress on press and spring back on release. Drag down on an editor panel title or handle to dismiss it. Drag right on a project menu header to return. Releasing a short drag settles the panel in place. The back button still works with animations disabled.

Before wider testing, check fast open and close gestures, interrupted drags, keyboard visibility on small screens and Android animation scale set to zero. Test upgraded drafts on more than one device. Compare preview and exported audio timing across cuts, including on a long 4K timeline. Test low storage and reopening after backgrounding.

## 0.17 playback and motion

Hold Play to loop a selected caption, video section or audio section. With no selection, playback loops the trim. Tap Pause to end the loop. Preview loops leave the export range unchanged.

Hold the clock to jump to a timestamp like 01:23.450 or enter seconds. Hold the frame arrows to move between markers, cuts and selected keyframes. Tap an arrow to step on a grid estimated from the source frame count and duration. Variable frame rate footage is approximate. The fallback is 30 fps.

Duplicate caption now retains synced word times and scales keyframes to fit the remaining trim. Buttons, workspace panels, tabs, drawers and export choices have motion feedback. Launch and Home use the freestanding K. The launcher icon stays unchanged.

## 0.16 projects

Long-press a project or tap its three dots and choose Delete project. Confirm to move it to Trash. Tap Trash and select a project to restore it or permanently delete it. Trash keeps projects until you choose to remove them. Permanent deletion preserves external source files, exported videos and internal media still referenced by another saved project.

Home loads visible covers first using nearby video keyframes. The cover is an approximate preview of the edited start. Memory and disk caches reuse covers across layout changes and app launches. Tap anywhere to skip the opening logo. Disabling Android animations also disables the custom motion.

## 0.15 audio editing

Tap the A1 waveform to select audio, then Cut at the playhead. Cut again, tap between the marks and Delete to close the gap on A1 only. A shorter soundtrack leaves silence at the end unless original audio is also mixed in. Trim L, Trim R, Copy, Left, Right, Beat cut and Merge operate on the selected track. Tap the A1 label to import or manage audio.

V1 edits include linked camera sound. The first independent A1 edit detaches that sound. A1 holds one independent source, either camera audio or imported audio. Audio → Restore original sound removes that independent track and follows V1 again. Undo restores the previous edit. Imported songs and lyric layers keep their timeline positions during V1 cuts.

Phone checks: use a track with distinct sounds, move it off zero, cut out the middle, undo and redo, reopen and compare the MP4 to preview. Repeat with camera audio, a copied section, a shorter trim, and both mixer channels active.

## 0.14

Text → Layout includes alignment, tracking, line height, stroke and shadow. Stroke expands the mask on Difference text. Shadow applies to regular lettering. Only user-saved project presets appear alongside Plain text.

On V1, Trim L removes the part before the playhead in the selected clip. Trim R removes the part after it. Use Undo to restore footage. Clip FX creates or opens a timeline adjustment matching the current clip range. Like other adjustment layers, it stays at those times if you reorder footage.

Video FX groups controls under Color, Frame and Effects. Frame X and Y adjust the crop after zooming in. Color adjustments, horizontal and vertical flips, zoom, framing and vignette work in GPU and compatibility exports.

## Lyric tools

Open Text or Edit and choose a font, style and motion. Use Save this as preset to set the default for new text and pasted lyrics in this project. The default keeps the style and starting position without copying text, timings or keyframes. Clear it from Presets. Existing captions stay unchanged.

Motion adjusts the fades, scales and overlap. Short words compress both fades proportionally. Overlap applies to adjacent pasted lines and automatic word splits. Manually placed boundaries stay exact.

Tap the font name to import a TTF or OTF from Files. Keep imported files accessible on this device. Anton is bundled under the SIL Open Font License in app/src/main/assets/OFL.txt.

Select a caption → Timing. Tap Set start, drag the waveform or play ahead, then tap Set end. Fine adjust by 10 or 100 ms. Whole-caption timing stretches saved word times and keyframes proportionally. Enable Time each word separately to mark each pair of boundaries. The last end commits the batch. Back discards an unfinished pass. Automatic splitting uses recorded taps or estimates from peaks within the caption span. Word splitting replaces layer keyframes and tap timings with separate styled captions. Undo restores the original.

## 0.12 timeline editing

Tap Cut at each end of an unwanted shot. Tap the middle section on V1 and tap Delete. V1 also offers Copy, Left, Right and Merge. Merge reconnects contiguous source sections. Use Undo to restore removed footage. Tap Done to return to the main tools.

Set BPM or add manual beats, tap a V1 section and choose Beat cut to split it at the markers. Each piece needs at least 50 ms. Undo reverses the batch together.

Video and original sound move together. Imported music, lyrics, overlays and beats keep their timeline times. Shortening the video also shortens the available export range. Edits save with the project. Open edited projects with 0.12 or later.

Waveforms appear as audio decodes and show more detail at higher zoom. Peak resolution is 2 ms for tracks up to one hour. Completed waveforms share a 16 MiB in-memory cache. Wait for analysis to finish before using Detect.

## 0.11 audio and export

Use Audio to choose MP3, PCM WAV, FLAC, M4A or other audio supported by your Android extractor, player and decoder. Waveform analysis and MP4 conversion share a PCM reader. Original files stay unchanged. Project ZIPs include the original soundtrack. Compatible AAC passes through. Other formats and volume mixes get a stereo 48 kHz AAC conversion before video export, which takes extra time.

Export expands one setting at a time. Choose 720p, 1080p or GPU-only 4K. Frame rates include 24, 25, 30 and 60 fps, with 4K limited to 30. Select Compact, Balanced or High quality and check the actual dimensions, target bitrate and estimated size. Estimates assume 192 kbps for included audio and exclude container overhead. Audio starts enabled on each visit. Resolution, frame rate and quality persist. Renderer starts on Automatic unless an overlay or effect requires compatibility.

## 0.10.1 fixes

- Waveform and beat analysis use all channels. The mixer maps samples directly to the output clock. Steady pulse tests cover 60 through 200 BPM at two starting offsets.
- Snap to beat chooses the closest marker where the entire caption fits inside the trim.
- Group rotation uses the canvas aspect ratio. Dragging a child accounts for inherited rotation and scale.
- Draft loading and undo decode layers before replacing any existing state. ZIP imports check media track types. Restoring a preview surface keeps the playhead position.

## Beat grid

Place the playhead on a known beat. Tap BPM on the main toolbar or hold the beat icon. Enter 20 to 400 BPM, tap the tempo, or try Detect after the waveform appears. Detect estimates a steady pulse from up to 90 seconds of decoded audio. It can pick half or double tempo. The playhead option uses the estimated offset after detection. Reopen BPM to return to the playhead anchor.

Choose half, one, two or four beats. Apply fills the trim in both directions. At 120 BPM one beat is 500 ms. The grid rounds each absolute timestamp separately to avoid accumulated drift. Turn off Replace to keep existing markers. Clear beats only affects the current trim. Undo and redo include beat edits.

## Motion, lyrics and effects

- Lyrics accepts timestamped LRC text relative to the soundtrack. The audio attacks option starts with evenly spaced lines and estimates word timing from nearby sound peaks. It cannot recognize sung words. Use Tap sync for vocals over busy backing tracks.
- Caption Effects offers six word animations, individual accent words, beat-to-word timing, parent transforms and four reusable style slots. Highlighting switches off inversion. Use Layers to group captions or insert editable caption compositions from another project. Imported groups are independent copies. Long press a group and drag to shift its children. Key applies motion across the group.
- FX opens the base video and up to 24 timed adjustments. Each adjustment starts at the playhead and covers up to three seconds by default. Tap an FX strip at the desired time and choose Start here or End here. Overlapping values add and clamp. Use Save preset to store a reusable stack.
- The GPU export path supports exposure, warmth, contrast, saturation, camera push, shake, RGB split and chromatic aberration. Directional blur, wave displacement, VHS, grain, 3D tilt and overlays use compatibility export. 4K30 is GPU only, capped at the source resolution and dependent on hardware. Try 1080p if unsupported.
- Overlay adds oval and diamond masks, zoom and slide, adjustable transition durations, slow or fast center speed ramps, and green or blue chroma key.
- After adding a soundtrack, open Audio and Mix levels. Raising the original level or changing the soundtrack level mixes both to stereo AAC. Default replacement copies compatible AAC directly. One main video, one muted overlay, original audio and one soundtrack are supported.
- Project menu offers Save project ZIP and Recover previous edit as copy. ZIPs contain full source media including parts outside the trim. Share only media you intend to distribute. Custom fonts require reimport. Recovery restores the last prior caption, timing and trim state with current media. Import project ZIP creates a new local copy.

## Basic editing

Choose Lyrics to paste one caption per line. Even spacing fills the remaining trim from the playhead. Beat markers start each line on a marker, ending the last on the following marker or trim end. Undo removes the batch together.

Select a caption and open More to copy a style. Paste it onto another caption or apply it to all captions. Recorded word timings stay intact. Snap to beat moves a caption with its word taps and keyframes.

Open a short local video. Drag across the timeline to scrub. Pinch to zoom around the fixed playhead. Drag up or down to find other layers. Select Trim for video or More for captions to set in and out points. Select Main video in Layers to trim the whole export. Tap the time display to jump to the trim start.

Add text at the playhead. The initial layer lasts up to three seconds. Choose Solid, Words (even intervals), or Glow. Switch Difference on to fill the letters with inverted footage. The text panel previews the complete phrase while editing. Drag directly on the preview to position the selected layer. Under More, choose Start position and drag, then End position and drag. The bottom tools change with your selected layer. Layers lists all captions, including overlapping ones.

Kutlo stores each project separately on this device. Choose New project to import a clip. Tap the project title to return home. Use the three dots to rename or duplicate a project. The beta uses studio.kutlo.beta. Keep the existing app installed for access to its projects. The two apps do not share private drafts. Keep the original file available. Export writes H.264 MP4 to Movies/Kutlo with no watermark. Export converts other supported audio to AAC. Resolution depends on the source aspect ratio and size. Lower frame rate footage repeats frames at 60 fps. Keep the app open. Frame extraction is CPU intensive and intended for short clips. Hardware codec support varies. Device playback and export remain untested.

## Editing on the timeline

- Choose grid or list on the Projects screen. The project options are beside its name.
- Expand the preview using the corner icon on the right of the playback controls. Tap it again to return.
- Select a caption in the preview or on the timeline. Drag to position it or pinch over the preview to change the font size. The outline and center guides appear only in the editor.
- Drag an edge of the selected caption or main video to trim. Direct trimming stops at the outermost saved keyframes and word taps. More offers explicit in and out points for removing timings.
- Hold the middle of a caption strip until the phone vibrates, then drag horizontally to move it. Saved word timestamps and keyframes move by the same amount. Pinch the timeline first to widen a short caption.
- Tap Done to return to the main tools. Open Layers to reorder text with the up and down arrows. The top caption draws last.
- Timeline thumbnails are approximate samples. Use the preview to judge the exact cut.

## Accelerated export

For standard dynamic range clips with optional captions, Kutlo tries sequential MediaCodec decoding into a SurfaceTexture. OpenGL ES composites caption textures directly onto the H.264 encoder surface. Inverted captions use the video texture as a color source. The app caches the last static caption until its displayed words change. Animated and parented captions redraw each frame.

A second video overlay uses the compatibility renderer. Unsupported HDR and failures during accelerated export retry in compatibility mode. Selecting compatibility in the export dialog skips the GPU attempt. Both paths use the same timeline, audio copying and MP4 checks. Time estimates are based on submitted frames and do not include finalization.

To compare on a phone, export the same 10-second project twice at 720p30, once on automatic and once with compatibility checked. Check both completion times and renderer names. Compare orientation, the first and last frames, inversion, caption timing and audio sync. Test a rotated portrait recording too.

## Export status

Keep Kutlo open. The timer starts immediately. Preparation shows the current task. Rendering shows frames submitted to the encoder. Kutlo checks the MP4 video track and duration before publishing the file. Wait for Export complete and use Open video to review playback. If an error appears, the dialog offers a 720p retry. In compatibility mode, eligible short clips use timestamp-indexed batch reads. Other clips use scaled frame retrieval.

## Join clips

Select Join clips on the project screen. Choose multiple files, use the arrows to reorder them and remove unwanted clips before joining. Clips need matching codec configuration, dimensions and rotation. Use matching AAC tracks or silent clips throughout. Kutlo copies the streams into a single new MP4 in app storage. Budget space for the sum of the file sizes. The sources stay unchanged. Cuts appear on V1. Use Left or Right to rearrange joined sections.

## Markers and caption keyframes

Tap Beat during playback to mark the current time. Tap within 45 ms of a marker to remove it. Use Previous marker and Next marker in Trim or More to jump between beats, cuts and selected keyframes. Beat markers are undoable.

Select a caption and move the playhead inside it. Use Key to save scale, rotation and opacity. Drag the caption at the saved time to place it. Add more points to interpolate between them using the easing graph. The caption returns to its base transform at the end. Letter spacing and glow radius apply across the entire caption. Select Glow in Edit for the radius control to have an effect.

## Tracks and effects

Tap the mint V1 row to select the base video or a purple caption to select its text. Small dots indicate saved word timings. Drag to scrub. The lower rows show the video overlay and decoded audio peaks.

- Audio imports one supported soundtrack at the playhead. It replaces the original sound by default. Outside the track the result is silent. Choose Restore original sound to remove it.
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

Try MP3, WAV, FLAC and M4A at a nonzero offset. Check playback, waveform, reopening a project ZIP, and MP4 audio sync at the beginning and end. Repeat with both mixer channels active, then with Mute. Check dropdowns and project cards with large text.


Check 120 BPM with the first beat at 250 ms, yielding 250, 750 and 1250 ms. Undo and reopen the project. Compare the preview against an export with grouped animated words, keying, a timed grade, mixed audio, and a separate GPU-only 4K test. Export a project ZIP, import it, and verify the source files and timings. These device checks remain outstanding.


Install over Kutlo Beta 0.10.1, open an existing project, sync a multiline phrase, undo and redo it, reopen the app, and compare the preview with a short export for each preset. Check portrait rotation, AAC sync and export cancellation.

## Build
Use JDK 17, Gradle 8.9, Android SDK 35 and Build Tools 35.0.0. Set ANDROID_HOME and run gradle :app:assembleDebug from this folder. The supplied APK was built directly with Android SDK tools and a separate test key. A locally signed build requires uninstalling the test APK first, which removes local projects.

Run the model tests from this folder with a JDK.

    javac -d out app/src/main/java/studio/pulse/Cue.java app/src/main/java/studio/pulse/TrackTime.java app/src/main/java/studio/pulse/Clips.java app/src/main/java/studio/pulse/Motion.java app/src/main/java/studio/pulse/Captions.java tests/Timing.java
    java -ea -cp out studio.pulse.Timing

Run python tests/contrast.py to check the main text and timeline palette against the contrast thresholds.
