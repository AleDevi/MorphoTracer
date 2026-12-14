# Changelog

## 0.5.1 (2026-12-03)

- Fix: a changed example setup (`guppy_male_example`, `measures_only_example`) was replaced by the original every
  time MorphoTracer started, so the changes made with *Edit...* were lost. Now a setup saved with *Edit...* is never
  replaced. If you lost changes: make them again once with this version (or copy `setup.json` from a results folder
  where you saved fish with them into `<your user folder>\.morphotracer\setups\` under the setup's name).
- A fish saved before a required item was added to the setup (or, in training setups, a colour class) is shown `[~]`
  (to complete) in the photo list instead of `[x]`, and MorphoTracer opens it as not done. Open it, mark the new item,
  *Save fish*. `morphology.csv` is not changed until you save it again.
- Saving a setup under the name of another existing setup now asks first (its results would then be read with the new
  setup): answer *No* and choose another name.
- Quick guide and Manual: new section on projects (setup names, reopening, adding photo folders, changing the setup).

## 0.5.0 (2026-12-02)

- **A tool for each item**: the setup has a new *Tool* column. Choose the tool an item starts with among those of its
  type (e.g. *Freehand* for the caudal fin, *Line* for a straight length); it is selected by itself when you reach the
  item. The other tool of the type is still accepted.
- **Colours**: parts and spots are filled with their item's colour (see-through; *Fill areas with their colour* turns
  it off), every item has its colour square in the list, and new items get a colour no other item uses. In the setup,
  double-click a colour to choose it. The example setups give body, caudal, dorsal and gonopodium different colours
  (if you had changed an example, your version is kept as `<name>_before_0_5_0`).
- **All spots done** goes on to the next item.
- **New keys**: **R** Remove last, **D** All spots done, **F** Save fish (written on the buttons).
- **New item type Angle**: three clicks with ImageJ's Angle tool (first arm, vertex, second arm); new column
  `<name>_deg` (0-180 degrees, needs no scale).
- Nothing else changes in the results files.

## 0.4.0 (2026-12-01)

- **Projects with several photo folders**: *Add photo folder...* adds another folder of photos (another disk,
  another year) to the same results: one `morphology.csv`, one `morphometrics\`, one `rois\`. The first folder is
  the base; its photos keep the `folder` column as before (`.` or the subfolder). Photos of the other folders get
  the folder's name in front (`tank2`, `tank2/day1`). The folders are listed in the new `project.json`.
- **Results folder of your choice**: *Photo folder...* proposes `results_<setup>` inside the photo folder, as before,
  and the results can go to another folder instead.
- **Old results come along**: a folder that already has its own `results_<setup>` (same setup) can be copied into the
  project when it is added. The old folder is not changed.
- **Open results...** opens a project, or the results of MorphoTracer 0.1-0.3, from its results folder. At start
  MorphoTracer reopens the last project.
- **Folder window**: paste a path (also with the quotes of Windows *Copy as path*), pick one of the last 12 folders
  used, or *Browse...*. It replaces ImageJ's folder chooser, where a path could not be pasted.
- Nothing changes in how fish are measured; results of 0.3 open as they are.

## 0.3.1 (2026-10-30)

- Each item accepts only its own tools: points only with the Point tool, lengths only with Line or Segmented line,
  areas (parts and colour spots) only with Polygon or Freehand, counts with Multi-point. A selection made with
  another tool is refused with a message and is not added (e.g. a spot traced by mistake with the segmented line).
- The *Tools for <item>* buttons enable only the tools that fit the selected item.

## 0.3.0 (2026-10-30)

- **SL and TL as one path**: SL is a segmented line from the snout to the end of the caudal peduncle; its two ends
  become the points *snout* and *peduncle_end* by themselves. TL goes on from the end of SL to the tail tip
  (the line is joined to the end of SL): `tl_mm` = SL + that line, and its end becomes *tail_tip*. Drawing SL again
  moves the points and the TL line with it. In the setup: a Length has *From* / *To* (points set by its ends) and
  *Continues* (the length it is added to).
- **Colour % of the fish**: new column `<class>_percent` = area of the class / area of the parts chosen in the setup
  (*Colour % of parts*; body + caudal in the examples) x 100. Works without a scale too.
- **Turn or mirror the photo**: *Rotate left*, *Rotate right*, *Mirror*, for this photo and (box ticked) the next
  photos of the folder. Only the display turns: marks are saved on the original photo, so masks and coordinates
  stay right. New columns `view` and `view_for_next`.
- Lengths start with the segmented-line tool.
- The example setups are updated (SL/TL path, % of body + caudal). If you had changed one, your version is kept as
  `<name>_before_0_3_0`.

## 0.2.0 (2026-10-30)

- Tool buttons in the panel (line, segmented line, polygon, freehand, point, multi-point): no need to pick them in
  the ImageJ toolbar.
- Marks already made can no longer be picked up and moved by mistake; the marks of the selected item are drawn thicker.
- **A** goes on to the next item for lengths, parts and counts too (colour classes stay, for the next spot).
- The keys (A, N, S, 1-9) also work when the panel is in front, not only the photo (not while typing in Fish id or Notes).
- MorphoTracer reopens the last photo folder at its first photo not done.

## 0.1.0 (2026-10-30)

First version.

- Panel in Fiji (*Plugins > MorphoTracer*): setup, photo folder (with subfolders), photo list with what is done,
  scale, items, notes, *Save fish*.
- Setups with a name, saved and reused: purpose (*Measures*, *Training annotations*, *Both*), annotator, scale mode,
  fish id from the file name, body axis, items of six types (Length, Length from points, Point, Part, Colour class,
  Count). Names can be added from a Guppy Colour profile. Two example setups are included.
- Scale: *Every photo*, *Once per folder*, *Carry forward*; on each photo **S** (this photo), **Shift+S** (also the
  next photos), *No scale possible*.
- Keys on the photo: **A** add, **N** skip a point, **S** scale, **1-9** pick an item; points go on by themselves.
- Results in `results_<setup>/`: `morphology.csv` (one row per fish), `morphometrics/` (`landmarks.csv`,
  `landmarks.tps`, `spots.csv` with the position of every spot along and across the body), `rois/` (every mark,
  reopened to correct a photo), `masks/` (training only).
- Checks at *Save fish*: required items, scale, and in training setups every colour class confirmed complete and the
  photo not cropped or resized.

## Planned

- *Import hand annotations* in Guppy Colour (reads `rois/` or `masks/`).
- Several animals in one photo.
- Fiji update site, so Fiji updates the plugin by itself.
