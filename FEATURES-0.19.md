# Kutlo Beta 0.19

Open a project, leave Cut mode and tap Studio in the bottom toolbar. Swipe the toolbar sideways if needed. Batch edits affect all text layers, including text outside the export trim. Undo reverses each applied batch. Use a project backup before large edits.

## Subtitles

Use UTF-8 files. Time zero matches the trim start. Imports add new layers using your saved style. Exports include only the trimmed interval. Formatting and effects stay in the project.

1. SRT import and export
2. WebVTT import and export
3. LRC import and export with line start times
4. Plain text transcript export
5. Word-by-word SRT from synced lines
6. Beat CSV import and export, one integer millisecond offset per row
7. Copy transcript to clipboard

## Rewrite text

Changing a line's word count clears its word timings and highlights. If an edit would leave a blank line, the batch stops.

8. Case-sensitive find and replace
9. Clean extra spacing
10. Remove punctuation while keeping apostrophes
11. Balance captions across two lines
12. Flatten multiline captions
13. Strip bracketed notes
14. Collapse consecutive repeated words
15. Add custom prefixes and suffixes
16. Convert to sentence case
17. Normalize smart quotes and ellipses

## Timing

Enter milliseconds. Use a negative number to move earlier. Timing changes also remap word taps and text keyframes.

18. Shift captions together
19. Stretch the complete caption sequence to fit the trim
20. Snap starts to nearby beats within a chosen tolerance
21. Extend ends to close gaps
22. Trim overlaps between distinct starts
23. Set a fixed caption duration
24. Offset ends while preserving starts
25. Offset starts while preserving ends
26. Set overlap into the next line
27. Distribute captions evenly throughout the trim
28. Clip crossing captions to trim boundaries

## Style

29. Apply the saved project style to existing text
30. Highlight every occurrence of a keyword in the layer accent color, visible with normal blending
31. Clear word highlights
32. Set text opacity across layers
33. Set font size across layers
34. Switch all text to or from Difference blending
35. Remove motion, keyframes and fades
36. Clear word timing and word reveal
37. Set line spacing across layers
38. Set outline width across layers
39. Set matching fade-in and fade-out times
40. Set vertical position and shift motion paths with it

## Beat tools

Changes apply inside the trim. Generating markers from a source keeps existing beats.

41. Insert midpoint beats
42. Keep alternate beats
43. Shift the beat grid
44. Mark caption starts
45. Mark recorded word taps
46. Mark video cuts
47. Thin crowded markers using a minimum gap

## Review

Select a result to jump to the caption and select its layer. These checks flag potential issues. Intentional overlaps and pauses stay intact.

48. Search captions by text
49. Find overlapping captions
50. Find holds below 250 ms
51. Find captions faster than four words per second
52. Find lines over 42 characters
53. Find captions crossing or outside the trim
54. Find multi-word lines without sync
55. Find consecutive duplicate lines
56. Find pauses longer than two seconds
57. Find holds longer than six seconds

## View options and project report

Guides and visibility changes only affect preview. Clear view options restores normal visibility. Framing uses the existing timeline zoom limits.

58. Rule-of-thirds grid
59. Title-safe area
60. Center axes
61. Portrait and square crop previews
62. Preview without captions
63. Hide selection handles
64. Center the timeline on selected text and adjust zoom
65. Center the timeline on the current video clip and adjust zoom
66. Project duration, clip, beat, word, sync and keyframe report
