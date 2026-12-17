# Changelog · 更新日志

## 1.0.0 (4) · 2026-12-17 · First release / 首个正式版

### English

- Open G-code, GCO, STL and 3MF files offline, or explore eight built-in examples.
- Watch a print in 3D, inspect individual layers and compare two slices at the same Z height.
- Rotate and measure models, select parts in a 3MF assembly and save models to Favorites.
- Choose English, Simplified Chinese or Traditional Chinese. Check for updates under **Settings → About**.

### 简体中文

- 支持离线打开 G-code、GCO、STL 和 3MF 文件，内置 8 个样例。
- 可观看立体打印动画、逐层检查走线，按相同的 Z 高度对比两份切片。
- 支持旋转模型、查看尺寸、点选 3MF 装配部件和收藏模型。
- 支持简体中文、繁体中文和英文，可在「设置 → 关于」检查更新。

## 0.1.2 (3) · 2026-12-17

### English

- Check for updates manually or on the first launch each day. Skip a version or open the download in your browser.

### 简体中文

- 支持每天首次启动时自动检查更新，也可手动检查、忽略指定版本或在浏览器中下载新版。

## 0.1.1 (2) · 2026-12-16

### English

- Added **Settings → Contact the author**. It opens the website’s contact section in the app language. **About** now shows the build number alongside the version.
- Fixed Bambu Studio 3MF previews obscured by modifier boxes. The viewer now checks each component occurrence, keeps real parts that share geometry with cutters, and refreshes affected favorite thumbnails on reopen.
- Preview grids use the file’s declared width and depth, or 250 × 250 mm when unavailable. The model stays in focus regardless of plate size.
- Matched HarmonyOS 1.0.4 limits. Files and individual G-code streams support up to 32 MiB each, with up to 6,000 layers and 1,250,000 imported triangles. Up to 100 model files share a 100 MiB uncompressed XML budget in a 3MF. The parser streams each model without the previous 16 MiB per-model cap.
- Smoothed reconstructed G-code surfaces with shared vertices and normals. Higher detail is available on devices with enough memory. Toolpaths and layer playback are unchanged.
- Import now opens the system picker directly without a folder selection step. Added compatibility for G-code and 3MF files dimmed on Honor devices. Open with also recognizes supported content URI suffixes when file managers omit or mislabel the type.
- Kept the Library tabs visible while scrolling. Each list remembers its position. Current and saved cards still provide access to the model source and usage terms.
- Adjusted the link sheet for small screens and landscape keyboards. Cancelling a download now requests disconnection immediately, and file verification runs while the data arrives.
- Added optional HTTPS previews from public GitHub file links and five NASA 3D Resources entries. Review the source and usage terms before downloading. Featured downloads include integrity checks. Local files still work offline.
- Added download progress, cancellation and retry. Updated privacy information, third-party credits and the scope of the app license.
- Made room for the progress slider and motion details on short phones. Added layer stepping to portrait full-screen animation and matching arrow buttons in Toolpaths and Compare.
- Dragging a slider shows the target layer and height. Large cumulative views use a smaller render buffer while dragging. Switching to single-layer playback now follows the visible frame when rendering lags behind playback.
- Resume the current preview from Library, Favorites, Recent files or Home. Back returns to the original list and scroll position. Favorite thumbnails now use a small in-memory cache.
- Added a shared print plate picker for Preview and Compare. Switching plates keeps the preview mode and restores view and playback settings for the last eight plates of the current file.
- Sized the portrait canvas using the measured header on the first layout pass to keep controls from shifting as the preview opens.
- Added full-screen slice comparison with synchronized zoom and reset. Top view starts on a single layer, and the other views default to cumulative paths until you choose a mode.
- Comparison playback now starts at the selected height and waits for both canvases to finish each step. Changing plates selects the nearest available height, and swapping A/B keeps the playback position.
- Kept separate priming passes in playback and excluded them from printed layer numbers, height lookup and slice comparison. Animation and finished models now respect the declared first-layer height.
- Added layer and Z shortcuts to Go to. Shared Z lookup previews the matching layer in A and B. Compact landscape controls leave more room for both canvases.
- Pinch to zoom around the midpoint between your fingers in animation, toolpaths, models and synchronized slice comparison.
- Adjusted the preview to leave room for playback on phones. Short landscape windows move the title into the sidebar. The play icon animates into pause, and starting toolpath playback keeps the canvas height steady.
- Layer numbers, path counts and motion labels now follow the same displayed frame during playback.
- Reduced nozzle size and stroke weight in animation and toolpath playback. Toolpaths now use the slicer's wall width and layer height when available.
- Removed rectangular shadows beside rounded cards during tab transitions. The Library keeps two columns on narrow phones, reuses thumbnails and restores the scroll position after previewing a sample.
- Added four offline examples. Inspect individual parts in Lighthouse and Bearing, or play and compare Wave lamp and Chess rook.
- Added smooth camera presets, zoom and reset. Touch the canvas to interrupt a move. Full-screen transitions reuse the same renderer and keep playback controls clear of the moving canvas.
- Updated tab transitions, press feedback, slider thumbs and loading cards. Home and Library have floating titles. Narrow screens use more compact import cards and sample controls.
- Reworked Help, About, the empty preview, layer navigation and removal confirmations. Added help for file filtering, model downloads and local copies.
- Select two recent slices in tap order to compare A and B. The list skips known model-only files and shows the latest entry per name. Touch and hold a recent file to remove it.
- Track open and favorite dates separately. Older entries without dates retain their size labels.
- Switch between parts and printer details for 3MF projects in landscape. Selecting a part brings its dimensions into view without resetting the camera. The loading indicator now waits for fresh surface frames.
- Matched the HarmonyOS home layout, viewer toolbar, floating navigation and favorites grid. Preview now groups playback, printer information and print estimates in a single scrollable page. Settings has inline brand and model selectors and a language menu.
- Added a reference grid to STL and unsliced 3MF previews. It stays out of measurements and part picking. Full-screen toolpaths use separate playback and layer cards on phones.

- Fixed the page scrolling during canvas drags. Model selection keeps the viewport in place. Pinching no longer hands rotation to the remaining finger. Toolpaths can rotate below the plate and zoom up to 24×. Model zoom now reaches 12×.
- Restored the model website directory and download import card alongside offline samples. Links launch the system browser or an associated app.
- Smoothed navigation, section transitions, press feedback and expanding path details. Large slices temporarily lower their render resolution during camera movement.
- Read 3MF project settings and plate-specific printer, material and nozzle data. Added source labels, printer conflict warnings, separate temperature commands and presets, and more fields in slice comparisons.
- Added preparation and model time, motion timing coverage and approximate filament totals when the slicer omits them. Estimated values are marked with ≈.
- Changing the app language keeps the current preview mode, camera and separate animation and toolpath positions. Opening a new document starts a fresh preview.
- Moved playback and layer controls beside the full-screen canvas on short landscape screens. Added layer stepping to animation, kept the current layer beside progress, and split the Go to sheet into two columns in landscape so you can review the match while typing.
- Toolpath presets now restore their own framing so the top view fits the entire boat. Added contact shading to model previews on supported devices.
- Improved the bundled 3DBenchy across all three preview modes. The finished model preserves smooth normals and hull lettering. Animation and cumulative toolpaths shade completed surfaces while keeping the active extrusion visible. Low-memory devices keep the compact preview.
- Slices now open in 3D animation. The file name, target printer, comparison action and plate selector sit above three preview modes. Scroll to Statistics and Printer below the controls. On wide screens the controls sit beside the canvas.
- Added a floating five-tab bar with a sliding selection indicator and press feedback. Tap the active tab to scroll to the top. Home groups recent files and adapts the sample and import cards to the available width.
- Toolpaths now use the HarmonyOS colors for corresponding categories. Expand Path types to see each category’s time, segment count and filament use, then hide or show it. The layer card shows Z height, moves and extrusions.
- Full screen shows the current mode and file name. Model previews show a labeled favorite button and bring part details into view after a selection.
- Sped up large G-code imports by separating motion commands from metadata parsing. The progress panel now shows the file name and lets you cancel while reading, including when comparing slices.
- Open or share a single G-code, GCO, 3MF or STL file from an Android file manager. If read access is missing, the error dialog offers the system file picker.
- Large slices now show reading progress and a separate message while the preview is being prepared.
- Resume an active preview directly from its recent row on Home. On wide landscape screens, the sample and recent files scroll independently. On larger screens with four or more entries, import controls move under the sample.
- Added slice comparison from Preview and Recent files. Compare parameters and signed differences across files or plates, then inspect both toolpaths with a shared Z slider, camera and playback controls.
- Added 3D print animation with a moving nozzle, layer-by-layer deposition, travel and Z lifts. Scrub, jump to a layer, change speed or rotate the view in full screen. The animation remembers its own position and speed.
- Added a finished view for the selected plate with labeled geometry sources, dimensional checks for embedded 3MF models, and local reconstruction from contours or extrusion paths. Added orbit, pan, zoom and reset controls for all model views.
- Added continuous toolpath playback with a moving nozzle, active segment highlight, scrubbing, rewind and replay. Watch the full slice or a selected layer at six speeds. Switch between single-layer and cumulative views without losing progress.
- Added Toolpaths, Statistics and Printer tabs with a rotating reference grid, XYZ guide, optional travel moves, motion and filament breakdowns, and slicer estimates.
- Added 56 offline printer profiles for target and XY span checks. Redesigned Settings with local help, language selection and version information. Added sample cards to Library and a shortcut to resume the current preview on Home.
- Inspect model dimensions along X, Y and Z. In unsliced 3MF files, select a part in the viewport or list to see its bounding box, size, center, triangle count and color. Selection follows the model in full screen.
- Save STL and unsliced 3MF models to Favorites with thumbnail previews. Files with identical content share one private copy.
- Recent files remain session-only by default. Enable **Keep recent files** for up to 30 local copies across restarts. Confirm before removing or clearing entries. Clearing history preserves favorites and original files.
- Added full-screen toolpath and mesh previews, with side-by-side playback and layer controls on wide displays. Switching layouts keeps the selected layer and camera angle. Mesh framing adapts to portrait and landscape viewports.
- Jump to the nearest layer by Z height, preview the match and select one of six playback speeds. The renderer skips intermediate drag requests when a frame is still in progress.
- Inspect the outer walls of earlier layers while keeping the current layer detailed. Path filters now show counts and keep at least one available category visible.
- Aligned Home and the five-tab navigation with the HarmonyOS edition. Added an offline sample library.
- Added top, orbit, front and side views, zoom buttons, layer lookup, playback speed controls and a collapsible path filter.
- Choose English, Simplified Chinese, Traditional Chinese or the system default from the globe menu. English is the fallback language. Android 13 and newer also expose these options in system settings.
- Localized the app name, controls, layer descriptions, counts, measurements and import errors. File names and slicer metadata stay in their original form.
- View the app license and third-party credits under **Settings → About**.

### 简体中文

- 新增「设置 → 联系作者」，点击后在浏览器打开对应语言的网站联系区。「关于」同时显示版本号和构建号。
- 修复拓竹 3MF 中的修改器方块遮挡模型的问题。按装配顺序区分实体、修改器和负体积，保留与切孔工具共用网格的实体部件。重新打开受影响的收藏时会刷新缩略图。
- 预览底板使用文件声明的宽度和深度，缺少有效尺寸时默认 250 × 250 毫米。视角按模型大小取景。
- 与鸿蒙版 1.0.4 统一限制。单个导入文件及单份 G-code 均不超过 32 MiB，最多 6000 层、125 万个导入三角面。3MF 最多包含 100 个模型文件，解压后模型 XML 合计不超过 100 MiB。改为流式解析，取消单个模型 XML 的 16 MiB 限制。
- 优化 G-code 成品预览，使用共享顶点和平滑法线减少曲面棱角。内存允许时提高重建精度，保留原始走线和逐层动画。
- 导入直接进入系统文件管理器，移除文件夹筛选步骤。针对荣耀设备上 G-code 和 3MF 置灰的问题调整类型匹配。文件管理器未提供类型或类型有误时，「打开方式」也可通过内容 URI 中的文件后缀匹配层迹工坊。
- 资源页滚动时保留顶部页签，两份列表各自记住位置。当前预览和已保存的模型卡片仍可查看来源与使用指南。
- 优化小屏和横屏键盘下的链接输入布局。取消下载时立即请求断开连接，下载过程中同步计算校验值。
- 新增可选的在线模型预览，支持公开 GitHub 文件链接与五项 NASA 三维资源。下载前可查看来源及使用条款，精选文件会核验完整性。本地文件仍可离线查看。
- 新增下载进度、取消和重试，更新隐私说明、第三方署名和应用许可范围。
- 小屏预览为进度条和走线信息留出空间，竖屏全屏动画补齐选层滑块。动画、走线和对比统一使用左右箭头逐层切换。
- 拖动滑块时显示目标层号和高度，大型切片累计预览在拖动期间降低绘制分辨率。绘制落后于播放进度时，切换到本层播放会选中画面中实际显示的层。
- 首页、资源、最近打开和我的收藏均可继续当前预览。返回时保留原列表位置，收藏缩略图使用小容量内存缓存。
- 预览和切片对比共用打印盘选择器。换盘保留预览模式，当前文件最近查看的 8 个打印盘分别记住视角和播放设置。
- 竖屏画布首次布局时就按实测标题栏高度分配空间，减少打开预览时工具栏跳动。
- 逐层对比支持双画布全屏、同步缩放和复位。俯视默认显示单层，其他视角默认累计显示，手动选择后切换视角会保留设置。
- 对比播放从选定高度开始，两幅画布都画完后再前进。换盘时定位到最接近的高度，交换 A/B 保留播放位置。
- 播放保留单独的前置引料走线，打印层号、高度定位和切片对比从实际打印首层开始。立体动画和成品预览优先采用切片声明的首层高度。
- 定位面板增加层号和 Z 高度快捷入口。逐层对比可在跳转前预览两侧匹配的层号和高度。短横屏下合并工具栏，为两幅画布留出空间。
- 立体动画、走线、模型和逐层对比都支持围绕双指中点缩放，放大细节时可同步平移。
- 竖屏预览为播放控件留出空间，短横屏把标题移入侧栏。播放与暂停图标平滑切换，开始播放走线时画布高度保持稳定。
- 播放时，层号、走线数量和动作标签跟随画布实际显示的帧更新。
- 缩小立体动画和走线播放中的喷头，调细料线和高亮。走线视图优先使用切片提供的外墙线宽和层高。
- 去掉切换页签时圆角卡片两侧的矩形阴影。资源页在窄屏手机上保留双列，预览样例后返回时复用缩略图并保留滚动位置。
- 新增四个离线样例。海岸灯塔和行星轴承可点选零件，流光灯罩和城堡棋子可逐层播放和对比。
- 切换视角、缩放与复位加入过渡动画，触碰画布可立即接管。进出全屏沿用同一画布，播放控件错开入场。
- 优化页签过渡、按压反馈、滑块和加载卡片。首页和资源页使用悬浮标题，窄屏收紧导入卡片与小船操作区。
- 调整帮助、关于、空预览、定位面板和移除确认框，新增文件筛选、下载模型和本机副本的帮助内容。
- 在最近打开里依次点选 A、B 两份切片即可对比。候选列表排除已确认的纯模型，同名文件只显示最新一份。长按最近文件可移除单条记录。
- 分别记录上次打开日期和收藏日期。缺少日期的旧记录继续显示文件大小。
- 3MF 工程横屏支持切换部件与设备信息，点选部件可查看尺寸并保留视角。模型加载提示会等待画布更新后再消失。
- 按鸿蒙版调整首页、画布工具栏、悬浮底栏和收藏网格。预览页可连续滚动查看播放控件、设备信息与打印预估。在设置内选择品牌、型号和界面语言。
- STL 和未切片的 3MF 预览增加参考网格，不影响测量和部件选择。手机竖屏全屏走线将播放与选层分成两张卡片。

- 修复拖动画布时整页滚动的问题，点选部件保持画布位置，双指缩放后抬起一指不会误旋转。走线可从底板下方观察，最高放大 24 倍，模型最高放大 12 倍。
- 资源页新增模型网站导航和已下载模型导入入口，保留离线样例。链接交给系统浏览器或关联应用打开。
- 优化导航、页签切换、按压反馈和走线详情展开动画。拖动大型切片时临时降低绘制分辨率。
- 支持读取 3MF 工程及当前打印盘的机型、耗材与喷嘴参数。设备页标注识别来源、提示型号冲突，区分温度指令和预设。切片对比增加外墙线宽、丝径、密度和成型范围等字段。
- 总预估新增准备时间、模型耗时和移动估时覆盖率。切片器未提供完整用量时，按可用参数推算耗材并标记 ≈。
- 修复切换应用语言会重置预览的问题。切换后保留当前模式、视角以及动画和走线各自的进度，打开其他文件时重新开始。
- 手机横屏全屏预览时，播放和选层控件移到画布右侧。动画新增逐层前进和后退，进度旁显示当前层。定位改用底部面板，横屏下分两栏显示输入框和匹配结果。
- 切换走线视角时恢复该视角的默认缩放，俯视可看到完整船身。支持的设备在模型预览中增加接触阴影。
- 改进内置小船的三种预览。成品预览保留平滑曲面和船尾刻字，立体动画和累积走线为已打印区域补上光影和层纹，当前挤出仍按切片绘制。低内存设备保留简化预览。
- 切片默认进入立体动画。文件名、目标打印机、对比和选盘入口放在三种预览模式上方，向下滚动可查看统计与设备。宽横屏将控件放在画布右侧。
- 底部五栏增加浮动背景、滑动选中效果和按压反馈，再点当前页签可回到顶部。首页最近文件合并为分隔列表，样例和导入卡片根据屏幕宽度排列。
- 走线采用鸿蒙版对应分类的颜色。展开「走线类型」可逐项查看耗时、段数和用料，单独显示或隐藏。选层卡片显示 Z 高度、移动与挤出段数。
- 全屏显示当前模式和文件名。模型预览显示收藏状态文字，点选部件后自动滚动到详情。
- 分开处理移动指令和切片元数据，缩短大文件解析时间。读取进度面板显示文件名，导入和切片对比时都可在读取阶段取消。
- 支持从 Android 文件管理器直接打开或分享单个 G-code、GCO、3MF 或 STL 文件。读取权限不足时，可从提示框直接进入系统文件选择器。
- 大切片显示读取进度，读完后单独提示正在生成预览。
- 首页可从最近记录直接继续当前预览。横屏宽窗口的小船和最近文件可分别滚动。空间充足且记录达到四条时，导入按钮移到小船下方，右栏专门显示最近文件。
- 预览页与最近打开新增切片对比。可对比两份文件或同一 3MF 的不同打印盘，查看参数和差值，并按 Z 高度同步拖动、播放和调整视角。
- 新增立体打印动画，按挤出顺序生成三维料道，显示喷嘴空驶和升降。支持回拖、定位、倍速和全屏旋转，动画与走线分别保留播放位置和速度。
- 新增「成品」页签，按当前盘显示并标注模型来源。单盘 3MF 核对尺寸后可使用包内模型，其余切片按轮廓或挤出路径重建。三维视图支持旋转、平移、百分比缩放和复位。
- 新增逐段走线演示、移动喷嘴和当前路径高亮，支持拖动进度、回到开头与重播。全程或本层均可选择六档倍速，切换单层和累计显示时保留进度。
- 切片预览新增走线、统计和设备页签，支持随视角转动的参考网格、XYZ 标记和空驶路径，分类型查看移动时间、净挤出及切片器预估。
- 新增 56 款离线设备配置，可核对目标机型与 XY 挤出跨度。设置页重新分组，补充离线帮助和版本信息。资源页改为样例卡片，首页可继续当前预览。
- 模型预览分轴显示宽度、深度和高度。未切片 3MF 支持在画布或列表中点选装配部件，查看包围框、尺寸、中心坐标、三角面数和颜色。全屏时保留选择。
- 新增「我的收藏」，支持保存 STL 和未切片 3MF 模型及缩略图。文件内容相同时共用一份本机副本。
- 最近记录默认仅在本次会话保留。开启「保留最近文件」可跨重启保存最多 30 份副本。移除或清空前需确认，清空最近记录不影响原文件和收藏。
- 走线与三维模型可全屏查看，宽屏全屏时播放和选层控件并排显示。切换布局保留所选层和视角，模型取景随画布宽高比调整。
- 支持按 Z 高度预览并定位到最近的打印层，播放速度可直接选择六档。快速拖动时优先完成当前帧并跳过中间请求。
- 新增外壳模式，保留当前层细节并仅显示之前各层的外墙。走线筛选显示分类段数，并保留至少一种文件中存在的类别。
- 首页和五项底栏采用与鸿蒙版一致的布局。新增离线样例资源。
- 新增俯视、立体、正面、侧面四种视角，以及缩放按钮、层号定位、播放倍速和可折叠的走线筛选。
- 点击地球图标，可选择英语、简体中文、繁體中文或跟随系统。未匹配到支持的语言时使用英文。Android 13 及以上也可通过系统设置切换。
- 应用名、控件、打印层说明、数量、尺寸和导入错误支持多语言。文件名与切片器元数据保留原文。
- 可在「设置 → 关于」查看应用许可和第三方署名。

## 0.1.0 (1) · 2026-12-15

### English

- Open G-code, GCO, STL and 3MF files in a read-only viewer. Explore the bundled 3DBenchy sample without granting file access.
- Inspect individual or cumulative layers, play a layer sequence, filter path types and switch between print plates.
- Improved lighting and framing so shaded surfaces and recesses are easier to see.

### 简体中文

- 只读打开 G-code、GCO、STL 和 3MF。内置 3DBenchy 小船样例，无需授予文件访问权限即可体验。
- 支持单层和累计查看、逐层播放、走线类型筛选及多打印盘切换。
- 调整模型预览的光照和初始取景，让背光面与凹槽更清晰。
