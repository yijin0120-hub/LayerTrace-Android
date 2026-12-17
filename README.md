# LayerTrace for Android

[简体中文](README.zh-CN.md) · [Changelog / 更新日志](CHANGELOG.md) · [Apache-2.0](LICENSE)

LayerTrace is a read-only viewer for 3D print files. Local files and bundled samples work offline. Optional online previews download a public file on request. Inspect a slice layer by layer, compare walls with infill, or rotate a model before opening it in a slicer. The app runs on Android 8.0 and later on **arm64-v8a** and **x86_64** devices.

**Android version** · 1.0.0 (4)

## Installation and updates

Open **Settings → About** to see the installed version, check for updates or turn off the daily check. You can skip an update or open the download in your browser. Android asks for confirmation before installation. Local previews still work offline.

If you installed an earlier debug build, keep the original files for any favorites or recent copies you need before uninstalling it. The first release uses a different signature and requires a fresh installation.

Choose **Settings → Contact the author** to open the contact page in your browser. The page follows the app language.

## Try it

1. On **Home**, tap **Open sample**. Slices open in **3D animation**. Press **Play animation** to watch 3DBenchy grow, or tap **Finished model** to inspect its shape.
2. Tap **Toolpaths** and choose **Top**, **3D**, **Front** or **Side**. Drag to rotate in 3D, drag to pan in the other views, and pinch to zoom.
3. Scrub through the layers or open **Go to** to enter a layer number or Z height in millimeters. Choose **First**, **Current** or **Last** for a layer number, or **Lowest**, **Current** or **Highest** for Z. The panel previews the nearest layer before you jump. Ties favor the lower height, then the first occurrence in the file.
4. In a cumulative 3D, front or side view, tap **All paths** to show only exterior walls on earlier layers. The selected layer keeps its detail. The switch appears when the file identifies outer walls and they are visible. Expand **Path types** to see counts, motion time and net filament per category. Use **Hide** and **Show** to filter the drawing. At least one extrusion category stays visible.
5. Tap the diagonal arrows to enter full screen. On phones in landscape, playback and layer controls move beside the canvas. In **Toolpaths**, the sidebar also holds the four camera presets and the single-layer toggle. Tap the arrows again or press Back to return. On short screens the title and playback controls share the sidebar. On very small windows, scroll outside the canvas to reach the remaining controls. The speed menu offers 0.1×, 0.25×, 0.5×, 1×, 2× and 5×.
6. **Library** links to MakerWorld, Creality Cloud, Printables and Thingiverse. Links open in another app only when tapped. Download an STL or 3MF there, then choose **Import a model**. Check each model’s license before reuse. The eight offline samples below the links work without a connection.
7. In **Library → Online models**, choose a model or tap **Open GitHub link**. Paste an HTTPS file page or raw URL for a public STL, 3MF, G-code or GCO file. Check the source and usage terms, then tap **Download and preview**. Each file and each extracted G-code stream can be up to 32 MiB. Private repositories, token links and redirects are unsupported.

The five featured models come from [NASA 3D Resources](https://github.com/nasa/NASA-3D-Resources). The app checks their pinned size and SHA-256 before parsing. Star a model for offline use. Tap the info icon on a saved or active model in **Online models** to review its source and usage terms. The app does not grant permission to reuse a third-party model or certify it for printing. See [copyright and sources](COPYRIGHT.md).

Choose **Lighthouse** or **Bearing** to inspect individual parts and colors. Try **Wave lamp** for twisting walls or **Chess rook** for travel between the battlements. Both toolpaths are available in the slice comparison picker and are for viewing only. Never send them to a printer.

The [sample generator](tools/build_samples.py) rebuilds the lighthouse and both paths with Python 3.10 or later. To rebuild the colored bearing as well, pass the original [CC0 Bearing.3mf](https://github.com/Ghostkeeper/SlicerTestModels/blob/e1bbc8eec047c2fb604b71f7e4793c3e0189fd6d/3mf/Bearing.3mf) as its only argument.

### Import files

Tap a format card on Home or **Files → Recent files → Import file** to open the system file picker directly. G-code accepts GCODE and GCO, models and favorites accept STL and 3MF, and slice comparison accepts GCODE, GCO and sliced 3MF. Favorites require an unsliced model. Only the selected file needs read access.

Android filters the system picker by MIME type. LayerTrace requests the types for the current entry and checks the file name before reading it. When Android lacks a mapping, the picker also accepts generic binary data. On Honor devices it allows additional text and ZIP labels for G-code and 3MF respectively. Some file managers show unrelated or dimmed entries. Unsupported files cannot be imported.

### Control the canvas

Drag inside a preview to move the camera. Swipe outside the canvas to scroll the page. Pinch over a detail to zoom around the midpoint between your fingers. Move both fingers together to pan. After a pinch, lift both fingers before rotating again. Toolpaths and layer comparison support 35%–2400% zoom and can orbit below the build plate. Camera presets, zoom buttons and Reset move the view smoothly. Touch the canvas to take control before a move finishes. Repeated zoom taps add up. Large previews use a smaller render buffer during motion and restore full detail once the view settles.

### Open a file from another app

Select a single **.gcode**, **.gco**, **.stl** or **.3mf** file in your file manager. Choose **Open with** or **Share**, then **LayerTrace**. The file opens in Preview and follows your existing recent-file preferences. If opening fails, the previous preview stays available.

The sender must grant read access to an Android content URI. Generic binary files can also list LayerTrace. When the URI includes a supported suffix, **Open with** can also match files labeled as text, ZIP or without a type. If the file manager only supplies an opaque ID and an unrelated type, use **Import file** inside the app.

### Follow the nozzle

When a slicer marks separate priming, skirt, brim or tower layers before printing starts, those moves remain available in playback under **Priming**. Layer 1 starts with the first printing layer, including support. A skirt sharing that layer does not change its number. Files without a recognizable printing layer keep their original numbering.

Choose **Toolpaths → Play paths** to follow linear XY moves in file order. Gold marks extrusion, blue marks travel. The upper slider seeks within playback and pauses when dragged. **Rewind** returns to the start of the current range. The lower slider selects a complete layer. Press Play after selecting a layer to start at its first move.

Drag either slider to see the target layer and Z height above your finger. During comparison the hint shows the shared height and its position in the list. Large cumulative previews temporarily reduce rendering resolution while you drag and restore detail on release.

Tap **Full** to play just the selected layer. Switching the range resets progress. **Single layer** and **Cumulative** control visibility independently, so you can keep earlier layers as context. Speed changes and full screen preserve the playback position.

Progress uses distance, with travel shown four times faster than extrusion. The demonstration does not change slicer estimates. Only parsed linear XY moves are animated. Z-only lifts, waits, retractions without XY movement and travel beyond the storage limit are omitted.

### Watch a 3D print grow

Open **3D animation → Play animation** to build up the selected plate in extrusion order. The gold nozzle deposits shaded beads. Blue indicates travel, including recorded Z lifts. Drag to orbit, choose **Pan** to move the view, or pinch to zoom. Use the progress bar or **Go to** to inspect a particular stage. The arrows beside the layer slider step to the start of the previous or next layer, including in full screen. During a lift, **Nozzle Z** can be higher than the layer height shown by the layer controls. Switching tabs pauses playback. Toolpaths and 3D animation retain separate positions, speeds and cameras for the current plate.

The 1× animation compresses the full sequence to 2 minutes 40 seconds. It approximates bead dimensions from available layer heights, line widths and nozzle metadata. Parsed linear XY moves, up to 300,000 travels and 100,000 vertical moves are supported. Arc commands, waits and retractions in place are omitted. See **Print estimates** for the slicer estimate.

### Compare slices

In **Files → Recent files**, tap **Compare slices**. If at least two eligible names are available, tap the first file for A and the second for B, then tap **Compare**. Tap a selected file again to deselect it. This list keeps the newest entry per name, ignoring case, and skips known model-only files.

To pick other files or run **Compare the two sample plates**, choose **Import files or try a sample** below the list. If fewer than two names qualify, the comparison screen opens directly.

Tap **Compare** in an imported slice’s header to place it in A. For the bundled boat, use **Compare slices** below the print details. To choose both files, start from **Recent files**. Tap B and choose **Use file A** to compare two plates in the same sliced 3MF. The plate menus work independently. Temporary comparison imports leave recent history and the original preview unchanged.

**Parameters** shows B minus A. Swap A/B to reverse the comparison. A dash marks a missing value. When the slicer omits filament length, the viewer estimates it from net extrusion.

**Layers** opens at the lowest shared Z in **Top** view. The height list combines both files and excludes separate priming layers. Tap the Z value to preview both matches before jumping. Replacing a plate keeps the closest available height. Swapping A and B keeps the camera and playback position.

- **Top** initially shows one layer. **3D**, **Front** and **Side** show the accumulated paths. Once you switch modes manually, changing the camera keeps your choice. Single-layer mode matches the nearest Z within each file’s range, preferring the lower height on ties. Cumulative mode retains the last completed layer on the shorter side.
- Drag or pinch either canvas, or use **−**, **+** and **Reset** to move both views together. The diagonal arrows in A expand both canvases. Press Back to leave full screen.
- **Play** starts at the selected height. **Replay** at the end starts from the lowest height. Both sides finish drawing before playback moves on, so slower devices may take longer. The six speeds are for inspection only.

### Inspect a slice

Choose **3D animation**, **Finished model** or **Toolpaths** above the canvas. Scroll past playback to inspect path types, printer details and print estimates on the same page. Wide landscape screens put controls alongside the canvas, with shorter mode labels on compact screens. Returning to Toolpaths restores the selected layer and camera. Preview grids use the XY dimensions in `printable_area` or `bed_shape`, with a 250 × 250 mm default when no valid dimensions are available. The grid stays centered on the model. The selected printer and size checks are independent of this reference.

- **Print estimates** separates preparation and model time when the slicer supplies them. Reported totals take priority. An ≈ marks estimates from net extrusion or from filament length, diameter and density. The motion estimate uses linear XY distances and feed rates. It excludes waits, acceleration and Z-only moves. For partial data the viewer shows how many moves could be timed and omits the incomplete time from comparisons.
- **Show travel moves** under the path breakdown or in Settings reveals non-extruding linear XY moves. The viewer keeps up to 300,000 travel moves separately from the extrusion limit. Single-layer and shell modes show travel for the current layer only.
- **Printer** identifies the source of the target printer and separates temperature commands from first-layer presets. The XY area comes from the file or a labeled catalog fallback. Select a printer here or in Settings to compare the declared model and extrusion span with one of 56 local profiles. A span check cannot verify placement, height or print compatibility. Printer and travel preferences stay on this device.

For 3MF files, the viewer reads optional `Metadata/project_settings.config` and `Metadata/slice_info.config` entries up to 2 MiB each. It matches `plate_N.gcode` or `plate_N.gco` by plate number. G-code fields take priority, followed by plate settings and compatible project defaults. Conflicting printer declarations on the slice leave the target unknown. Unsliced assemblies show available project presets below the parts list. Missing or damaged optional settings do not block the preview.

### Preview the finished shape

Open **Finished model** to see the whole selected plate, regardless of playback progress or path filters. Returning to Toolpaths restores the paused position. The source label distinguishes three cases.

- The bundled CC0 3DBenchy uses a 313,326-triangle mesh. Low-memory devices use a simplified model. In 3D animation and cumulative toolpaths, completed surfaces follow the detailed hull once the camera settles. The active extrusion still follows the slice. Top view, single layers, shell mode, path filters, travel display, comparisons and imported files use the original paths.
- A single-plate 3MF can use its embedded model when all three dimensions agree with the slice within tolerance. The app checks the file contents before reusing the model.
- Other slices are reconstructed locally from closed outer walls and linear extrusion paths. Multiple plates are handled separately. The viewer omits marked supports, skirts, brims and wipe towers where possible. Shared vertices and smooth normals reduce faceting on curved surfaces. The bounded grid approximates thin walls, small holes and heights. Dimensions are estimates. The preview cannot be exported as a printable mesh.

Choose **Rotate** or **Pan** for one-finger drags. Two fingers pan and pinch in either mode. Use the zoom buttons for 35% to 1200% magnification. **Reset** restores framing without reloading geometry. These controls also work on STL and unsliced 3MF files. Their reference grid follows the model and is excluded from part selection, measurements and face counts.

### Inspect an assembly

For a 3MF model with project data, switch between **Parts & size** and **Printer** in the landscape sidebar. Tapping a part on the model returns to the parts list without moving the camera.

Open **Library → Colored assembly** or import an unsliced 3MF. The X, Y and Z dimensions describe the complete model in millimeters. Tap a visible part in the preview or select an entry under **Assembly parts** to see its bounding box, dimensions, box center, triangle count and color. Repeated instances have separate entries even when they share an object ID. The measurements use the assembled coordinates and stay fixed as you rotate the camera.

You can also select parts in full screen. Tap empty space or the selection label to clear the box. STL files show overall dimensions only.

Use **Settings → Language** to choose English, Simplified Chinese, Traditional Chinese or the system default. English is the fallback language. Android 13 and newer also offer a system app-language setting.

## Formats and limits

| Input | What you can inspect |
| --- | --- |
| G-code, GCO | Linear G0/G1 extrusion paths, layers and selected slicer metadata |
| Sliced 3MF | Embedded G-code, with a plate selector for multi-plate archives |
| Unsliced 3MF | Meshes, component references, assembly transforms and some object-level colors |
| STL | ASCII and binary triangles, interpreted in millimeters |

The file limit is 32 MiB. Each G-code input is limited to 32 MiB, 800,000 extrusion segments and 6,000 layers. A 3MF can contain up to 100 model files with 100 MiB of uncompressed model XML in total. Imported meshes are limited to 1,250,000 triangles.

For imported slices of 512 KiB or more, the progress bar tracks uncompressed G-code bytes read for the selected plate. Tap **Cancel** or press Back while the percentage is visible to keep the previous preview and recent files unchanged. This also works when choosing a file for comparison. Once reading finishes, the app prepares the preview.

The viewer skips G2/G3/G5 curves and displays a warning. For Bambu Studio projects, the viewer hides modifier and negative parts when the project lists the same component IDs in the same order as the assembly. It keeps normal instances of reused meshes. Reopen an affected favorite to refresh its thumbnail. Boolean cutouts, textures, per-face painting and multi-tool behavior are not simulated.

## Recent files and favorites

Recent files show the last open date. Favorites keep the date you saved the model, even after reopening it. Older entries without a recorded date show file size. Touch and hold an entry in **Files → Recent files** to remove it after confirmation.

**Files → Recent files** shows up to 30 items, with the eight most recent on Home. On wide tablets, a short history sits below the import buttons. At four entries, the buttons move above the sample and the full right column is available for recent files.

Tap **Resume preview** on Home, in Library or in either Files list to keep the current camera and playback position. Back takes you to the list you opened the preview from. Home, Library, Recent files and Favorites each keep their scroll position during the session.

In a sliced 3MF, use **Print plate** to switch plates without changing the preview mode. The last eight plates you visited in the current file each keep their view and playback controls. Playback resumes paused. Importing a new file starts a fresh preview.

By default, file references last only for the current session. Enable **Settings → Keep recent files** to save private copies of subsequent imports. Opening a saved item moves it to the top. If you edit the original, import it again to read the new content.

For STL and unsliced 3MF models, tap the star in Preview or choose **Files → Favorites → Import model**. Favorites include a thumbnail and a local copy. Identical files share storage even when renamed. You can remove an item or clear recent files after confirmation. Turning history off clears recent entries and their copies while preserving favorites. Removing a favorite leaves any recent copy in place.

## Help and privacy

Use **Settings → Help** for file selection, favorites, playback and comparison tips. **Settings → About** shows the installed version, license notices and local storage policy.

LayerTrace has no accounts, ads, analytics or printer connection. Android grants network access for update checks and optional HTTPS downloads. Browsing the catalog uses local thumbnails. Featured files use `api.github.com` by object ID. Retry switches between the GitHub API and the pinned file on `raw.githubusercontent.com`. Other public links use only the raw file host. GitHub sees the requested path and your IP address. External links open in another app. LayerTrace does not upload local files or save a history of pasted URLs.

Local imports use Android read grants. Temporary import files are deleted after parsing. With history off, the active online file stays in private cache for plate switching and saving, until replaced or the viewer closes. Startup cleans up interrupted imports. Enabling **Keep recent files** stores copies of later imports. Saved copies and thumbnails are private and excluded from Android backup. Uninstalling removes them.

## Build and test

Open the repository root in Android Studio. Use JDK 17 or a compatible bundled JBR, Android SDK Platform 37, Build Tools 36.0.0, NDK 30.0.16248370 and CMake 3.31.6. Configure the SDK with Android Studio, `ANDROID_HOME` or an untracked `local.properties`. The first build downloads dependencies.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

On Windows use `.\gradlew.bat` instead of `./gradlew`. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The application ID is `com.layerview.local`.

The standard tests use fixtures in the repository. Additional regression tests run when `LAYERTRACE_SAMPLES` points to a directory containing the original Top_plate G-code and Organizer_drawers.3mf fixtures. These files are not distributed here. Use `--rerun-tasks` after changing local fixtures.

For 3D testing use a physical device or a hardware-accelerated emulator. On the Android 15 x86_64 emulator used for development, SwiftShader exited while loading a 3D scene. Host GPU rendering worked.

## Translations

English resources live in [values/strings.xml](app/src/main/res/values/strings.xml). Add a matching `values-b+<language>` directory, register the BCP 47 tag in [locales_config.xml](app/src/main/res/xml/locales_config.xml) and add its native name to the language menu. Keep numbered placeholders and supply plural forms for the target language. Run the tests and check the home and preview screens on a small display.

Please use English commit messages and describe user-facing changes in both English and Chinese under the same heading in [CHANGELOG.md](CHANGELOG.md).

## License

Original Android project files are licensed under the [Apache License 2.0](LICENSE). The 3DBenchy model by Daniel Norée for Creative Tools is available under [CC0 1.0 Universal](https://www.3dbenchy.com/license/). The bundled toolpath is a viewer sample only. See [COPYRIGHT.md](COPYRIGHT.md) and [NOTICE](NOTICE).
