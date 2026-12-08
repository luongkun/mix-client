# HANDOFF — Mix Client

> Cập nhật: **08/12/2026** · Trạng thái: **Forge-only** — loader Fabric/Ornithe đã bị loại bỏ khỏi source.
> **08/12/2026 — Linux:** hoàn thiện phần port Linux còn dở: data dir XDG khớp giữa
> Electron/Java, natives theo platform/arch, credential qua Secret Service
> (`secret-tool`), đóng gói AppImage/deb (`npm run dist:linux`), sửa
> `MixinLinuxKeycodes` (invoker-interface không chạy trên Mixin 0.7.11), các kỳ
> vọng smoke cũ (Spotify rework, wardrobe search), mock test thiếu export mới,
> và `afterPack.cjs` bị `.gitignore` nuốt. Đã kiểm chứng trên Linux: Node
> regression 184/184, Java `regressionTest`, full smoke matrix
> Plain/Forge/OptiFine PASS, AppImage+deb đóng gói và khởi động được. Chi tiết
> ở mục Linux trong `README.md`.
> Client: **1.8.13 (Forge)** · Launcher Electron (source & bản đang cài): **1.9.21** · Minecraft: **1.8.9 Forge (Java 8)**.
>
> **07/12/2026 — bỏ loader Fabric.** `mixclient-ornithe/`, `electron/fabric-vulkan.js`,
> `tools/ornithe-selfcheck.mjs`, `tools/regression/fabric-vulkan.test.mjs` và
> `tools/bootstrap-ornithe-jdk.ps1` đã được xoá. Launcher chỉ còn `forge`; profile
> hoặc config cũ lưu `loader: 'fabric'` được tự quy về `forge` thay vì bị từ chối.
> Phần **mục 0** bên dưới mô tả giai đoạn Ornithe/Fabric và được giữ lại như
> lịch sử — không dùng làm mô tả source hiện tại. Phần **nhận diện** JAR Fabric
> (`fabric.mod.json`) vẫn còn trong `mods.js` / `mod-compatibility.js` để báo
> "mod này không load được dưới Forge".

## 0. Hiện tại — Ornithe/Fabric, Argentum/OpenGL, Liquid Glass 2.0 & Modrinth (05/12/2026) — **LỊCH SỬ, đã bỏ**

> Mục này ghi lại giai đoạn Ornithe/Fabric. Loader đó đã bị loại bỏ ngày
> 07/12/2026; xem banner đầu file. Giữ lại để tra cứu quyết định cũ, không dùng
> làm mô tả source hiện tại.

Đọc [README.md](README.md) trước. Các mục bên dưới giữ lịch sử 01–04/12;
thông tin trong mục này có ưu tiên khi có mâu thuẫn.

### Cập nhật mới nhất (05/12/2026 — phiên tối)

1. **Loader Ornithe/Fabric 1.8.9 đã hoàn thành; renderer hiện là Argentum 1.1.0 (OpenGL/Sodium/Celeritas).**
   - Đã xóa loader OptiFine thường (`optifine`) khỏi Launcher; cấu hình cũ tự migrate sạch về `forge`.
   - Hai loader hiện tại:
     - **`forge`**: chạy đầy đủ Mix Client `1.8.13` + OptiFine (dạng Forge mod) + Forge 1.8.9 mods trên Java 8 (`mods/`).
     - **`fabric`**: chạy **OrnitheMC + Fabric Loader `0.20.1`** (`KnotClient`, Calamus Intermediary Gen2) + **Argentum `1.1.0`** cùng managed runtime mods (SHA-512 pinned) trên **Eclipse Temurin Java 25** tại `%APPDATA%\.mixclient\fabric-vulkan\runtime\java25`.
   - Launcher quản lý runtime riêng và cô lập user mods sang `mods-fabric/` qua `-Dfabric.modsFolder`; Modrinth lọc `1.8.9 Forge` hoặc `1.8.9 Fabric/Ornithe` theo loader.
   - Tên module `fabric-vulkan.js` và data path `fabric-vulkan` được giữ nguyên để tương thích với cài đặt hiện có.
   - **Kiểm thử stack ban đầu (04/12):** Luka Vulkan/Astatine đã khởi chạy Minecraft 1.8.9 tới `OpenAL initialized`, `Sound engine started`, `Created: 512x512 textures-atlas`; đây là bằng chứng lịch sử trước khi chuyển renderer sang Argentum/OpenGL.
2. **Nâng cấp UI/UX Launcher `1.9.21` & In-Game `1.8.13` + Hardening:**
   - Sửa 13 lỗi Cao + Trung bình (#1–#13), ghim SHA-1 cho thư viện Forge 1.8.9 legacy, tối ưu `backups.js`, dọn/nén font launcher, sửa lỗi packaged updater `Invalid update path: app.asar` (tách `assertRelativePath` thuần lexical trong `safe-files.js`).
   - Tích hợp **Modrinth Search & Install** (`modrinth.js`, `ModsView.tsx`), **Electron System Tray** (`tray.js`), và **Accent Theme Sync** (6 theme đồng bộ Launcher → `-Dmixclient.accent` → `ColorManager.java`).
   - Nâng cấp Liquid Glass 2.0 toàn bộ giao diện in-game (`MainScene`, `BackgroundScene`, `GuiModMenu`, `HomeCategory`, `ModuleCategory`, `CompSearchBox`, `CompToggleButton`, `CompSlider`, `HUDMod`, `SimpleHUDMod`, `GuiEditHUD`, `Notification`, `ModMenuTheme.onPrimary()`).
   - Sửa lỗi **scroll tràn preview** trong Cosmetics & Screenshot (`NanoVGManager.intersectScissor`, `CosmeticsPreviewRenderer`, `ScreenshotCategory`, `CosmeticsCategory`) và căn lại thanh tab Cosmetics (`TAB_GAP = 14F`, hiển thị thoáng 7–8 tab đầu, tách nút mũi tên trái/phải ra ngoài vùng tab, cuộn mượt `tabScrollAnim`, giữ vị trí tab khi chọn).
3. **Kết quả kiểm thử & đồng bộ bản đang cài (`C:\Users\lucif\AppData\Local\Programs\MixClient`):**
   - Node Regression (`npm run test:regression`): **184/184 PASS** (gồm `fabric-vulkan.test.mjs`, `modrinth.test.mjs`, `updates.test.mjs`, `launcher.test.mjs`...).
   - Electron E2E (`node tools/regression/electron-launch-center.mjs`): **PASS** cả 3 suite (`Launch Center`, `Server`, `Profile`).
   - Java Regression & Build (`./gradlew regressionTest dist --offline --no-parallel --max-workers=1`): **68/68 PASS** (`Credential 11`, `Hardening 32`, `Profile 14`, `Event 11`).
   - Đã đóng gói `win-unpacked` mới và đồng bộ khớp SHA-256 `MixClient.exe`, `resources\app.asar` (`1.9.21`) và `resources\dist\MixClient*.jar` (`1.8.13`) vào `C:\Users\lucif\AppData\Local\Programs\MixClient`. (Chưa push git remote và chưa publish GitHub release.)
4. **Bước 2: Port giao diện và module sang Ornithe/Fabric (renderer hiện tại: Argentum/OpenGL).**
   - **Kiến trúc hiện tại:** Forge và Fabric có UI riêng. Forge dùng lại các màn hình NanoVG của bản trước khi gộp; các thay đổi giao diện Fabric nằm trong `mixclient-ornithe/`.
   - **Pha 2.1 (xong 04/12/2026):** subproject Gradle Ornithe `mixclient-ornithe/` build được jar, mixin MCP `stable_22` chạy trên Calamus Gen2, `shared` nối vào cả hai build, launcher nạp jar tự động.
   - **Pha 2.2 + Pha 2.3 (xong 05/12/2026):**
     - **Đồng bộ Launcher → Ornithe/Fabric:** `fabric-vulkan.js` + `main.js` truyền `-Dmixclient.profile` và `-Dmixclient.accent` (cả 6 Accent Theme: `silver`, `cobalt`, `emerald`, `amethyst`, `crimson`, `amber`). Cấu hình lưu theo từng profile tại `<gameDir>/mixclient/ornithe/profiles/<profile>.properties` (tự migrate `lite.properties` cũ).
     - **Nâng cấp `UiRenderer` / `GlCompatUiRenderer` + Font Atlas `MiSans` mịn (`GlFontRenderer`):**
       - Đóng gói sẵn `MiSans-Medium.ttf` & `MiSans-Demibold.ttf` (bản nén ~95 KB/file) và bake thành `DynamicTexture` 2× oversampled + `GL_LINEAR` (3 cỡ: `title`, `regular`, `small`) chạy thuần trên `Tessellator` — chữ mịn đẹp tương đương NanoVG và chạy trên renderer Argentum/OpenGL, không phụ thuộc NanoVG.
       - Hỗ trợ `roundedRect`, `roundedOutline`, `glassCard` (hỗ trợ chỉnh `opacity`), `hGradient`, và `pushScissor` / `popScissor` lồng nhau.
     - **21 module thật trên 9 Mixin (`MixinMinecraft`, `MixinGuiIngame`, `MixinGuiMainMenu`, `MixinEntityRenderer`, `MixinItemRenderer`, `MixinRendererLivingEntity`, `MixinMovementInputFromOptions`, `MixinEntityPlayer`, `MixinWorld`):**
       - 11 HUD widget kéo thả được: `Watermark (SODIUM)`, `FPS Counter`, `Coordinates (XYZ + hướng la bàn)`, `CPS Counter (LMB | RMB thật)`, `Ping Display`, `Combo & Reach`, `Clock`, `Keystrokes (WASD + LMB/RMB + Space)`, `Sprint Status`, `Armor Status (giáp + vũ khí kèm thanh độ bền)`, `Potion Status (tên hiệu ứng + cấp độ + thời gian)`.
       - 10 PvP/Utility mod: `ToggleSprint`, `Freelook (giữ phím xoay camera 360°)`, `OldAnimations (1.7 blockhit + cần câu + swing khi đỡ/ăn)`, `HitColor (nháy màu tùy chọn/Accent Theme)`, `SnapTap (ưu tiên phím di chuyển cuối A/D & W/S)`, `Fullbright`, `Zoom (giữ phím, smooth FOV 2×–8×)`, `NoHurtCam`, `TimeChanger (Dawn/Noon/Sunset/Midnight)`, `Hide Scoreboard`.
     - **Giao diện, Search & Settings chi tiết cho từng mod:**
       - `GuiMixMainMenuLite` (Liquid Glass + chữ `MiSans` mịn + Profile pill + nút `Mod Menu`).
       - `GuiModMenuLite`: lưới 2 cột, tab `All / HUD / PvP`, **ô tìm kiếm `Search mods...`** thời gian thực, nút `Keybinds` và **bảng Settings chi tiết cho từng module** (bấm chuột phải hoặc nút `*` trên card): Slider `Zoom Strength` (2×–8×), `HUD Glass Opacity` (25%–100%), `HitColor Opacity` (15%–80%), toggle `HUD Glass Background` / `HUD Text Shadow` / `Smooth Camera` / `Invert Pitch`, chọn preset `World Time` & `HitColor`, và đổi phím nóng trực tiếp cho `Mod Menu` / `Zoom` / `Freelook` — tất cả lưu theo từng profile.
       - `GuiEditHudLite`: kéo thả HUD, đường căn giữa từ tính theo màu Accent, `Reset Layout`, preview sẵn cho Armor/Potion khi trống.
     - **Kiểm thử & đồng bộ bản cài:** `mixclient-ornithe/gradlew.bat build dist` PASS (`verifyJar`: 46 entries, refmap OK), `node tools/ornithe-selfcheck.mjs` PASS đủ 6 marker + 4 ảnh QA trên GPU thật bằng stack Vulkan ban đầu (trước khi chuyển sang Argentum/OpenGL) (đã kiểm tra trực quan chữ `MiSans` mịn, không đè chữ), Node Regression **184/184 PASS**, Electron E2E **3/3 PASS**. Đã đồng bộ khớp SHA-256 `MixClient.exe`, `resources\app.asar` và `resources\dist\MixClient-ornithe.jar` vào `C:\Users\lucif\AppData\Local\Programs\MixClient`.
   - **Pha 2.4 → 2.6: Đã gỡ tầng UI dùng chung Forge + Fabric.**
     - Forge quay lại `GuiMixMainMenu`, `GuiModMenu` và `GuiEditHUD` (NanoVG). Không còn `ForgeClientBridge` hay source root `src/shared-mc`.
     - Fabric dùng `GuiMixMainMenuLite`, `GuiModMenuLite`, `GuiEditHudLite` và renderer SDF/Liquid Glass với font MiSans dưới `mixclient-ornithe/`. `LiteBackend` và `OrnitheClientBridge` chỉ dùng nội bộ Ornithe.
     - `ProfileNames` vẫn dùng chung để chuẩn hóa tên profile; không chứa code UI.
     - Forge: compile và 68/68 kiểm tra hồi quy đạt. Fabric: `verifyJar` đạt (`79 entries, refmap OK`), self-check với renderer Vulkan ban đầu đủ **6/6 marker** (`entrypoint`, `mainmenu`, `modmenu`, `module`, `hud`, `ok`) và **5 ảnh QA** (`build/qa/fabric-ui/standard/`).
     - **Chuyển renderer Fabric 1.8.9 sang Argentum 1.1.0 (OpenGL Sodium/Celeritas) + GLSL Shader Engine (105 module / 31 Mixin, 05/12/2026):**
       - Chuyển mặc định font sang **`Poppins` (tiêu đề + Gaussian Text Bloom) + `Inter` (nội dung)** (vẫn giữ nút chuyển lại font Minecraft trong Settings), hiển thị **đầu skin người chơi thật** trên Account Pill, và thêm hiệu ứng splash **`LogoRevealLite`** trượt logo vào Main Menu khi khởi động; đóng gói bộ icon **`MaterialSymbolsRounded.ttf`** (`512×512` 64-icon atlas trong `GlSdfShapes`) gắn icon riêng đúng chuẩn Forge `ModIcons` cho từng module.
       - **Main Menu nhỏ gọn đặt giữa (`GuiMixMainMenuLite`):** port sát `AdaptMainMenuScreen` của OpenAdapt 3.1 — thẻ sheen `228px` đổ bóng 2 lớp, thanh highlight hover trượt lò xo (`Spring` 6400/160), xuất hiện theo độ trễ (`enterSpring` + `staggerAlpha`), vignette tối mép trên/dưới, nhãn phụ bên phải (`Worlds`, `Servers`, `81 mods`…), lời chào theo thứ trong tuần, Account Pill + Toast thông báo trượt lò xo (`ToastManager`).
       - **Mod Menu thu gọn (`760×468`, ~76% màn hình):** thanh icon trái `68px` trượt lò xo, cuộn danh sách lò xo (`scrollSpring`), pill lọc kèm số lượng mod (`All 81`, `HUD 42`…), lưới 4 cột thẻ Kiểu A có mô tả ngắn + điểm nhấn Accent ON-state + công tắc đổi font `Minecraft / Smooth Sans` trong Settings.
       - **Port đợt 4, 5, 6, 7 & 8 (50 module mới → tổng 81 module / 12 Mixin):**
         - Đợt 4 (10 mod): `FOV Modifier`, `Bow Zoom`, `Taplook`, `Clear Water`, `Unfocused FPS`, `Health Display`, `Player Counter`, `PlayTime`, `Potion Counter`, `Biome Display`.
         - Đợt 5 (10 mod): `Block Overlay`, `Custom Crosshair` (Size/Gap/Dot/Accent), `Clear Chat BG`, `AutoGG`, `NameProtect`, `Yaw Display`, `Pitch Display`, `Stopwatch`, `GameMode`, `Pack Display`.
         - Đợt 6 (10 mod): `Calendar`, `Weather Display`, `Item Info`, `Block Info`, `Reach Display`, `Inventory Info`, `SlowSwing` (`MixinEntityLivingBase`), `FarCamera` (`MixinEntityRenderer`, slider `4.0–8.5b`), `No Pumpkin Blur` (`MixinGuiIngame`), `AutoText` (phím `G` gửi `glhf!`, đổi phím được).
          - Đợt 7 (10 mod): `Target Info` (tên + máu + thanh Accent), `ArrayList` (top 10 mod PvP/Render đang bật căn phải), `Horse Stats` (tốc độ `b/s` + độ nhảy `m`), `Name Display` (tôn trọng `NameProtect`), `Session Info` (tổng hit & max combo), `Jump Reset` (báo `JUMP NOW!` 350ms sau khi nhận sát thương), `Self Nametag` (`MixinRendererLivingEntity`), `Low Fire` (`MixinItemRenderer`, hạ lửa `-0.35` trên Y), `Held Items` (`MixinItemRenderer`, slider `Held Item Scale` `0.55×–1.25×`), `Damage Tint` (viền đỏ nhẹ khi máu < 42%).
          - Đợt 8 (10 mod): `Boss Health` (`MixinGuiIngame.renderBossHealth` + thanh máu boss matte), `Mouse Strokes` (bảng theo dõi chuyển động chuột trực tiếp), `AppleSkin` (độ no + saturation + lượng hồi thức ăn cầm tay), `Godbridge HUD` (chỉ báo góc pitch/yaw chuẩn godbridge), `FPS Spoofer` (slider `FPS Multiplier` `1.0×–5.0×`), `Click Effect` (vòng Accent lan tỏa khi click), `Kill Sounds` (phát âm `random.orb` khi hạ gục), `Quick Switch` (phím nóng `R` đổi nhanh slot 1–2), `Modern Hotbar` (vạch Accent dưới slot hotbar đang chọn), `Hitboxes` (bật/tắt khung va chạm thực thể).
          - OneClient Đợt 1 (6 mod đọc trực tiếp bytecode OneClient → tổng 87 module / 16 Mixin): `Glint Colorizer` (`MixinRenderItem`, 8 kiểu màu/tắt glint), `Vignette Tweaks` (`MixinGuiIngame.renderVignette`), `Confirm Disconnect` (`MixinGuiIngameMenu`, xác nhận 2 lần nút thoát), `Item Physics` (`MixinRenderEntityItem`, port `O-ItemPhysicLite` nằm phẳng + xoay theo hướng bay), `Mount Opacity` (`MixinRendererLivingEntity`, slider độ mờ `10%–100%`), `Numeric Enchants` (`MixinEnchantment`, đổi chữ La Mã thành số Ả Rập).
          - OneClient Đợt 2 & 3 (18 mod mới → tổng **105 module / 31 Mixin**): `TNT Countdown` (`MixinRenderTNTPrimed`), `Chat Timestamps` + `Compact Chat` + `Chat Block` (`MixinGuiNewChat`), `Confirm ResetKeys` (`MixinGuiControls`), `Dropped Item Size` (`MixinRenderEntityItem`), `Particle Boost` (`MixinEntityPlayer`), `Sciophobia` (`MixinFontRenderer`), `Smooth Skies` (`MixinWorld.getHorizon`), `Better Screens` (`MixinInventoryEffectRenderer`), `No Beacon Beam` (`MixinTileEntityBeaconRenderer`), `No Blindness` (`MixinEntityRenderer`), `AutoTip`, `BedWars Res`, `Bridge Height`, `XP Level`, `Chat Coords` (`H`), `Quick Lobby` (`J`).
          - Stack runtime Fabric gồm 14 mod được quản lý và pin SHA-512 trong module launcher (đường dẫn cũ `fabric-vulkan.js` được giữ nguyên): bổ sung `argentum-extras`, `cera`, `asynclogger`, `slipstream`, `LegacySkinLayers`, `LegacyWaveyCapes`, `Tooltip-Scroll` bên cạnh `argentum`, `pylon`, `kotlin`, `OSL`, `soundfix`, `customsky`, `customcolors`.
       - Kiểm thử: `verifyJar` PASS (`120 entries, refmap OK`), live Argentum 1.1.0 OpenGL GPU self-check **6/6 markers PASS** + 5 ảnh QA; đã đồng bộ khớp SHA-256 `MixClient-ornithe.jar` vào `C:\Users\lucif\AppData\Local\Programs\MixClient\resources\dist\`.
   - **Hướng phát triển UI:** tiếp tục trong Fabric, không thay đổi UI Forge.

#### Pha 2.1 — subproject Ornithe (04/12/2026)

- `mixclient-ornithe/` là **Gradle build riêng**, không nằm trong `settings.gradle` gốc: Gradle **9.8.0**, Loom **1.18.4**, Ploceus **1.18.1**, `setIntermediaryGeneration(2)`, mappings `ploceus.mcpMappings('stable', '1.8.9', '22')`. Module có UI và Mixin riêng, viết theo tên MCP `stable_22`; Ploceus ánh xạ chúng lên Calamus Intermediary Gen2. Chỉ `ProfileNames` từ `src/shared/java` dùng chung. Bytecode Java 8 chạy trên runtime Java 25 của loader Fabric.
- Loom 1.18 **bỏ mixin AP mặc định**; build đặt `useLegacyMixinAp = true` và sinh `mixclient-ornithe.refmap.json`. Task `verifyJar` (build phụ thuộc) fail nếu jar thiếu `fabric.mod.json`/mixin config/refmap/lớp `shared`, hoặc refmap không map `Minecraft#startGame` sang tên Calamus `m_<hash>`.
- JDK 25 **không hardcode path**: `gradle/gradle-daemon-jvm.properties` khai báo `toolchainVersion=25` + `toolchainUrl.WINDOWS.X86_64` ghim Temurin 25.0.5.1. Gradle dò JDK 25 đã cài trước, không có mới tải — clone sạch + mạng là build được, xóa `.tmp` không ảnh hưởng. Đã kiểm chứng cả ba đường: `JAVA_HOME` trỏ JDK 25, `-Dorg.gradle.java.installations.paths=<jdk>`, và auto-provision thật (Gradle tải vào `~/.gradle/jdks`, build xanh). Lưu ý `org.gradle.java.home` **không** thắng daemon criteria nên build không dùng nó. Ghim cục bộ: `mixclient-ornithe/gradle.local.properties` (`jdk25.home=…`, đã gitignore) cho `tools/bootstrap-ornithe-jdk.ps1` — script dò `-JdkHome` → `MIXCLIENT_JDK25` → file đó → `.tmp/toolchains` → tải, chỉ in cách dùng và không ghi file nào trong repo; có `-Build` để build luôn. `JAVA_HOME` của máy vẫn là JDK 8 cho ForgeGradle.
- `src/shared/java` được thêm vào source set của cả hai build (bắt đầu với `ProfileNames`) — đây là chỗ tách logic thuần tiếp theo.
- Launcher: `fabric-vulkan.mixclientModPath()` chỉ nhận jar hợp lệ trong `dist`; `buildLaunchSpec` nối nó sau `renderer-mods` trong `-Dfabric.addMods`; `main.js` log `> mixclient (ornithe): …` hoặc nhắc build khi thiếu. Không đụng `mods-fabric` của người dùng.
- Kiểm chứng thật: `./gradlew build dist` → `verifyJar` pass, `build/dist/MixClient-ornithe.jar` (4.960 B). Chạy game với stack Fabric Vulkan/Astatine ban đầu (Java 25, trước khi chuyển renderer sang Argentum/OpenGL) với gameDir tạm: Fabric Loader liệt kê `mixclient 2.0.0` trong 52 mod, log có `[MixClient] Ornithe client entrypoint ready (shared profile layer: Default)` và `[MixClient] Ornithe mixin pipeline OK (MCP stable_22 -> Calamus Gen2)`. Node regression **184/184 PASS** (thêm test cho `mixclientModPath` và `addMods`).
- Chưa làm: các nhóm GUI còn lại (Pha 2.3); chưa đồng bộ Profile/Accent Theme sang Fabric.
- Tham chiếu đã đối chiếu: `lukalul/luka-vulkan` (`mc1.8.9`, Loom 1.18.4 + Ploceus 1.18.1, `GLCompat`) và các mod `lukalul/luka-client` (`customcolors-ornithe` dùng `ploceus.mcpMappings('stable', '1.8.9', '22')`). Bản clone để tra cứu ở `.tmp/ref/` (đã ignore).

#### Pha 2.2 — nhóm MainMenu/ModMenu/HUD (04/12/2026)

- **Tầng vẽ:** `ui/UiRenderer` (`rect`/`gradient`/`outline`/`text`/`textWidth`) + `ui/GlCompatUiRenderer`. Renderer chỉ dùng `Gui.drawRect` (Tessellator quad) và font vanilla; dưới Vulkan, `GLCompatPlugin` của Astatine rewrite LWJGL `GL11` nên **cùng một code** chạy trên OpenGL (Forge) và Vulkan (Fabric). Không còn phụ thuộc NanoVG/LWJGL3.
- **Nút:** `ui/UiButton` thay `GuiButton` vanilla cho cả main menu và mod menu — style `PRIMARY` (nền `SURFACE_HIGH`, hover pha `ACCENT` 22%, viền trái accent sáng khi hover, chữ căn giữa) và `TOGGLE` (nền `SURFACE_ROW`/hover, label trái, switch phải). Bốn nút menu, bốn hàng module và nút Close đều dùng chung component này nên không lệch theme.
- **3 mixin port nguyên hợp đồng từ bản Forge:** `MixinGuiMainMenu` (`GuiMainMenu.initGui` TAIL → `displayGuiScreen(GuiMixMainMenuLite)`, đúng cách `MixinGuiMainMenu` Forge thay menu), `MixinGuiIngame` (`GuiIngame.renderGameOverlay` TAIL → HUD), `MixinMinecraft` (`startGame` → boot runtime, `runTick` → tick + RShift mở mod menu). Mixin verify của Pha 2.1 đã xoá.
- **Module:** Watermark / FPS counter / Coordinates / Clock; trạng thái lưu ở `<gameDir>/mixclient/ornithe/lite.properties`; menu có toggle kiểu switch, header đếm `n/4 modules`.
- **Self-check thật:** `node tools/ornithe-selfcheck.mjs` chạy client Fabric Vulkan với `-Dmixclient.ornithe.selfcheck=true`; mod tự đi main menu → mod menu → bật Clock → world phẳng → HUD, chụp 4 ảnh, in `MIXCLIENT_ORNITHE_SELFCHECK_OK` rồi tự thoát. Ảnh copy vào `build/qa/ornithe-phase2/`. Lượt cuối: cả 6 marker OK, 4/4 ảnh (1280×720), client exit 0.
- **Lỗi đã gặp và sửa:** mapping Ornithe bỏ `throws IOException` trên `GuiScreen.actionPerformed/mouseClicked/keyTyped` (javac báo "cannot override … does not throw IOException"); panel mod menu alpha thấp làm chữ menu cũ lộ qua → `DIM`/`SURFACE` chuyển opaque; `ScreenShotHelper.saveScreenshot` cần truyền đuôi `.png`; ở cửa sổ không focus `setIngameFocus()` thất bại và vanilla mở lại `GuiIngameMenu` nên self-check xoá thẳng `mc.currentScreen` trước khung HUD.
- **Giới hạn:** chưa có parity NanoVG (rounded/SDF/blur/font MiSans) — menu/HUD dùng font + `GuiButton` vanilla; chưa port Cosmetics/Furiah/PvP mods. `Realms module missing` ERROR khi tạo `GuiMainMenu` là do classpath Vulkan không kèm realms jar (hành vi 1.8.9), không phải lỗi mod.

### Hotfix 1.9.20: đối chiếu lại auto-update Luka (04/12/2026)

- Đã đọc trực tiếp cả ba repo `lukalul/OneLauncher`, `lukalul/luka-launcher`,
  `lukalul/luka-client`, kiểm tra main HEAD và ghi commit/file/khác biệt thực tế
  trong `tools/update-test/REFERENCE-FLOW.md`. Không nhầm Luka toast với panel %.
- Luồng tự động: launcher-first → tự mở panel progress → hash verification →
  đếm ngược 5 giây → helper sau exit → tự mở launcher mới. Không bắt người chơi
  vào Settings/bấm download; chặn Play trước khi restart và hoãn khi game đang chạy.
- Main giữ session/poll 60 giây/focus check và snapshot có revision; renderer-ready
  handshake sau subscribe ngăn mất event. Reload/IPC cũ không xóa progress mới.
  Retry ledger được mở rộng cho ASAR, chặn helper trùng và vòng lặp restart.
- Build UI PASS; **156/156 regression PASS**; signed updater suite PASS; Electron
  thật chạy từ ASAR fixture tự countdown/swap/reopen version mới PASS; installer
  handoff vẫn chỉ chạy inert EXE fixture. Browser updater + launcher suites PASS,
  ba kích thước, không console/network errors; ảnh đã xem và sửa nền modal xuyên chữ.
- Bằng chứng: `build/qa/updates/browser.json`, `electron-asar-handoff.json`,
  `electron-installer-handoff.json`, `automatic-downloading-*.png`, `automatic-countdown.png`.
- Đây là **source hotfix chưa publish 1.9.20**, chưa sửa bản Programs/chạy bộ cài
  sản phẩm. Release 1.9.19 đã publish ở lượt trước. Bản cũ 1.9.18 có helper bị
  ASAR-aware fs tự giữ archive (`EBUSY`); không tuyên bố publish feed là tự sửa
  được helper/UI đang chạy. Migration bản đang cài và NSIS upgrade thật còn là
  hai bước xác minh riêng, không được thay bằng kết quả test fixture.

### Đợt 3: Backup/Restore → Profile hoàn chỉnh → Mod compatibility

- Đã làm lần lượt đúng thứ tự trên. `backups.js` lưu allowlist HUD/options +
  runtime/mod hashes, tự snapshot trước mutate, retention 5/160 MB, restore có
  confirmation + recovery snapshot và rollback. Không có token/account/world/JAR
  bytes; chưa có backup world hoặc toàn bộ mod configs.
- `profiles.js` thêm stable ID, runtime override validation, shared/isolated gameDir.
  `profile-service.js` xử lý create/duplicate/edit/rename/import/export và file
  transaction. Isolated chỉ tạo mới hoặc nhân bản; không di chuyển profile cũ.
  Import bỏ Java path, không tự download mod hoặc ghi options vào shared folder.
- `mod-compatibility.js` đọc metadata từ `mods.js`, dependency/range conservative,
  hash-lock streaming SHA-256. Unknown là warning/incomplete. Metadata errors cho
  Cancel/Launch anyway; hash drift phải re-add original hoặc explicit save mod set.
- Main IPC dùng data lock chung với Play/update/repair. Toàn bộ mod APIs truyền
  gameDir của profile đang chọn; Java stdin có width/height/fullscreen/gameDir/
  isolated, và Java bỏ migration dữ liệu cũ với isolated.
- UI mới: `BackupsView.tsx`, `ProfilesView.tsx`; ModsView có Compatibility report.
  Các file safe-files/backup/profile import dùng allowlist + chống traversal và
  linked dirs. Không copy OneLauncher code hay thêm dependency NPM.
- Test mới: `backups/profile-service/compatibility.test.mjs`,
  `profiles-backups-ui.mjs`, `electron-profile-suite.mjs` (gọi qua runner Electron
  cũ). Smoke matrix có `--isolated`; build lại **dist** để client JAR không stale.
- Kết quả test và giới hạn xem mục mới nhất trong `SMOKE-REPORT.md`.
  Source/built dist được cập nhật, bản Programs/installer không bị sửa.

### Đợt 2: Home dữ liệu thật + Launch Center

- Bỏ Home demo friends/server count/news; thêm profile picker, runtime thật,
  lịch sử process và trạng thái verify. Không thêm social/server backend.
- `electron/launch-center.js` quản lý job ID/revision, progress, log ring 500 dòng,
  lịch sử `play-history.json`. `GameLauncher` in `GAME_STARTED` và `GAME_EXIT_CODE`
  để phân biệt spawn wrapper với game thật và giữ nguyên exit code gốc.
- `log-tail.js` đọc phần mới của file game, xử lý UTF-8 cắt giữa chunk/rotation,
  drain trước khi chẩn đoán. Lỗi game mới được đọc thêm crash report giới hạn.
- `downloads.js` dùng chung Minecraft/Forge/updater: checksum streaming, retry,
  timeout, Range resume và commit file sau verify; asset workers bị hủy được
  chờ đóng hết trước khi thả lock. Forge installer có hash ghim.
- Verify/Repair chỉ quản lý Minecraft/Forge, không sửa config/saves/mod tự thêm;
  Forge thiếu hash được đếm riêng. Client build/OptiFine/native Mix cần update
  hoặc rebuild riêng. Repair có thể tải canonical metadata qua mạng.
- Java preflight thật (8 x64), IPC hủy chỉ trong chuẩn bị/file-check; logs được
  lọc token trước renderer và export local, không upload.
- UI: `HomeView.tsx`, `LaunchCenterView.tsx`, `ui/LaunchCenterPanel.tsx`.
  Logic test `runtime/downloads/installation.test.mjs`, browser QA
  `launch-center-ui.mjs`; E2E Electron/Java fixture `electron-launch-center.mjs`.
- Source Java game không thay đổi ở đợt 2; chỉ launcher Java thêm marker.
  Đã build/copy lại launcher JAR. Kết quả mới ở đầu `SMOKE-REPORT.md`.

- HEAD trước đợt nâng cấp là `6f45131`: đã bỏ changelog, tùy chỉnh scale mod menu
  và quản lý skin trong Wardrobe in-game. Wardrobe chỉ quản lý cape/effect;
  Wardrobe launcher vẫn có preview/import skin. Không có `WardrobeView` Java/SDF/Lucent.
- Profile launcher lưu danh sách mod bật/tắt; khôi phục có rollback, kiểm tra thiếu
  JAR và cấm đổi khi game chạy. Tên profile truyền qua stdin và system property
   tới `ProfileManager`, đọc/lưu file HUD/settings riêng. Saves/JAR dùng chung ở
   shared mode; đợt 3 bổ sung isolated mode như trên.
- Close-on-launch ẩn cửa sổ sau spawn, hiện lại khi game thoát; không bỏ tiến trình
  quản lý game. Settings save/update IPC báo lỗi thay vì bỏ qua promise bị từ chối.
- Electron không còn fallback lưu token plaintext/base64; keystore lỗi thì chỉ
  giữ session mới trong bộ nhớ và báo trạng thái. Kho cũ được migrate khi đọc.
- In-game token dùng `AccountTokenStore` + `WindowsDpapiProtector` (PowerShell,
  DPAPI CurrentUser), lưu `Protected Token`, migrate khóa `Refresh Token` cũ.
  Không giải mã được thì giữ ciphertext, yêu cầu đăng nhập lại; không ghi token thô.
- Sửa refresh-token rotation trong đăng nhập in-game và thay đúng account đã lưu.
- Play và update không chạy chồng nhau; updater rollback cả metadata và file đang
  thay dở. Nếu restore lỗi, giữ backup và chặn retry phá mất bản cũ.
- Renderer có CSP, cấm `will-navigate` và cửa sổ mới. Các mục nợ kỹ thuật cũ về
  plaintext token, fallback base64 và CSP ở mục 10 đã được xử lý trong source.
  Forge library legacy không hash và vòng đời native NanoVG vẫn cần xử lý riêng.
- Không tăng version, không tạo installer, không sửa bản cài trong Programs hoặc
  publish release. Xem đầu [SMOKE-REPORT.md](SMOKE-REPORT.md) cho bằng chứng mới.

## 1. Trạng thái hiện tại

- Client chỉ còn hệ **MixUI** dưới `src/main/java/mix/client/mixui/`; nhãn hiệu hiện tại là **Mix Client**.
- Rebrand zero-trace được giữ nguyên; Dango và các thành phần native/legacy đã bị gỡ khỏi runtime.
- MixUI có event bus, profile, HUD, account, music, quick-play và profile riêng.
- Build hiện tại patch **103 mixin class ở plain / 104 ở Forge** (`gui.MixinGuiIngameForge` chỉ có trong config Forge); `compileJava`, `launcherClasses` và `dist` đã chạy xanh.
- Sau đợt sửa main menu ngày 30/11/2026: `mainmenu-only`, `account-only` và `glass smoke` đều pass với `MIXCLIENT_SMOKE_OK`; không còn NPE ở wardrobe model.
- Đã build lại và chạy `smoke:matrix` sau sửa ngày 01/12/2026: plain/Forge/OptiFine đều pass (`build/smoke/2026-12-01T04-31-22-900Z/`). Kết quả chi tiết xem mục 13.
- Wardrobe pixel-verification matrix mới nhất sau sửa góc nhìn: **Plain/Forge/OptiFine đều pass** (`build/smoke/2026-12-01T05-18-54-157Z-mainmenu/`); cả ba `previewVerified=true`, ảnh Accounts/Wardrobe khác nhau. Chi tiết/mốc lịch sử ở mục 13.
- Các kết quả fullscreen 1920×1200 và FBO/Fast Render trong mục cũ là bằng chứng lịch sử ngày 25/11/2026, chưa được xác nhận lại cho source hiện tại.
- Working tree vẫn có nhiều thay đổi chưa commit. Bản cài trên máy đã khớp `build/dist` (cùng SHA-256 sau `tools/sync-local.ps1`); chỉ NSIS/installer là chưa build.
- HUD nhạc có 4 mode (Card / Island / Adapt / Lyric) — chi tiết ở mục 14.
- Wardrobe ngày 01/12/2026: sửa 9 lỗi (chiều cuộn, click ngoài clip, tổng item, scrollbar đè card...) và thêm preview cape, tile theo family, badge Premium, lọc Worn only, scrollbar kéo được — chi tiết ở mục 15. Sau đó thêm bàn phím, dán skin Ctrl+V, i18n và tách `WardrobeInventory` khỏi scene — mục 16.

## 2. Chạy nhanh

```bash
# test cập nhật: ký manifest, các ca phải từ chối, hoán đổi file, helper đổi app.asar
node tools/update-test/run.mjs

# hồi quy event bus (không mở game)
./gradlew regressionTest --offline

# compile client + launcher JAR
./gradlew compileJava launcherClasses --offline

# build toàn bộ vào build/dist
./gradlew dist --offline

# build + chép JAR vào bản Mix Client đang cài trên máy này
powershell -ExecutionPolicy Bypass -File tools/sync-local.ps1

# smoke MixUI qua UiCapture
./gradlew smokeTest --offline

# smoke riêng main menu: click Accounts -> Esc -> Wardrobe
JAVA_TOOL_OPTIONS="-Dmixclient.uicapture.mainmenu=true" ./gradlew smokeTest --offline

# smoke riêng AccountScene
JAVA_TOOL_OPTIONS="-Dmixclient.uicapture.mainmenu=true -Dmixclient.uicapture.account=true" ./gradlew smokeTest --offline

# smoke Forge (cần profile Forge đã cài)
./gradlew smokeForge --offline

# smoke riêng cho Cosmetics + bốn module visual
JAVA_TOOL_OPTIONS="-Dmixclient.uicapture.visuals=true" ./gradlew smokeTest --offline
```

Launcher Electron:

```bash
cd launcher-desktop
npm run dev
npm run app
npm run test:regression
npm run smoke:mainmenu
npm run dist:win
```

Yêu cầu: JDK 8 (`JAVA_HOME`), Node 20+. Gradle dùng wrapper `gradlew.bat`.

## 3. Entry point và bootstrap

- `mix.client.mixui.injection.mixin.mixins.client.MixinMinecraft` gọi `Mix.getInstance().start()` ở `startGame`.
- `Mix.start()` dựng toàn bộ manager, đăng ký mod, MixHandler, cầu SMTC nhận diện nhạc đang phát trên máy và bật `GlobalSettingsMod`.
- `MixinGuiMainMenu` thay `GuiMainMenu` bằng `GuiMixMainMenu`.
- `GlobalSettingsMod` mở `GuiModMenu` bằng RShift.
- `mix.client.bootstrap.MixTweaker` là tweaker duy nhất:
  - plain: `mixins.mixui.json`, game args từ `mixclient.gameArgs`;
  - OptiFine: context `notch`, `mixins.mixui-forge.json`, không nhận game args;
  - Forge: context `searge`, `mixins.mixui-forge.json`, FML giữ quyền launch target;
  - đăng ký `LwjglTransformer` và mở khoá package `org.lwjgl`.

Manifest JAR khai báo `TweakClass` và `mixclient.bootstrap.json` rỗng để FML nhận diện jar Mixin; config thật được nạp động trong tweaker theo context.

## 4. Bản đồ thư mục

```text
src/main/java/mix/client/
  bootstrap/MixTweaker.java       tweaker plain / OptiFine / Forge
  mixui/
    Mix.java                     singleton, start/stop, manager
    MixAPI.java                  API menu/HUD
    debug/UiCapture.java         smoke screenshot sequence
    gui/                         main menu, mod menu, HUD editor, splash
    management/                  mods, profiles, events, accounts, music...
    injection/mixin/mixins/      103 mixin ở plain / 104 ở Forge (thêm Forge HUD event)
    injection/transformer/       LwjglTransformer

src/main/resources/
  mixclient.bootstrap.json      config Mixin rỗng cho manifest/FML
  mixins.mixui.json              plain / MCP
  mixins.mixui-forge.json        OptiFine / Forge + refmap
  assets/minecraft/mixclient/    font, language, cape, icon, sound, smtc-bridge.ps1
  assets/minecraft/shaders/      blur / color / motion shader
  assets/mixclient/targetinfo/   ảnh target info

src/launcher/java/mix/launcher/  Java launcher JAR
launcher-desktop/                Electron + React + Vite + Tailwind
tools/                           mapping, remap, update, capture tooling
libs/                            NanoVG/LWJGL3, JCEF, ViaVersion...
```

Module nhạc (v2, đã bỏ Dango):

```text
management/music/audio/          AudioEngine (Java Sound) + Mp3/Wav decoder + Spectrum
management/music/systemmedia/    SystemMediaBridge: cầu SMTC qua PowerShell
management/music/ytdlp/          tải bài về thư viện cục bộ (ytdlp.exe)
mp3/decoder/                     JLayer 1.0.1 đổi package (LGPL 2.1, license ở META-INF/licenses)
```

## 5. Build pipeline

Quy trình phát hành chuẩn: xem [RELEASING.md](RELEASING.md). `npm run pack` và
`npm run dist:win` hiện build lại client trước khi đóng gói; không dùng lại
`build/dist` của lần build trước. `npm run release:prepare -- --offline` chỉ
chuẩn bị và kiểm tra đầu ra, ghi hash vào `build/release-receipt.json`.

`build.gradle` dùng ForgeGradle 2.1, Mixingradle 0.6, Java 8.

| Task | Việc |
|---|---|
| `compileJava` | compile client MCP |
| `launcherClasses` / `launcherJar` | compile và đóng `MixClient-Launcher.jar` |
| `deobfClient` / `widenClientJar` | tạo MCP client jar và nới access |
| `remapClientNotch` | tạo `MixClient-notch.jar` |
| `remapShadowsSrg` / `remapShadowsNotch` | remap shadow cho MixUI |
| `dist` | gom client, launcher, libs, OptiFine, `version.json` |
| `smokeTest` | chạy `LauncherMain --smoke-test` |
| `smokeForge` | chạy `LauncherMain --forge-smoke` |
| `regressionTest` | chạy `EventManagerRegression` (11 check, không mở game) |

`ShadowRemapper` chỉ xử lý prefix `mix/client/mixui/injection/`.

Chép bản build vào client đang cài trên máy: `tools/sync-local.ps1` chạy `gradlew dist --offline --no-parallel --max-workers=1` rồi robocopy `/XO` vào `…\Programs\MixClient\resources\dist`. Phải tuần tự: remap JVM chạy song song từng làm cạn commit limit của máy (dwm.exe chết, màn hình đen).

## 6. Smoke test MixUI

Kết quả ngày 01/12/2026 và lịch sử ngày 25/11/2026: xem [SMOKE-REPORT.md](SMOKE-REPORT.md). Full matrix sau build mới ngày 01/12/2026 đạt cả plain/Forge/OptiFine; xem mục 13. Main menu/account smoke ngày 30/11/2026 vẫn được giữ như bằng chứng lịch sử.

`GameLauncher` bật:

```text
-Dmixclient.uicapture=true
-Dmixclient.uicapture.world=true
```

Chuỗi mặc định còn assert cả **4 mode Spotify** (card/island/adapt/lyric) bằng fixture media + 3 dòng LRC, nên matrix có pass/fail thật cho phần này; chi tiết ở mục 14 và [SMOKE-REPORT.md](SMOKE-REPORT.md).

`UiCapture` tạo world phẳng, mở menu rồi chụp theo chuỗi: `ui-mainmenu`, `ui-mainmenu-login`, `ui-mainmenu-account`, `ui-mainmenu-wardrobe`, `ui-home`, `ui-module`/`ui-module2`, `ui-setting`, `ui-music`, `ui-frost-on`/`ui-frost-off`, `ui-hud`, `ui-hud-editor`, `ui-hud-fullscreen`, `ui-hud-no-icons`; 7 tab cosmetics (`ui-cosmetics-cape/kill/hit/trail/trail-motion/landing/ambience/particles/settings`), `ui-cosmetics-target-aura`, và bốn nhóm visual (`ui-visuals-trail/landing/landing-close/particles/world`). Nhóm Spotify có `ui-spotify-card`, `ui-spotify-island`, `ui-spotify-island-expanded`, `ui-spotify-adapt`, `ui-spotify-adapt-lyrics`, `ui-spotify-lyric`; chuỗi mặc định tự bơm fixture media + 3 dòng LRC nên cả sáu ảnh luôn chạy, không phụ thuộc SMTC thật. Cuối chuỗi in `MIXCLIENT_SMOKE_OK` rồi tắt game. Nhánh `mainmenu-only` hiện click row Accounts thật, chụp `ui-mainmenu-account`, nhấn Esc để về MainScene, click row Wardrobe thật rồi chụp `ui-mainmenu-wardrobe`; hai ảnh phải khác nhau. `tools/smoke-matrix.mjs` đã fail nếu log có `NullPointerException` hoặc `[wardrobe] model draw failed`.

Dấu hiệu thành công:

```text
[MixClient] MIXCLIENT_SMOKE_OK
BUILD SUCCESSFUL
```

## 7. Launcher

- Electron dùng OAuth PKCE loopback → Xbox/XSTS/Minecraft, hỗ trợ offline/refresh và nhiều tài khoản.
- Renderer không được cấp Node trực tiếp; IPC đi qua `preload.cjs`.
- Electron ghi cấu hình launch (kèm session token) vào **stdin** của `MixClient-Launcher.jar --launch-stdin`; `GameLauncher` dựng classpath MCP/Notch/SRG. Token không còn được ghi ra đĩa: không còn `launch.json`, và `AccountManager` giữ tài khoản kiểu launcher trong bộ nhớ thay vì ghi vào `Account.json` (bản ghi cũ dạng đó bị xóa lúc nạp).
- Forge chạy `FMLTweaker` trước `MixTweaker`; OptiFine chạy `MixTweaker` trước `OptiFineTweaker`.
- Giao diện Swing (`LauncherFrame`, `MicrosoftAuth`) và `Updater` Java đã được gỡ khỏi source. Chạy jar không tham số chỉ in cách dùng và thoát mã 2; `%APPDATA%/.mixclient/launcher.json` (từng chứa token Microsoft dạng plaintext) bị xóa lúc khởi chạy.
- Cập nhật chỉ nhận manifest có **chữ ký Ed25519** (envelope `payload` / `signature` / `keyId`, xem `tools/lib/update-signing.mjs`). Khóa công khai nhúng trong `launcher-desktop/electron/update.js`, khóa riêng nằm ngoài repo. Mọi file trong manifest bắt buộc có sha256; URL phải là HTTPS (ngoại lệ `http://127.0.0.1` cho feed test); renderer chỉ chọn phần cần cài (`game` / `launcher` / `both`), manifest luôn do main tự tải.
- URL manifest được ghim vào gói lúc đóng gói: `MIXCLIENT_UPDATE_URL` → `launcher-desktop/electron/update-config.json` (xem [RELEASING.md](RELEASING.md)). Bản đã đóng gói không đọc biến môi trường này nữa; chỉ bản checkout chưa đóng gói mới dùng nó.
- Test cập nhật: `node tools/update-test/run.mjs` (ký, từ chối manifest không chữ ký/sửa nội dung/sai khóa/thiếu hash/URL giả), `tools/update-test/packaged.mjs --baked` cho bản đóng gói.
- Launcher **1.9.19** (04/12/2026): release mặc định nhúng feed GitHub; chỉ `--no-updates` mới bỏ nguồn. Có kiểm tra/repair trước Play, cache envelope đã ký + sequence chống replay, semver, ASAR/full-installer delivery theo runtime receipt và bảo vệ portable. NSIS được staged rồi chạy sau khi launcher thoát, không thử lại tự động cùng installer đã lỗi; UI có progress, notes, log và Restart & update. Xem `RELEASING.md` cho schema/CLI.
- Kiểm chứng updater 1.9.19: **141/141** Node regression; `npm run test:updater` đạt (feed/generator, ASAR helper và Electron → PowerShell → EXE fixture); Electron Launch Center/Profiles/Servers đạt; browser Updates + launcher cũ đạt, không console/network error, nút tiếp cận được ở 1180×740/980×620/784×496. `release:prepare --offline` và Windows directory package đạt, `tools/update-test/packaged-source.mjs` xác minh feed nhúng/receipt/IPC trong userData cô lập. Evidence `build/qa/updates/`. **Chưa chạy NSIS upgrade sản phẩm hoặc publish release.**

## 8. Lưu ý runtime

- MixUI lưu dữ liệu trong `<gameDir>/mixclient/`, không phải `config/mixclient/`.
- Khi OptiFine Fast Render tắt FBO, `BlurUtils` bỏ qua blur để tránh bind texture `-1`; launcher không còn ép `ofFastRender=true`.
- `NanoVGManager` không bind đè FBO mà `ScreenAnimation`/`ScreenAlpha`/`ScreenStencil` đã tạo; Esc đóng `GuiModMenu` ngay lập tức.
- Forge dùng `GuiIngameForge` override `renderGameOverlay`; `MixinGuiIngameForge` phát lại `EventRender2D` để HUD không bị mất hoàn toàn.
- `SpotifyMod` (HUD “đang phát”, 4 mode) dùng chung token màu, font, padding và chiều cao với HUD chính; Script HUD vẫn giữ màu do JSON người dùng định nghĩa.
- Nhạc hệ thống: `SpotifyMod` và thẻ nhạc ở MainScene đọc `SystemMediaBridge` (SMTC qua `smtc-bridge.ps1`); MusicInfoMod lấy phổ từ `MusicManager.updateVisualizer()`. Time Changer không xuất hiện trong Array List HUD.
- Home lấy head từ skin account/session và launcher skin-cache theo nick; avatar dưới nút Edit HUD đã được xóa.
- `build/dist` là output cứng mà cả Java launcher và Electron cùng dùng.
- Build lần đầu cần mạng để tải ForgeGradle/Minecraft/mapping; sau đó có thể dùng `--offline`.
- `mix.client.bootstrap.MixTweaker` phải nằm ngoài package `mix.client.mixui.injection.mixin` vì FML loại trừ package chứa tweaker khỏi classloader.

## 9. Cosmetics visual hub

- `CosmeticsCategory` có bảy tab: **Cape, Kill Effect, Hit Effect, Trail, Landing, Ambience, Particles**. Tab Cape giữ lại bộ lọc All/Minecon/Flag/Custom và hệ cape cũ.
- Bốn module wrapper: `TrailsMod`, `LandingImpactMod`, `AmbienceMod`, `ParticlesMod`; Kill Effect dùng `KillEffectsMod`, Hit Effect dùng `HitColorMod` + `DamageParticlesMod`.
- Runtime Furiah được port trong `mix.client.mixui.visuals.furiah`: đủ **24 Trail / 24 Landing / 12 Ambience** style, shared FX/trail/kit/render/material/stroke, texture thủ tục và sáu shader. Phần style/spline/simulation/render math giữ nguyên source; chỉ module/settings/event/bootstrap và GUI preview được thay bằng adapter MixUI.
- `FuriahSettingsPanel` đọc toàn bộ setting của style đang chọn; JSON gốc được lưu trong `TextSetting` `text.furiahsettings` của profile Mix.
- Render đi qua `Vfx`, `RenderState`, `Textures`, `FxPasses`, `MeshBatch` và shader của Furiah. `FuriahRuntime` giữ đúng thứ tự `nextFrame → prepare → solid → render → translucent/glow`.
- Particle hook dùng `ParticleSwaps.FvEffectRenderer/FvParticleEmitter` gán trực tiếp vào `Minecraft.effectRenderer`; không dùng Unsafe. Reflection có cả bảng `furiah_srg.txt` và `furiah_notch.txt`.
- Smoke visual chụp cả bảy tab, panel settings, trail, landing và particle burst; assert 24/24/12 style, bốn module bật, particle hook/renderer hoạt động, `glGetError() = 0` và profile thực sự chứa JSON settings.

Nguồn tham chiếu: Furiah Visuals tag `1.0`, commit `16b64075a7e8abfef593a5ac4aba7fae64a6f387` (`https://github.com/4everdies/furiahvisuals/releases/tag/1.0`). Đây là port runtime/style gần như nguyên bản, không phải bản dựng lại theo screenshot; GUI/preview và hook framework của Furiah được thay bằng MixUI. Repo tag không có file license được GitHub nhận diện; cần giữ attribution và không mặc định coi đây là MIT nếu sau này muốn phân phối lại các asset/style nguyên bản.

## 10. Nợ kỹ thuật còn lại

1. Refresh token của tài khoản Microsoft đăng nhập **ngay trong game** vẫn được lưu dạng plaintext trong `Account.json` (khóa “Refresh Token”); cần DPAPI (chưa có JNA trong `libs/`) hoặc bỏ lưu. Đã xử lý phần token của launcher: xem mục 7.
2. `forge.js` tải Forge installer và các thư viện theo URL không có mã băm.
3. Launcher Electron chưa có CSP và chưa chặn `will-navigate` / cửa sổ mới; `safeStorage` không khả dụng thì rơi về base64 im lặng.
4. Working tree có nhiều thay đổi chưa commit; cần rà diff trước khi commit.
5. Nhạc hệ thống: `SystemMediaBridge` giữ **một** process PowerShell sống lâu (`-MTA`); `smtc-bridge.ps1` tự loop đọc SMTC mỗi 900 ms và bridge tự khởi động lại nếu process chết. Nếu cần tinh gọn CPU hơn có thể chuyển sang sự kiện (register `SessionChanged`) thay vì poll. Phần bù thời gian nằm duy nhất ở `SystemMediaBridge.Snapshot.position()`: bridge gửi `position` thô + `updated` (epoch ms của `LastUpdatedTime`), Java cộng `min(now − updated, 10 s)`; `SpotifyMediaSession.advancePlayhead` giữ playhead không lùi. Ảnh bìa bài cục bộ trong `SpotifyMod` lấy từ ID3 album art đã trích sẵn; artist của bài cục bộ chưa đọc từ ID3.
6. `NanoVGManager` vẫn tạo `NVGPaint`/`NVGColor` không giải phóng. Đã thử free paint/giới hạn color cache nhưng gây `STATUS_HEAP_CORRUPTION` (`0xC0000374`), nên toàn bộ thay đổi trong file này đã được hoàn nguyên về bản ổn định; cần sửa vòng đời native cẩn thận hơn.
7. `AcrylicGlass` đã dùng texture framebuffer từ `BlurUtils`, với wallpaper blur cache làm fallback khi FBO không khả dụng. Ngày 01/12/2026 đã sửa height âm thành kích thước dương + `NVG_IMAGE_FLIPY`, giữ `NVG_IMAGE_NODELETE` để NanoVG không xóa texture do Minecraft sở hữu. Chưa xác nhận parity toàn bộ với OpenAdapt.
8. Đã build lại và chạy full `smoke:matrix` sau sửa ngày 01/12/2026; chưa build NSIS/installer. Bản cài cục bộ đã hash-verify khớp `build/dist`. Xem mục 13.

## 11. Nhạc v2 và main menu mới (phiên 25/11/2026)

- **Bỏ Dango hoàn toàn**: jar, bridge, mixin, task remap, assets `dangomusic`, license ZXing/JLayer-of-Dango. Nguồn nhạc cũ Netease/online đã bỏ theo yêu cầu.
- **Engine phát cục bộ**: `AudioEngine` (Java Sound + JLayer decoder nhúng trong `mp3/decoder`) thay cho JavaFX MediaPlayer — JRE game không có native JavaFX nên bản cũ chưa từng phát được tiếng. Đã kiểm chứng bằng harness ngoài game: 28/28 (giải mã, seek khớp correlation 1.0, pause/resume, end-of-track, HTTP stream).
- **Nhạc hệ thống**: `SystemMediaBridge` chạy `smtc-bridge.ps1` (SMTC của Windows — cùng nguồn với flyout media trên taskbar), xuất JSON mỗi ~0.9s + nhận lệnh playpause/next/prev qua stdin. Đã thử với session thật của máy (Chrome/YouTube): metadata tiếng Việt + emoji, vị trí, ảnh bìa, điều khiển toggle về True. Tài khoản không đăng nhập hay app không hỗ trợ SMTC thì module chỉ hiện rỗng.
- **UI**: `MusicCategory` mới (Local/Queue/System), `SpotifyMod` thay DangoSongCardMod (sau đó tách 4 mode, xem mục 14), MainScene mới (đồng hồ, hai nút, thẻ Continue đọc save mới nhất, thẻ nhạc hệ thống, dock), background mới “Waves”.
- **Ảnh bìa hệ thống**: `OpenReadAsync` của SMTC trả stream mà PowerShell không cast được interface (RCW không IDispatch) và thread STA chết chờ khi poll op. Cách chạy đúng: bridge spawn với `-MTA` + helper C# `ThumbHelper.dll` (nguồn `tools/systemmedia/ThumbHelper.cs`, biên dịch bằng csc.exe in-box kèm tham chiếu `WinMetadata/*.winmd` + facade `System.Runtime.dll`; DLL đi theo resources và được extract cạnh script). Cover ghi atomically (`cover.bin.tmp` → rename), chỉ ghi lại khi bài đổi.
- **Font tiếng Việt**: cả 3 weight MiSans thiếu Latin Extended Additional (ố, ạ, ớ, Ư…) nên chữ tiếng Việt thành ô vuông. Ba subset Inter (~96KB/weight, OFL) được nhúng kèm và đăng ký qua `nvgAddFallbackFontId` trong `FontManager.wireFallbacks` — glyph nào MiSans có vẫn dùng MiSans, thiếu thì rơi về Inter.
- **Ký tự không render được**: tiêu đề từ SMTC được lọc emoji (ngoài BMP), variation selector, ZWJ và các khối symbol BMP trong `Snapshot.sanitize`.
- **Lưu ý khi phát hành**: không còn yêu cầu `dango-mix-srg.jar` trong `tools/release.mjs`; `assets/dangomusic` đã xóa; khóa ký update vẫn như mục 7 (sao lưu `mixclient-update-ed25519.pem`).

## 12. Fix main menu OpenAdapt parity (30/11/2026)

### Đã hoàn tất

- **Wardrobe runtime:** thay `model.render(null, ...)` bằng `PreviewEntity` an toàn; model skin hiện lên và không còn NPE. Khôi phục blend/depth/alpha/cull/color material/texture sau khi vẽ model.
- **Wardrobe GUI nhỏ:** grid co card theo cả chiều rộng và chiều cao; GUI 480×270 không còn return trước khi vẽ inventory.
- **Account/auth:** header chuyển Microsoft refresh sang worker; browser OAuth capture URL trước khi đóng scene và có guard `loginStarted`; session/account/save được marshal về client thread.
- **Account state:** chặn offline trùng tên account Microsoft; xóa account active giữ `currentAccount = null` đúng cách.
- **Smoke:** nhánh mainmenu dùng click thật Accounts → Esc → Wardrobe, ảnh account/wardrobe khác nhau; smoke matrix fail trên NPE/model draw failure.
- **P2:** hitbox account dùng rect đã render; scroll wardrobe dùng delta-time; cache ảnh dùng absolute path; FirstLogin ẩn Back và ăn Esc để không thoát onboarding.
- **Glass parity tạm:** cache blur chuyển quarter-resolution sigma 1.9, thêm lens zoom 1.12 và shadow; compile/dist và glass smoke pass.

### Đang dở / bước tiếp theo

- Live framebuffer capture đã được nối qua `BlurUtils.getBlurredTexture()` → `AcrylicGlass.prepare()`. Static blur vẫn là fallback khi FBO tắt; ngày 01/12/2026 đã sửa cách khai báo chiều cao image NanoVG, xem mục 13.
- Chưa sửa được rò native `NVGPaint`/`NVGColor`; lần thử free gây heap corruption nên `NanoVGManager` đã được hoàn nguyên.
- Full `smoke:matrix` đã chạy lại ngày 01/12/2026; chưa build NSIS và chưa cài/hash-verify bản mới. Xem mục 13 để phân biệt build trước/sau đợt sửa.

Backup trước đợt sửa: `.tmp/backup-mainmenu-fixes-20261129-234829/`. Chưa commit hoặc push bất kỳ thay đổi nào.

## 13. Sửa lỗi và hồi quy (01/12/2026)

- **Event bus:** đăng ký cùng listener/method không tạo handler trùng; unregister không bỏ sót handler liền nhau; overload lọc event không còn đảo điều kiện; `cleanMap(false)` không gọi `Iterator.remove()` trước `next()`; bỏ qua handler có tham số không phải `Event`.
- **Launch:** khóa ngay từ giai đoạn chuẩn bị để chặn Play đồng thời; chờ sự kiện `spawn` trước khi trả thành công; lỗi spawn giải phóng trạng thái để thử lại; sự kiện trễ của tiến trình cũ không ghi đè tiến trình mới.
- **Account/auth Electron:** lưu refresh token mới vào cả session đang dùng và tài khoản đã lưu; bỏ qua OAuth hoàn tất sau khi hủy/đăng xuất; revision của session chặn refresh khôi phục tài khoản đã đăng xuất hoặc launch bằng account cũ sau khi đổi account.
- Microsoft refresh token không hợp lệ giờ dừng launch và báo lỗi; không còn rơi âm thầm xuống session offline.
- **Loader migration:** đọc hai cờ Forge/OptiFine từ cấu hình gốc, không để default Forge che mất lựa chọn OptiFine cũ.
- **Renderer launcher:** báo lỗi và thoát Loading khi `app:state` bị từ chối; khôi phục nút Play khi launch IPC thất bại; chặn nhấn Play liên tiếp trong cùng một lượt render.
- **Glass:** wrap texture với width/height dương và `NVG_IMAGE_FLIPY`; `UiCapture` kiểm tra kích thước image live khi blur framebuffer khả dụng.
- **Wardrobe:** sau khi xem ảnh smoke, phát hiện model bị scale gấp đôi nên cắt đầu/thân; sửa hệ số từ chiều cao pixel sang chiều cao / 2 world units, chuẩn hóa normal khi scale và bind texture tường minh sau NanoVG. Bỏ footer cũ đang đè footer của Wardrobe. Nhánh capture cố định hướng nhìn và kiểm tra pixel trước/sau render, không chỉ kiểm tra `glError=0`.
- **Smoke mainmenu:** thêm `npm run smoke:mainmenu` (Plain → Forge → OptiFine), yêu cầu marker preview pixel hợp lệ và ảnh Accounts/Wardrobe khác hash. Cách này bắt được preview lỗi mà marker thành công chung trước đây bỏ lọt.

Kiểm tra đã chạy:

- `gradlew.bat regressionTest dist --offline`: pass; **11 kiểm tra event bus**. Test đầu tiên đã tái hiện lỗi đăng ký trùng trên class build cũ trước khi compile bản sửa.
- `npm run test:regression` trong `launcher-desktop`: **13/13 pass**, dùng mock Electron/React hooks/Java/mạng, không xác minh OAuth Microsoft thật hoặc DOM.
- `node tools/update-test/run.mjs`: **42/42 pass** trên fixture riêng.
- `npm run build`: pass; còn cảnh báo kích thước chunk `skinview3d` > 500 kB, không phải lỗi build.

- Full menu/HUD matrix trước sửa preview: `build/smoke/2026-12-01T04-31-22-900Z/`; plain **75,2s**, Forge **87,9s**, OptiFine **76,6s**; mỗi chế độ có **11 ảnh**, exit code 0, `MIXCLIENT_SMOKE_OK`, không có lỗi Mixin/NPE/model draw hoặc crash report được bộ test phát hiện. Plain và Forge có marker `live glass texture size OK`; OptiFine đang bật Fast Render nên đi fallback.
- Mainmenu-only trước sửa preview: **marker pass**, click thật Accounts → Esc → Wardrobe; có marker live glass, wardrobe `glError=0`, không có NPE/model draw failure, ảnh Accounts/Wardrobe khác hash. Tuy nhiên xem ảnh vẫn thấy model scale gấp đôi và tối; không dùng lượt này để kết luận preview đúng. Log/ảnh/kết quả ở `build/smoke/2026-12-01-mainmenu-regression/`; lượt kiểm tra pixel trung gian trượt ở `build/smoke/2026-12-01-preview-failure/`.
- Mainmenu matrix trung gian: `build/smoke/2026-12-01T05-00-55-342Z-mainmenu/`, **cả ba trượt kiểm tra pixel** (không timeout, không thiếu ảnh, không lỗi Mixin/NPE). Model đã đúng kích thước/ánh sáng nhưng capture quay lưng; source sau đó bỏ góc bù 180°. Các kết quả full matrix phía trên có trước thay đổi preview này.
- Mainmenu pixel matrix mới nhất: `build/smoke/2026-12-01T05-18-54-157Z-mainmenu/`; **Plain 119,7s / Forge 158,2s / OptiFine 109,2s — PASS cả ba**, đủ 3 ảnh mỗi loader; exit code 0, không timeout, thiếu ảnh, lỗi Mixin, NPE/model-draw hoặc crash report. Cả ba `previewVerified=true`, `distinctMainmenuScenes=true`; mẫu pixel plain/Forge là `changed=75032 colored=2914 sourceColored=true ready=true`. Đã xem ảnh Forge/OptiFine: model nhìn thẳng, đủ texture, gọn trong khung; footer Wardrobe không còn đè nhau.
- Baseline trước khi build lại: `build/smoke/2026-12-01T04-24-46-282Z/`, cả ba chế độ cũng pass. Lỗi OptiFine ngày 30/11 (exit `-805306369`) **chưa tái hiện**, không coi nó đã được truy nguyên/sửa bằng các thay đổi lần này.

Chưa đóng gói NSIS/installer, chưa commit hoặc push. Token lưu trong game, fallback base64 Electron và các nợ kỹ thuật khác ở mục 10 chưa được xử lý trong đợt này. Cách chạy các test và phạm vi kiểm tra: `tools/regression/README.md`.

## 14. Bốn mode HUD Spotify

`SpotifyMod` (`TranslateText.MEDIA_SONG_CARD`) chọn mode qua `ComboSetting` `DESIGN`, theo thứ tự **Card → Island → Adapt → Lyric**. Cả bốn dùng chung `Fonts.SPOTIFY` và **một** `AdaptLyricsClient` do mod sở hữu (truyền vào renderer qua constructor), nên chỉ có một worker LRCLIB cho tất cả mode.

| Mode | Renderer | Kích thước / đặc điểm |
|---|---|---|
| Card | `SpotifyRenderer` | 240 × 56/75 design; cover, một hàng `0:48 ——— 3:46`, blur backdrop tùy chọn |
| Island | `SpotifyRenderer` (nhánh island) | `ISLAND_W 214 × ISLAND_H 34`, mở dần thành card theo `open` |
| Adapt | `SpotifyAdaptRenderer` | nền `0xE8080808`; width tự đo theo tên bài, kẹp 164–300; `BASE_HEIGHT 46` + lyric 3 dòng (11 px/dòng) |
| Lyric | `SpotifyIslandLyricsRenderer` | pill cao 34, min width 120; reveal từng ký tự, width snap theo dòng, bars + cover xoay |

- **Nguồn lyric:** `AdaptLyricsClient` gọi LRCLIB (`/api/get`, fallback `/api/search`), parse LRC. `lines(position)` trả dòng hiện tại + 2 dòng kế (dòng rỗng thành `• • •`); `currentCue(position)` trả `text / progress / elapsed / index / gap` cho pill.
- **Thời gian:** bridge chỉ gửi `position` thô + `updated`; phép bù duy nhất ở `Snapshot.position()` (cap 10 s). `SpotifyMediaSession.advancePlayhead` giữ playhead không lùi trong cửa sổ 1,2 s và reset khi đổi bài, nên mọi mode đọc cùng một playhead đã bù.
- **Adapt:** `layout()` đo trong NanoVG pass (cần font context) rồi `applyAdaptSize()`; hàng tiến trình là `elapsed ——— total` trên một dòng nên bar không đè lên mốc thời gian. Lyric nằm dưới đường phân cách tại `BASE_HEIGHT`.
- **Lyric (Island Lyrics):** reveal chạy theo `cue.elapsed` với `REVEAL_SECONDS = 0.12`, nên đổi dòng đúng mốc LRC và vào giữa câu thì hiện đủ ngay; dòng rỗng giữ phase LYRIC với `• • •`, không rơi về “tên bài · ca sĩ”.
- **Kiểm chứng:** chuỗi smoke mặc định (steps 290–366) dùng fixture media + lyric, assert lần lượt card 240×75, island mở rộng 240×75, island thu gọn 214×34, adapt width 164–300/height 46, adapt đúng **3 dòng lyric**, lyric cao 34 với đúng câu `First smoke lyric`; sau đó in marker `Spotify modes verified card=true island=true adapt=true lyric=true lyricLines=3` và `tools/smoke-matrix.mjs` bắt buộc marker này. Nhánh visuals (case 234/238) giữ shot adapt riêng. Kết quả plain 01/12/2026: exit 0, `MIXCLIENT_SMOKE_OK`, log/số đo trong [SMOKE-REPORT.md](SMOKE-REPORT.md). **Chưa chạy lại Forge/OptiFine** cho các assert mới và chưa đánh giá thẩm mỹ ảnh.

## 15. Wardrobe: sửa lỗi và nâng cấp (01/12/2026)

### Sửa lỗi

- **Chiều cuộn:** `scrollValue` chạy `-scrollMax..0` nhưng handler vẫn trừ `wheel * SCROLL_STEP` nên lăn lên lại đi xuống; đổi sang cộng, khớp `AccountScene` và vanilla.
- **Click thẻ bị scissor cắt:** thẻ chỉ cách vùng clip một `cardH` vẫn ghi `hits`; hover/hit giờ yêu cầu chuột nằm trong rect của grid.
- **Cuộn ngoài vùng:** thêm `inventoryRect`; cuộn khi trỏ ở panel skin/rail/search không còn đẩy grid.
- **Tổng item:** `inventoryTotal()` cộng thêm skin (kể cả card Upload) để khớp số card của tab All và badge rail.
- **Hitbox Back:** rect dùng `slide` đúng như lúc vẽ, hết lệch khi animation vào.
- **Thao tác mặc/tháo:** bọc `activate.run()` trong try/catch, log thay vì ném vào `GuiScreen`.
- **Rail teo:** `rowHeight` tối thiểu 12 px, hết chồng chữ khi cửa sổ thấp.
- **Slim + skin 64x32:** báo notification thay vì im lặng.
- **Scrollbar đè card:** grid giữ 12 px bên phải (`SCROLL_RESERVE`) cho thanh cuộn.

### Nâng cấp

- **Cape trên preview:** `renderCape` của `ModelPlayer` vẽ sau model với transform của `LayerCape`, đung đưa nhẹ; đọc cape hiện tại mỗi lần resolve.
- **Tile theo family:** mỗi family có motif riêng (trail sọc, landing vòng, ambience đốm, kill tia, hit chữ thập, particles chấm, aura vòng, glow quầng, skies dải màu) + icon Material Symbol, thay cho blob + chấm giống nhau cho mọi effect.
- **Badge Premium** trên card cape premium.
- **Worn only:** chip cạnh ô search, lọc theo `Entry.isWorn()` sau khi áp search; ẩn khi header không đủ chỗ.
- **Scrollbar kéo được:** hit area 12 px, click track nhảy thumb, kéo đổi `scrollTarget`.
- **Hiệu năng:** resolve skin/throttle 400 ms (có invalidation khi đổi cape/skin), cache `nvgImageSize` theo file, crop đầu skin ghi ở worker thread (hàng đợi `pendingHeads`, đánh dấu `failedHeads`), không còn `headFor` đồng bộ trên render thread.
- **Bàn phím:** mũi tên di chuyển focus giữa card (Up/Down nhảy cả hàng), Enter/Space mặc-tháo card đang focus, Home/End về đầu/cuối, Ctrl+F focus ô search; card focus có vòng accent và tự cuộn vào khung; click thẻ cũng đặt focus.
- **Dán skin:** Ctrl+V khi grid đang focus đọc ảnh từ clipboard (helper `IOUtils.getImageFromClipboard`) và lưu thành `cache/skin/pasted-<ms>.png` nếu đúng 64x64 hoặc 64x32; Ctrl+V trong ô search dán chữ. Kéo-thả file từ Explorer không làm được trên LWJGL2/MC 1.8.9 mà không thêm JNA (libs chưa có), nên clipboard là đường thay thế.
- **i18n:** thêm nhóm `text.wardrobe.*` (en/ja/cn) và các hằng `TranslateText.WARDROBE_*`; tiêu đề, Back, Classic/Slim/Rotate, tìm kiếm, Worn only, empty state, đếm item, Premium, mô tả None, thông báo lỗi/thành công đều qua bản dịch. Rail và caption family dùng `TranslateText.COSMETICS_TAB_*`; tên family tiếng Anh vẫn là khóa định danh.

### Kiểm chứng

`npm run smoke:matrix -- --mainmenu` sau build mới nhất: plain/Forge/OptiFine **PASS**, 7 ảnh mỗi loader (thêm `ui-mainmenu-wardrobe-effects`, `ui-mainmenu-wardrobe-worn`, `ui-mainmenu-wardrobe-focus`). Assert trong log:

- `wardrobe search "cape" matches=16`, `wardrobe search still matches=16`
- `wardrobe worn-only matches=11 before=251` (0 < lọc < tổng)
- `wardrobe wear: before=9 after=10` rồi `wardrobe take-off: after=9` — hook đưa card Trail/Comet về trạng thái xác định trước khi đo, nên không phụ thuộc profile đã lưu.
- `preview pixels ... ready=true`, `glError=0`.

Thư mục: `build/smoke/2026-12-01T12-49-32-616Z-mainmenu/`. Đã xem ảnh plain/Forge: scrollbar không đè card, tile family, badge Premium (cape), chip Worn only, và vòng focus quanh card Comet. Lượt trung gian `2026-12-01T12-33-06-638Z-mainmenu` trượt plain vì assert mặc/tháo giả định Comet đang tắt; đã sửa cách đo.

### Còn lại

- Chưa có kéo-thả file thật: `libs/` không có JNA và build offline, nên `WM_DROPFILES`/native drop chưa làm được; Ctrl+V là đường thay thế (đã có).
- Tên item hiệu ứng (250 style) vẫn là dữ liệu tiếng Anh từ port Furiah; nhãn family đã dịch, từng item thì chưa.

## 16. Wardrobe: tách inventory khỏi scene (01/12/2026)

`WardrobeScene` từ ~2.5k dòng còn **2114 dòng**; dữ liệu và thao tác chuyển sang **`WardrobeInventory`** (582 dòng, cùng package):

- Sở hữu danh sách card (skins/capes/effects), category, search, Worn only, `sections()`/`entries()`, đếm item, và các thao tác mặc skin/cape, chọn file skin, crop đầu skin ở worker thread.
- Scene giữ render/layout/input; gọi `inventory.refresh()` (trả về `true` khi danh sách được dựng lại, scene xoá `imageSizeCache`), `inventory.sections()`, `inventory.search()` (StringBuilder dùng chung)…
- `Entry` chuyển vào `WardrobeInventory` và được import vào scene; hằng `ALL/SKINS/CAPES` sống trong inventory, scene alias lại.
- Đổi cape báo về scene qua `inventory.onCapeChanged(...)` để bỏ throttle preview.
- Nhãn badge tài khoản chuyển sang `text.wardrobe.account` / `text.wardrobe.launchersession` / `text.wardrobe.player`; tên loại tài khoản (Microsoft/Token/Launcher/Offline) giữ nguyên như thuật ngữ.

Kiểm chứng: `gradlew dist --offline --no-parallel --max-workers=1` rồi `node tools/smoke-matrix.mjs --mainmenu` — **plain/Forge/OptiFine PASS**, 7 ảnh mỗi loader; cùng bộ assert `search=16`, `worn-only 11/251`, `wear 9→10`, `take-off →9`. Thư mục `build/smoke/2026-12-01T13-04-19-078Z-mainmenu/`.

### Chip tài khoản cũ trên Wardrobe

`GuiMixMainMenu` vẫn vẽ chip tài khoản kiểu cũ (avatar + tên + "Offline" + nút `...`) cho mọi scene ngoài MainScene/AccountScene, nên nó nằm đè lên góc phải Wardrobe dù Wardrobe đã có header và badge tên riêng. Thêm `isAdaptScene()` (MainScene/AccountScene/**WardrobeScene**) dùng chung cho cả vẽ và hitbox: chip không còn vẽ trên Wardrobe, click ở vùng đó cũng không mở menu ẩn, và `openAccount` bị đặt lại khi vào các scene này. Shop/Background vẫn giữ chip vì chưa có header riêng.

Kiểm chứng: `smoke:matrix --mainmenu` sau build — **cả ba loader PASS**, ảnh Wardrobe không còn chip (`build/smoke/2026-12-01T13-13-32-699Z-mainmenu/`).

### Preview 3D gọn hơn

Bỏ tên người chơi và badge loại tài khoản khỏi đầu panel preview (hai dòng info ở đáy vẫn giữ); model bắt đầu ngay dưới segmented control. Thêm `PREVIEW_SCALE = 0.78` trong `modelUnit()` nên model nhỏ hơn ~22%, và thu gọn control: chiều cao pill 22→18 px, `segmentWidth` +18→+14, nút Rotate hẹp hơn (+26→+20 px), padding panel 16→14. Model được căn giữa theo chiều dọc trong `modelRect` (`feetY = rect.y + (rect.h + figureH) / 2`), dùng chung cho NanoVG (bóng/halo) lẫn `drawSkinModel`; trước đây chân bị ghim đáy nên toàn bộ khoảng trống dồn lên đầu. Ảnh: `build/smoke/2026-12-01T13-39-11-802Z-mainmenu/` (cả ba loader PASS).

### Rail icon, hover preview, toast trong panel

- **Rail có icon**: mỗi hàng category có `familyIcon()` trước nhãn (All = category, Skins = local_laundry_service, Capes = checkroom, các family dùng glyph sẵn có); icon active tô màu accent. `RAIL_WIDTH` 116→128 để "Dynamic Skies" không bị cắt.
- **Hover preview**: rê chuột lên card có ảnh 450 ms (`HOVER_PREVIEW_DELAY_MS`) sẽ nổi một thẻ 168 px cao hơn card: ảnh lớn 126 px + tên + mô tả đầy đủ; tự lật xuống dưới nếu không đủ chỗ phía trên, kẹp trong panel. Card hiệu ứng (không có ảnh) giữ tile family.
- **Toast trong panel**: `WardrobeInventory.ToastSink` cho lỗi/thành công cục bộ (Premium, chưa đăng nhập, sai định dạng PNG, dán skin...). Toast hiện phía trên dòng trạng thái, tự ẩn sau 2,8 s và fade 400 ms cuối; khi không có sink (test khác) vẫn rơi về notification toàn cục.
- Hook capture: `hoverForTest`, `toastForTest`; nhánh `--mainmenu` thêm ảnh `ui-mainmenu-wardrobe-hover`.

Kiểm chứng: `gradlew dist` rồi `smoke:matrix --mainmenu` — **plain/Forge/OptiFine PASS**, 8 ảnh mỗi loader, `build/smoke/2026-12-01T14-03-19-979Z-mainmenu/`. Ảnh hover xác nhận icon rail, thẻ preview nổi và toast hiển thị đúng vị trí.

### Chuyển động: xoay quán tính, hover zoom, nhấp nháy khi mặc

- **Xoay quán tính**: `mouseDragged` tính deg/giây từ delta giữa hai lần di (`dragYaw`, `lastDragNanos`), `mouseReleased` clamp ±540 và bỏ nếu <2; `tickYaw` giữ phép xoay tự do rồi giảm `exp(-3,2·dt)`. Sau khi thả không quá 2°/s thì trả lại chế độ tự quay (`spin`).
- **Hover zoom model**: `modelHoverScale` (Spring 320/30) đưa `modelUnit()` 1.0 → **1.04** khi con trỏ nằm trong `modelRect`; bóng/halo và GL dùng chung `modelUnit()` nên không lệch.
- **Nhấp nháy kết quả**: card vừa mặc/tháo nhận `flashKey` + `flashAt`; `drawEntry` vẽ vòng accent mở rộng dần và mờ đi trong **320 ms** (`FLASH_MS`). Áp dụng cho cả click chuột lẫn Enter/Space và hook test.
- Trạng thái drag có thêm `releasedSinceDrag` để khoảng nghỉ sau drag không bị hiểu nhầm.

Kiểm chứng: `gradlew dist` + `smoke:matrix --mainmenu` — **plain/Forge/OptiFine PASS**, 8 ảnh; assert cũ giữ nguyên (`worn-only 11/251`, `wear 9→10`, `take-off →9`, `preview ready=true`). Thư mục `build/smoke/2026-12-01T14-22-24-331Z-mainmenu/`.

### Section ghim "Worn" và thu gọn

- Thanh grid giờ dựng qua `buildSections()`: ở tab **All** (khi không bật Worn only) ghim thêm một section **Worn** đầu danh sách, chứa mọi entry đang mặc.
- Mỗi header section có chevron `expand_more` / `chevron_right` và click header để thu gọn/mở; trạng thái lưu trong `sectionState` (và `wornCollapsed` cho hàng Worn). Section thu gọn chỉ còn 18 px caption.
- `Sections` copy danh sách entry từ inventory vì inventory trả về list sống — bản đầu giữ tham chiếu và `clear()` đã xoá mất capes (smoke bắt được: `search "cape" matches=0`), đã sửa và ghi lại.
- Hook capture: `setSectionCollapsedForTest`, `clearHoverForTest`; nhánh `--mainmenu` thêm ảnh `ui-mainmenu-wardrobe-sections` (đầu grid có hàng Worn ghim + toast + chevron).
- Bản dịch mới: `text.wardrobe.worn` (en/ja/cn).

Kiểm chứng: `gradlew dist` + `smoke:matrix --mainmenu` — **plain/Forge/OptiFine PASS**, 9 ảnh; assert cũ giữ nguyên. Thư mục `build/smoke/2026-12-01T14-58-19-938Z-mainmenu/`. Ảnh Forge xác nhận hàng "Worn 11 items" ghim trên cùng và chevron trên mọi header.

### Sàn/ánh sáng dưới chân và cape theo chuyển động

- **Sàn**: thay quả bóng mờ đơn lẻ dưới chân bằng một dải gradient dọc (`drawVerticalGradientRect`, accent → đen 40) cộng hai blob ellipse chồng nhau (alpha 0x77 và 0x99), tạo cảm giác model đứng trên một mặt phẳng tối thay vì trôi. Mọi thứ neo tại `feetY`/`floorY` nên vẫn căn giữa cùng model.
- **Cape**: góc nghiêng = `6° + sway` (hai sóng sin 700/230 ms) `+ clamp(yawVelocity/240)·14°`, thêm một `rotateZ` lệch tối đa 10° theo dấu vận tốc và `sin(yaw)` để cape "thổi" sang bên khi model đang xoay. Khi đứng yên chỉ còn nhịp đung đưa nhẹ.

Kiểm chứng: `gradlew dist` + `smoke:matrix --mainmenu` — **plain/Forge/OptiFine PASS**, 9 ảnh, assert cũ giữ nguyên (`preview ready=true`, `worn-only 11/251`, `wear 9→10`, `take-off →9`). Thư mục `build/smoke/2026-12-01T15-05-32-486Z-mainmenu/`.

### Empty state có nút và card "None" đồng bộ

- **#11 Empty state**: khi grid rỗng, tuỳ ngữ cảnh hiện nút hành động — có search thì "Clear search" (xoá query, reset focus), bật Worn only thì "Show all items" (tắt lọc); không có gì để làm thì chỉ còn icon + câu. Nút lưu rect trong `emptyActionRect`, xử lý trong `mouseClicked` trước phần rail/card. Khóa mới `text.wardrobe.clearsearch`, `text.wardrobe.showall` (en/ja/cn).
- **#8 Card "None"**: trước đây chỉ có icon trên nền trong suốt nên trông nặng hơn card bên cạnh; giờ dùng nền phẳng `0x0FFFFFFF` (hover `0x1AFFFFFF`) cùng cỡ góc 9 px như tile hiệu ứng, icon `0x59FFFFFF` (hover `0x8CFFFFFF`), viền/ring worn dùng chung nên không còn nặng hơn.

Kiểm chứng: `gradlew dist` + `smoke:matrix --mainmenu` — **plain/Forge/OptiFine PASS**, 10 ảnh (thêm `ui-mainmenu-wardrobe-empty`). Ảnh xác nhận empty state với nút "Clear search" và câu "No cosmetics match …". Thư mục `build/smoke/2026-12-01T15-17-13-321Z-mainmenu/`.

### DesignTokens và chuyển scene

- **#12**: bỏ toàn bộ `argb(0x…)` trong `WardrobeScene`; chữ dùng `ModMenuTheme.onSurface()/onSurfaceVariant()` và `DesignTokens.TEXT_MUTED`, nhãn mờ qua `textFaint()` (TEXT_MUTED @150), nền card/chip dùng `surfaceContainerLow/High/Highest`, viền dùng `outline()/outlineVariant()`, nền badge dùng `surface()`. Bóng sàn giữ màu đen tuyệt đối qua `FLOOR_SHADOW`/`FLOOR_SHADOW_CORE` vì đó là bóng, không phải bề mặt theme. Helper `argb()` không còn dùng đã xoá.
  - Lưu ý khi map: token `outline`/`outlineVariant` là alpha 8% — dùng cho chữ sẽ làm mờ hẳn; lượt đầu mình map nhầm nên chữ mờ, đã tách `textFaint()` cho nhãn.
- **#13**: `leaveScene()` bật `exiting`, `exitSpring` (420/30) chạy về 0; `drawScreen` nhân `enter` với alpha thoát nên cả scene mờ dần trong ~160 ms. Chỉ khi hết `EXIT_MS` mới `setCurrentScene(MainScene)`, tránh đổi scene ngay trong handler chuột/phím.

Kiểm chứng: `gradlew dist` + `smoke:matrix --mainmenu` — **plain/Forge/OptiFine PASS**, 10 ảnh, assert cũ giữ nguyên. Thư mục `build/smoke/2026-12-01T15-37-35-062Z-mainmenu/`. (Lượt trung gian `15-31-57` pass nhưng chữ mờ do map nhầm token, đã sửa.)

## 02/12/2026 — Wardrobe dựng lại (WardrobeView + engine SDF) — ĐÃ GỠ 03/12/2026

> Bản này đã bị xoá theo yêu cầu: `WardrobeView`, `WardrobeCatalog` và package
> `gui/wardrobe` (engine SDF, PreviewPlayer, WardrobeItem/Store) không còn trong
> source tree. `WardrobeScene` quay về bản dựng theo panel Account (HEAD), không
> có aura hạt và không dùng bảng màu Lucent. Phần dưới chỉ còn giá trị lịch sử.

- File mới: `gui/wardrobe/engine/{DeltaTimer,AnimFloat,SpringFloat,Easing,ScissorStack,SdfPainter,BlurTarget}`,
  `gui/wardrobe/{CosmeticCategory,CosmeticRarity,WardrobeItem,WardrobeStore,PreviewPlayer}`,
  `gui/mainmenu/impl/{WardrobeCatalog,WardrobeView}`. `WardrobeScene` còn ~150 dòng
  adapter lifecycle/input và giữ nguyên mọi hook smoke cũ.
- Thứ tự vẽ mỗi frame: SDF chrome (panel, card, chip, pill, bóng, pedestal) → model 3D
  (`PreviewPlayer`, scissor riêng) → NanoVG (chữ, icon, thumbnail, aura hạt). `BlurTarget`
  chụp nền một lần mỗi khi đổi kích thước, blur 2 pass, rồi `SdfPainter.glass` mask vào panel.
- `WardrobeCatalog` bọc `WardrobeInventory`/`WardrobeItems`: `isWorn` vẫn đọc từ module,
  preset chỉ gọi đúng `Entry.activate`, nên wardrobe và tab Cosmetics không lệch nhau.
  Preset/favorite ghi vào `mixclient/wardrobe.json` (Gson, ghi qua file tạm).
- Rail tự co row height và bị clip theo chiều cao panel; grid cull theo viewport ±1 hàng,
  scroll có quán tính, chỉ vẽ lại hàng giao với khung nhìn.
- Giới hạn dữ liệu: client không có Wings/Hats/weapon-on-body, nên rail chỉ hiện danh mục
  có item; preview đồng bộ skin + cape + aura mô phỏng, không có model phụ kiện 3D.
- Đã cài: `sync-local.ps1 -SkipBuild`, 29/29 file trong `resources/dist` khớp SHA-256.
