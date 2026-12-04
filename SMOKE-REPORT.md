# Runtime smoke

## 04/12/2026 — Đợt 3: Backup/Restore → Profile hoàn chỉnh → Mod compatibility

Đã triển khai theo đúng thứ tự; giữ Electron/React và theme hiện tại. Client
**1.8.12**, launcher **1.9.18**; không tăng version hay sửa bản Programs.

### Build và regression

- `npm run test:regression`: **100/100 PASS**. Bổ sung backup allowlist/tamper/
  rollback/retention/quota/junction, profile runtime/inheritance/isolated/rename/
  import-export, ZIP metadata/dependency/ranges/duplicate ID/inflate limits và
  SHA-256 drift. Play/settings/update/file-check dùng khóa loại trừ với data mutation.
- `gradlew.bat launcherClasses copyLauncherJar regressionTest --offline
  --no-parallel --max-workers=1`: **PASS**, 36 Java checks (11 + 14 + 11), gồm
  DPAPI Windows thật với fixture.
- `gradlew.bat dist --offline --no-parallel --max-workers=1`: **PASS**; đã build
  đồng bộ client MCP/notch/SRG và launcher. Không chỉ copy launcher JAR.
- `npm run build`: **PASS**. Warning `skinview3d` 507,68 kB và ForgeGradle/API
  legacy còn tồn tại. Không thêm dependency NPM.
- `node tools/update-test/run.mjs`: **42/42 PASS**, signature/hash/rollback/swap/
  helper relaunch không bị ảnh hưởng.

### Electron thật, dữ liệu tạm

`node tools/regression/electron-launch-center.mjs` gọi thêm
`electron-profile-suite.mjs`: **PASS** trên main/preload/renderer thật. Game
process là Java fixture, không giả nhận thành Minecraft thật.

- IPC tạo snapshot, cancel restore, restore và recovery point.
- Đối chiếu account/token/world fixture không bị thay đổi hoặc đưa vào snapshot.
- Duplicate isolated chép đúng HUD/options/JAR nhưng không chép world/account;
  rename giữ ID, runtime override, export/import bỏ credential/Java path.
- Mở đúng thư mục mods của imported instance chưa active; thiếu mod thì từ chối
  chọn profile, không đổi profile cũ. Shell/dialog OS được stub để không mở
  Explorer hay điều khiển native dialog trên desktop.
- Scan thật JAR fixture: hash đổi → Play dừng; explicit save → nhận hash mới;
  duplicate ID → Forge hỏi xác nhận, Cancel dừng trước download/game spawn.
- Evidence: `build/qa/profiles-backups/electron-suite.json` và
  `build/qa/launch-center/electron-runtime.json`.

### Browser QA

Production renderer + IPC fixture: `profiles-backups-ui.mjs`, `launcher-ui.mjs`
và `launch-center-ui.mjs` **PASS**, không console error/warning hoặc failed request.
Các luồng mới gồm backup create/restore/history, memory/fullscreen overrides,
duplicate isolated, rename/export/import, tiếp cận folder của imported profile,
inheritance và report duplicate mod rồi sửa selection. Hai layout **980×620**
và **784×496** không tràn ngang; nút Save/Restore và sidebar với tới được.
Đã đọc ảnh Profile, Backup, Compatibility và layout nhỏ; ảnh ở
`build/qa/profiles-backups/`. Không dùng account thật cho QA.

### Minecraft thật — instance/profile mới hoàn toàn

`node tools/smoke-matrix.mjs --mainmenu --isolated`, evidence mới nhất:
`build/smoke/2026-12-04T06-28-04-735Z-mainmenu-isolated/`.

| Loader | Kết quả | Thời gian | Ảnh | HUD riêng |
|---|---|---:|---:|---|
| Plain | PASS | 19,0 s | 7 | `Smoke plain.json` |
| Forge | PASS | 33,0 s | 7 | `Smoke forge.json` |
| OptiFine | PASS | 22,0 s | 7 | `Smoke optifine.json` |

Cả ba exit 0, `profileHudSaved=true`, preview pixels verified, Accounts/Wardrobe
khác hash, không timeout/ảnh thiếu/Mixin failure/NPE/crash report được harness
phát hiện. GameDir mới ở `build/smoke/`, 1280×720, không migrate saves/config cũ.
Marker onboarding chỉ tạo trong fixture để test menu; production vẫn giữ wizard.
Wrapper skill trả 1 khi matrix hữu hạn tự thoát dù log ghi code 0; dùng exit từng
game và `results.json` để kết luận. Warning sealing LWJGL/Forge quét JAR legacy
vẫn có. Đã xem ảnh Forge Wardrobe và xác minh file HUD riêng hiện diện.

Lượt đầu `2026-12-04T06-22-19-715Z-mainmenu-isolated` **FAIL**, không được tính
là bằng chứng đạt: fixture thiếu onboarding marker, và client JAR trong dist
còn stale/chưa có ProfileManager mới. Đã sửa fixture và build toàn bộ dist
trước lượt PASS nêu trên; không bỏ assertion hoặc sửa production để né lỗi test.

### Giới hạn/scope

Backup là **thiết lập**, chưa gồm world, toàn bộ mod config hoặc JAR bytes.
Giữ 5 snapshot/160 MB toàn launcher; restore cần JAR đúng hash. Isolated mới
không tự di chuyển tài khoản/world. Metadata mod chỉ cung cấp bằng chứng khai
báo, không chứng minh mọi tương thích runtime; unknown hiển thị riêng và conflict
metadata có native confirmation. Hash drift cần explicit re-lock hoặc JAR gốc.
Chưa test lại OAuth thật, multiplayer, full world/HUD matrix, fullscreen thực
tế hoặc installer NSIS mới. Không cài đè Programs, commit/push hay publish.

## 04/12/2026 — Đợt 2: Home thật, Launch Center, downloader và repair

Không đổi stack: Electron/React + launcher Java 8. Bỏ data demo trên Home,
thêm progress/job/log/history/diagnosis và verify/repair managed files.

### Bằng chứng mới

- `npm run test:regression`: **77/77 đạt** (bổ sung runtime, downloader HTTP
  thật, verify/repair fixture, IPC revision, hủy và log redaction).
- `node tools/update-test/run.mjs`: **42/42 đạt** sau khi Minecraft/Forge,
  client updater và launcher updater dùng chung downloader mới.
- `node tools/regression/electron-launch-center.mjs`: **PASS**, main Electron,
  preload IPC, renderer và Java process **thật**; game là fixture `LaunchProbe`,
  không phải Minecraft. Xác minh Java preflight, live tail file game, fake token
  bị che, nhận diện OutOfMemoryError, history chỉ ghi 1 lần và exit code 7 không
  bị wrapper Java đổi thành 1. Evidence `build/qa/launch-center/electron-runtime.json`.
- `gradlew.bat launcherClasses copyLauncherJar --offline --no-parallel
  --max-workers=1`: **BUILD SUCCESSFUL**. Chỉ launcher Java thêm marker
  `GAME_STARTED` và `GAME_EXIT_CODE`; không sửa source game Java trong đợt 2.
- `npm run build`: **PASS**; vẫn có warning skinview3d 507,68 kB.
- Verify **read-only trên dữ liệu máy thật**: Minecraft **759 file checked,
  0 remaining, 0 unverified**; Forge **49 libraries checked, 0 remaining,
  17 unverified** (legacy metadata không công bố hash). Không chạy Repair trên
  dữ liệu chơi thật. Evidence `build/qa/launch-center/real-verification.json`.

### Smoke Minecraft thật

`build/smoke/2026-12-04T05-34-27-951Z-mainmenu/`:

| Loader | Kết quả | Thời gian | Ảnh | Marker process |
|---|---|---:|---:|---|
| Plain | PASS | 19,7 s | 7 | started + exit 0 |
| Forge | PASS | 27,7 s | 7 | started + exit 0 |
| OptiFine | PASS | 17,1 s | 7 | started + exit 0 |

Cả ba `previewVerified=true`, `distinctMainmenuScenes=true`, exit 0, không
timeout/ảnh thiếu/Mixin failure/NPE/model-draw/crash report được harness phát hiện.
Cảnh báo LWJGL sealing và Forge quét JAR legacy vẫn có; không shutdown Display
error. Kết luận lấy từ `results.json` + log từng loader. Runner skill coi lệnh
matrix hữu hạn tự thoát là exit và trả 1 dù dòng tiến trình ghi code 0; đó không
phải exit code của Minecraft. Không chạy full world/HUD matrix trong đợt 2.

### Browser QA

- `launch-center-ui.mjs`: **PASS** Home không còn data demo, tiến trình Play,
  diagnosis mod crash, tìm/lọc log, export local, Verify → Cancel, Repair/report.
- `launcher-ui.mjs`: **PASS** các luồng profile/settings cũ.
- Cả hai không console error/warning hoặc failed request. Cửa sổ 980×620 và
  784×496 không tràn ngang; Play/Repair và navigation với tới được.
- Đã xem ảnh Home, diagnosis và layout nhỏ; ảnh tại
  `build/qa/launch-center/{home,crash-diagnosis,repair-report,home-784,center-784}.png`.
  Đây là renderer production + IPC fixture, không phải screenshot account thật.

### Giới hạn

History tính thời gian process (gồm startup/menu), không đo thời gian trong world
và không backfill phiên cũ. Verify/Repair không kiểm tra JAR mod tự thêm, OptiFine
đi kèm hay native tùy biến của Mix. Forge không hash được báo riêng, không nhận
là fully verified. Chẩn đoán là rule-based theo log, không đảm bảo truy nguyên
mọi crash. Report chỉ xuất JSON local; token được lọc nhưng log có thể chứa nick,
tên mod hoặc chat. Chưa test OAuth Microsoft, multiplayer hoặc NSIS mới;
không cài đè Programs, tăng version, commit/push hay publish.

## 04/12/2026 — Launcher/profile/credential reliability

Source sau đợt nâng cấp tính năng launcher, profile mod/HUD và lưu token.
Client **1.8.12**, launcher **1.9.18**, Windows x64, Java 8u512, Node 24.21.0.

### Kiểm tra logic và build

- `gradlew.bat regressionTest --offline --no-parallel --max-workers=1`: **36 kiểm tra đạt**
  (11 event bus, 14 profile name/path, 11 credential). Hai check credential dùng
  **DPAPI Windows thật**, fixture UTF-8; không dùng account thật.
- `npm run test:regression`: **48/48 đạt**. Bao gồm Play/update exclusion,
  profile snapshot/stdin, close-on-launch, setting write queue/rollback,
  keystore migration/failure, mod-state rollback, giữ OptiFine đã tắt và updater fault injection.
- `node tools/update-test/run.mjs`: **42/42 đạt**, gồm relaunch helper sau swap.
  Test giờ chờ marker của tiến trình mở lại, không chỉ chờ file asar đổi.
- `node tools/regression/electron-storage.mjs`: **đạt trên Electron thật**,
  kiểm tra safeStorage khả dụng, không ghi token thô, đọc lại session/account
  qua một instance store mới. Dùng userData tạm, không mở UI hay dùng kho thật.
- `launcherClasses`, `dist`, `npm run build`: **đạt**. Renderer còn cảnh báo
  chunk `skinview3d` 507,68 kB; ForgeGradle 2.1/Gradle 4.7 và warning API cũ còn tồn tại.

### Runtime main menu — Plain / Forge / OptiFine

Build chạy tuần tự; evidence ở
`build/smoke/2026-12-04T04-40-16-556Z-mainmenu/`.

| Loader | Kết quả | Thời gian | Ảnh | Pixel preview |
|---|---|---:|---:|---|
| Plain | PASS | 46,4 s | 7 | verified |
| Forge | PASS | 51,8 s | 7 | verified |
| OptiFine | PASS | 33,1 s | 7 | verified |

Cả ba exit code 0, không timeout, đủ ảnh, không lỗi Mixin/NPE/model-draw
hoặc crash report được harness phát hiện. Accounts/Wardrobe khác hash.
Đã xem ảnh Forge Wardrobe: đúng panel cũ, preview có texture, cape sau thân,
grid/caption hiển thị. Cảnh báo sealing LWJGL vẫn có; Forge còn cảnh báo quét
JAR legacy. Không có shutdown Display error trong lượt này.

Runner game-development bên ngoài báo `PROCESS EXITED (gone)` vì matrix là
lệnh hữu hạn và tự thoát sau khi in kết quả; kết luận ở bảng lấy từ
`results.json` và exit code từng loader, không lấy exit code wrapper đó.

### Browser QA renderer

Chạy production renderer qua Vite preview + `tools/regression/launcher-ui.mjs`:
**PASS**, không console error/warning hay failed request. IPC là fixture.
Kiểm tra chọn profile, báo lỗi/rollback khi lưu settings, phản hồi Check now,
notice keystore, Create profile mở đúng trang, lưu summary và thông báo thành công.
Ở **980×620** và **784×496**, nút lưu profile và Account trên sidebar đều với tới
được, không có tràn ngang. Sidebar đã có cuộn khi cửa sổ thấp; các mục coming-soon
là nút disabled thật. Ảnh đã xem ở `build/qa/launcher-settings.png`,
`launcher-account-storage.png`, `launcher-profile-784.png`.

### Phạm vi còn lại

Chưa chạy lại full world/HUD/Spotify matrix cho đợt này, chưa kiểm tra OAuth
Microsoft thật, server multiplayer, hoặc khởi chạy từ NSIS mới. Chưa benchmark
chi phí DPAPI trong game; ciphertext được cache để không spawn PowerShell lại
cho token không đổi. Không tạo/cài installer, tăng version, commit hay publish.
Các mục bên dưới là bằng chứng lịch sử, có thể mô tả UI đã được gỡ.

## 02/12/2026 — Wardrobe: card grid (thumbnail framing, badge, star, divider)

Sửa trong `WardrobeView.drawCardType` / `drawThumb`:

- Thumbnail aspect-fit trong khung inset 8px: cape giữ khung dọc 2:3 (384×576) có
  bóng đổ 2 lớp, skin head 1:1, không còn kéo giãn/cắt; radius 6px và không bao
  giờ chạm viền card.
- Card Upload có khung nét đứt mảnh + icon canh giữa.
- Divider giữa thumbnail và title: `rgba(255,255,255,0.06)` (alpha 15), chỉ dùng
  accent cyan khi `EQUIPPED` hoặc hover — bỏ hẳn dải màu rarity cũ.
- Badge `EQUIPPED`: pill `rgba(10,15,25,0.78)` + viền cyan 1px, vẽ bằng NanoVG
  **sau** thumbnail (trước đây pill SDF bị ảnh che mất, chỉ còn chữ nổi).
- Sao favorite: `NanoVGManager.drawStar` mới (glyph `\ue838` của font icon chỉ là
  sao rỗng) — hover là sao đặc alpha 110 trong đĩa tối mờ, favorite là vàng
  `250,204,21`.
- Label `Reset Pose` / `Auto Rotate` vẽ ở toạ độ nguyên để MSDF không bị nhoè.

`JAVA_TOOL_OPTIONS=-Dmixclient.uicapture.mainmenu=true ./gradlew smokeTest --offline`:
**MIXCLIENT_SMOKE_OK**, BUILD SUCCESSFUL, đủ 10 ảnh. Đã xem `ui-mainmenu-wardrobe`
(cape dọc + bóng, Upload nét đứt, divider mờ), `-worn` (badge pill + divider cyan
ở card equipped), `-hover` (sao đặc mờ góc phải), crop 2× label `Reset Pose`.
Cài vào Mix Client: 29/29 file khớp SHA-256.

Chưa kiểm chứng bằng ảnh: trạng thái favorite vàng (smoke không có item nào được
favorite), card skin thật (profile smoke chỉ có card Upload), GUI scale khác 2.

## 02/12/2026 — Wardrobe: smoke matrix 3 loader (plain / Forge / OptiFine)

`node tools/smoke-matrix.mjs --mainmenu` với distribution vừa build:

| Chế độ | Kết quả | Ảnh | Thời gian |
|---|---|---:|---:|
| Plain | PASS | 10 | 15.9s |
| Forge | PASS | 10 | 25.5s |
| OptiFine | PASS | 10 | 16.2s |

Thư mục `build/smoke/2026-12-02T05-39-03-069Z-mainmenu/`, exit code 0.
Không có `Mixin apply failed`, không có `runtimeErrors`, không có crash report.

Lượt chạy đầu tiên fail cả 3 loader dù `MIXCLIENT_SMOKE_OK` và đủ 10 ảnh: gate
`previewVerified` của matrix đòi dòng `[wardrobe] preview pixels: ... ready=true`
nhưng code mới không in ra, nên không có bằng chứng trong log. Assert giữ
nguyên, chỉ bổ sung log:

- `PreviewPlayer.verify()` in một lần khi probe pixel chuyển sang ready.
- `WardrobeView` in `[wardrobe] engine: sdf=… blur=… glass=…` một lần mỗi lần mở.

Bằng chứng SDF + FBO blur dưới OptiFine (rủi ro chính của lượt này), log từng loader:

| Loader | engine | preview pixels |
|---|---|---|
| Plain | `sdf=true blur=true glass=true` | `ready=true changed=33865 colored=20388` |
| Forge | `sdf=true blur=true glass=true` | `ready=true changed=33865 colored=20388` |
| OptiFine | `sdf=true blur=true glass=true` | `ready=true changed=33865 colored=23183` |

Nghĩa là chương trình GLSL 120 của `SdfPainter`, FBO + 2 pass blur của
`BlurTarget` và texture glass đều dựng được trên cả 3 loader; không có dòng
`SDF shader compile failed` / `blur shader failed` / `backdrop …failed`.
OptiFine chỉ khác `colored` (23183 vs 20388), do texture/mipmap của nó.

Chưa kiểm chứng: chưa đo frame time, chưa thử GUI scale khác 2.

### So sánh ảnh `ui-mainmenu-wardrobe`: OptiFine vs plain

So sánh pixel bằng PIL trên hai ảnh cùng thư mục (1600×900 cả hai):

| Vùng | mean diff | >8 | >24 | max |
|---|---:|---:|---:|---:|
| Header (Back…Reset All) | 0.02 | 0% | 0% | 1 |
| Panel phải toàn bộ | 0.88 | 0% | 0% | 3 |
| Equipped dock | 0.85 | 0% | 0% | 3 |
| Search row | 0.65 | 0% | 0% | 2 |
| Sidebar | 1.02 | 0% | 0% | 2 |
| Card grid | 0.69 | 0% | 0% | 3 |
| Panel trái | 1.66 | 2.3% | 1.8% | 176 |
| Preview box | 2.46 | 4.7% | 3.7% | 176 |

Kết luận: bố cục và toàn bộ chrome (viền, radius, chữ, chip, dock, card) trùng khớp
— sai khác tối đa 1–3 mức màu. Cạnh cấu trúc của cả ảnh khớp **98.26%** trong
2px; riêng preview box, khi loại vùng hạt aura đang bay, **2197/2197 cạnh khớp
100%**, và body strip cho shift tối ưu dx=dy=0 (mean diff 3.60) — model cùng góc
quay, cùng pose, cùng scale.

Khác biệt thật, tất cả đều ≤0.5% diện tích ảnh:

1. Hạt aura quanh model ở pha animation khác nhau (6835 px >24, 0.47%; 1161 cạnh
   trong vùng hạt chỉ khớp 50% vì hạt đã di chuyển). Đây là animation theo thời
   gian, không phải loader.
2. Bóng đổ/AA trên thân model lệch vài mức màu (mean 3.6 trong body strip).
3. Nền wallpaper mờ dưới lớp glass lệch ≤3 mức màu — OptiFine vẽ backdrop menu
   hơi khác, nhưng lớp blur vẫn có texture thật: panel phải vẫn giữ vân xoáy của
   wallpaper và HF energy trong panel bằng nhau (4.32 vs 4.30), nên không phải
   nhánh fallback fill phẳng.

## 02/12/2026 — Wardrobe: dựng lại giao diện, preview 3D, preset

`WardrobeScene` còn là adapter lifecycle/input (~150 dòng). Giao diện mới nằm ở
`WardrobeView`: chrome vẽ bằng shader SDF (GLSL 120), chữ/icon/thumbnail bằng
NanoVG, model 3D thật do `PreviewPlayer` vẽ, favorite + 5 preset lưu JSON qua
`WardrobeStore`. Danh mục/preview lấy dữ liệu từ `WardrobeCatalog` bọc
`WardrobeInventory`/`WardrobeItems` nên trạng thái worn vẫn là nguồn duy nhất.

`JAVA_TOOL_OPTIONS=-Dmixclient.uicapture.mainmenu=true ./gradlew smokeTest --offline`:
**MIXCLIENT_SMOKE_OK**. Bộ assert cũ giữ nguyên và đều qua:
search `cape` = 16, worn-only 11/251, wear 9→10, take-off →9, focus, hover,
collapse section, empty state, `isPreviewReady()` = true. 8 ảnh wardrobe:
`ui-mainmenu-wardrobe`, `-search`, `-effects`, `-worn`, `-focus`, `-hover`,
`-sections`, `-empty`.

Giới hạn: lượt này chỉ chạy nhánh plain của smoke, chưa chạy lại matrix
3 loader; chưa đo frame time và chưa xem ở GUI scale khác 2.

## 01/12/2026 — Wardrobe: inventory tách khỏi scene

`WardrobeInventory` nhận dữ liệu/thao tác, `WardrobeScene` còn render + input.
Build lại và chạy `node tools/smoke-matrix.mjs --mainmenu`:

| Chế độ | Kết quả | Ảnh |
|---|---|---:|
| Plain | PASS | 7 |
| Forge | PASS | 7 |
| OptiFine | PASS | 7 |

Cùng bộ assert như lượt trước (`search "cape" matches=16`, `worn-only
matches=11 before=251`, `wear 9->10`, `take-off ->9`, `preview ready=true`).
Thư mục `build/smoke/2026-12-01T13-04-19-078Z-mainmenu/`.

## 01/12/2026 — Wardrobe: wear/take-off, keyboard focus, i18n

Bổ sung vào nhánh `--mainmenu`:

- `ui-mainmenu-wardrobe-focus`: đặt focus bàn phím lên card Trail/Comet rồi chụp.
- Assert mặc/tháo qua hook `setEntryWornForTest`: đưa Comet về trạng thái tắt,
  đo tổng worn, mặc (phải +1), tháo (phải về như cũ). Log
  `wardrobe wear: before=9 after=10`, `wardrobe take-off: after=9`.
- Chuỗi UI của wardrobe chuyển sang `text.wardrobe.*`; ảnh xác nhận rail hiển
  thị "Kill Effect/Hit Effect/Target Aura/Dynamic Skies" qua bảng dịch.

Build `gradlew dist --offline --no-parallel --max-workers=1`, sau đó
`node tools/smoke-matrix.mjs --mainmenu`:

| Chế độ | Kết quả | Ảnh |
|---|---|---:|
| Plain | PASS | 7 |
| Forge | PASS | 7 |
| OptiFine | PASS | 7 |

Thư mục `build/smoke/2026-12-01T12-49-32-616Z-mainmenu/`. Lượt trước
`2026-12-01T12-33-06-638Z-mainmenu` trượt plain do assert mặc/tháo giả định
Comet chưa mặc trong profile smoke; đã sửa bằng cách đưa card về trạng thái
xác định trước khi đo.

## 01/12/2026 — Wardrobe: preview cape, tile family, Worn only

Nhánh `--mainmenu` thêm hai ảnh: `ui-mainmenu-wardrobe-effects` (cuộn xuống
nhóm effect) và `ui-mainmenu-wardrobe-worn` (bật lọc Worn only). Assert mới:
`wardrobe worn-only matches=<n> before=<total>` phải có `0 < n < total`.

Build `gradlew dist --offline --no-parallel --max-workers=1`, sau đó
`node tools/smoke-matrix.mjs --mainmenu`:

| Chế độ | Kết quả | Ảnh |
|---|---|---:|
| Plain | PASS | 6 |
| Forge | PASS | 6 |
| OptiFine | PASS | 6 |

Log: `wardrobe search "cape" matches=16`, `wardrobe search still matches=16`,
`wardrobe worn-only matches=11 before=251`, `[wardrobe] preview pixels: ...
ready=true`. Thư mục `build/smoke/2026-12-01T12-20-01-086Z-mainmenu/`.
Đã xem ảnh plain/Forge: scrollbar không còn đè cột card cuối, tile theo
family đọc được, chip Worn only có viền accent khi bật, badge Premium nằm
trên card cape premium.

Hai lượt trung gian: `2026-12-01T12-01-53-874Z-mainmenu` (trước khi giữ chỗ
scrollbar) và `2026-12-01T12-12-01-460Z-mainmenu` (trước bộ lọc Worn only),
cả hai cũng PASS cả ba loader.

## 01/12/2026 — Kiểm tra 4 mode Spotify trong smoke

Thêm vào `UiCapture` một chuỗi kiểm tra chạy trong smoke mặc định, không cần phiên
SMTC thật: fixture ghi snapshot Spotify giả (`Mix Client Smoke`, position 42 s,
duration 215 s) và ba dòng LRC ở 40/50/60 s. Mỗi mode được assert hình học và
`GL error == 0`; nếu sai, `fail()` in `MIXCLIENT_SMOKE_FAIL` và không có
`MIXCLIENT_SMOKE_OK`.

| Mode | Assert | Log thực tế |
|---|---|---|
| Card | 240×75 ở scale 1.0, bounds khớp, `open ≥ 0.75`, không phải island/adapt/lyric | `Spotify mode card geometry=240x75 bounds=[60, 60, 240, 75] open=1.0` |
| Island mở rộng | 240×75, `open ≥ 0.75` | `Spotify mode island-expanded geometry=240x75 open=1.0` |
| Island thu gọn | `ISLAND_W×ISLAND_H` (214×34), bounds khớp, có cover | `Spotify mode island compact geometry=214x34 expected=214x34 bounds=[60, 60, 214, 34] art=910` |
| Adapt | width 164–300, height 46 khi chưa bật lyric | `Spotify mode adapt geometry=164x46 expected width=164..300 height=46 art=911` |
| Adapt + lyric | đúng 3 dòng, panel cao hơn base | `Spotify mode adapt lyrics=3 height=86` |
| Lyric | cao 34, width 120–400, `showing=true`, đúng câu fixture | `Spotify mode lyric geometry=163x34 expected height=34 width=120..400 showing=true text="First smoke lyric"` |

Kết quả: `./gradlew smokeTest --offline` → exit code 0, `BUILD SUCCESSFUL in 2m 33s`,
`MIXCLIENT_SMOKE_OK`, marker tổng hợp
`[uicapture] Spotify modes verified card=true island=true adapt=true lyric=true lyricLines=3`.
Sáu ảnh `ui-spotify-card`, `ui-spotify-island-expanded`, `ui-spotify-island`,
`ui-spotify-adapt`, `ui-spotify-adapt-lyrics`, `ui-spotify-lyric` nằm trong
`.mixclient/smoke/screenshots/`. `tools/smoke-matrix.mjs` fail nếu thiếu marker
trên ở chế độ không phải `--mainmenu`.

Trong lúc viết test phát hiện assertion cũ trong nhánh `-Dmixclient.uicapture.spotify`
ghi card cao 73 px; chiều cao thật là **75** (`HEIGHT_FULL`), đã sửa cả hai nhánh.
Lượt này chỉ chạy **plain**; chưa chạy lại Forge/OptiFine, chưa xem ảnh, nên báo
cáo chỉ khẳng định hình học và số dòng lyric, không khẳng định thẩm mỹ.

## 01/12/2026 — Sau sửa event bus / glass

Client **1.8.12**, launcher Electron **1.9.18**, JDK 8u512, Windows x64.
Build bằng `gradlew.bat regressionTest dist --offline`, sau đó chạy
`node tools/smoke-matrix.mjs`. Đầu ra:
`build/smoke/2026-12-01T04-31-22-900Z/`.

| Chế độ | Kết quả | Thời gian | Ảnh |
|---|---|---:|---:|
| Plain | PASS | 75,2s | 11 |
| Forge | PASS | 87,9s | 11 |
| OptiFine | PASS | 76,6s | 11 |

Cả ba có exit code 0, marker thành công và world ready; không thiếu ảnh,
không có lỗi Mixin/NPE/wardrobe model draw hoặc crash report mà harness phát
hiện. Plain và Forge có marker `live glass texture size OK`, xác nhận image
NanoVG khai báo đúng kích thước texture framebuffer. OptiFine đang bật Fast
Render nên dùng wallpaper blur fallback; lượt này không xác minh live FBO của
OptiFine.

`build.json` lưu phiên bản và SHA-256 các JAR. Baseline trước build lại ở
`build/smoke/2026-12-01T04-24-46-282Z/` cũng đạt cả ba. Kết quả cũ ngày 30/11 ở
`build/smoke/2026-11-30T06-56-11-656Z/` có OptiFine trượt với exit
`-805306369`; lỗi đó chưa tái hiện trong hai matrix ngày 01/12, không kết luận
đã truy nguyên hoặc sửa nó.

Kiểm tra bổ sung: event bus **11 kiểm tra đạt**, launcher/renderer **13/13 đạt**
với mock Electron/React hooks/Java/mạng, cập nhật **42/42 đạt**, Vite build đạt.
Các test logic không thay thế đăng nhập Microsoft thật, kiểm tra DOM hoặc
khởi chạy từ ứng dụng đã đóng gói. Chưa build/cài NSIS cho bản sửa này.

Mainmenu-only chạy riêng sau matrix cũng đạt: click Accounts → Esc → Wardrobe,
live glass hợp lệ, wardrobe `glError=0`, ảnh Accounts và Wardrobe khác SHA-256.
Log/ảnh/kết quả ở `build/smoke/2026-12-01-mainmenu-regression/`.
**Giới hạn của lượt này:** lúc đó chưa kiểm tra pixel preview. Xem ảnh phát
hiện model scale gấp đôi và ánh sáng tối dù `glError=0`. Đã bổ sung kiểm tra
pixel trong nhánh mainmenu và sửa scale/normal/texture state; lượt thử trung
gian bị kiểm tra màu đánh trượt được lưu ở
`build/smoke/2026-12-01-preview-failure/`. Kết quả của bản sửa preview cuối
được ghi riêng, không dùng lượt marker-only này làm bằng chứng preview đúng.

Mainmenu matrix trung gian `build/smoke/2026-12-01T05-00-55-342Z-mainmenu/`
trượt cả ba chế độ vì `previewVerified=false`/marker pixel thất bại, không
timeout, không thiếu ảnh, không có lỗi Mixin/NPE. Ảnh xác nhận kích thước và
ánh sáng đã sửa nhưng hướng nhìn cố định đang quay lưng; source sau đó đã bỏ
góc bù 180°. Các lỗi quét entry đa phiên bản của Forge trong log là chẩn đoán
legacy đã biết, không phải nguyên nhân fail của lượt này.

Plain mainmenu sau bỏ góc bù đã pass: `changed=75032 colored=2914
sourceColored=true ready=true` và `MIXCLIENT_SMOKE_OK`. Ảnh đã xem trực tiếp
có mặt trước/texture, vừa khung preview và không còn hai footer chồng nhau.

Matrix cuối sau sửa góc nhìn ở
`build/smoke/2026-12-01T05-18-54-157Z-mainmenu/`:

| Loader | Kết quả | Thời gian | Ảnh | Pixel preview |
|---|---|---:|---:|---|
| Plain | PASS | 119,7s | 3 | verified |
| Forge | PASS | 158,2s | 3 | verified |
| OptiFine | PASS | 109,2s | 3 | verified |

Cả ba exit code 0, không timeout/ảnh thiếu/lỗi Mixin/NPE/model draw/crash
report; ảnh Accounts và Wardrobe khác hash. Đã xem ảnh Forge và OptiFine:
model hướng mặt ra camera, nằm vừa khung và texture hiển thị. Forge vẫn ghi
cảnh báo đã biết về package sealing và entry đa phiên bản, nhưng test vẫn đạt.

Cảnh báo package sealing LWJGL và quét entry đa phiên bản của Forge cũ vẫn
còn; `shutdownDisplayError` false ở cả ba lượt. Các giới hạn tương tác thực,
fullscreen/Fast Render tùy cấu hình và khôi phục profile ở báo cáo lịch sử
bên dưới vẫn cần kiểm tra riêng.

## Lịch sử — 25/11/2026

Client 1.8.2, Java 8u512, Windows x64. Build bằng `gradlew.bat dist --offline`,
chạy `npm run smoke:matrix` trong `launcher-desktop`.

Lượt cuối trước khi gỡ Dango: `build/smoke/2026-11-25T07-24-42-262Z/`. Lượt sau
khi gỡ Dango + nhạc v2 + main menu mới: `build/smoke/2026-11-25T09-46-11-695Z/` —
cả ba chế độ đều PASS, có `ui-mainmenu` trong bộ ảnh. Ảnh main menu của lượt
matrix đó vẫn còn dính splash logo (frame chụp nằm quá sớm); đã dời frame xuống
tick 46 và xác minh lại bằng `gradlew smokeTest` (plain) — ảnh chính xác nằm ở
`.mixclient/smoke/screenshots/ui-mainmenu`. `build.json` lưu hash JAR;
`results.json` và thư mục từng chế độ lưu chẩn đoán, log và ảnh. Đây là đầu ra
cục bộ bị bỏ qua bởi Git; chạy lại lệnh trên để tạo bằng chứng mới.

| Lượt | Chế độ | Chuỗi smoke | Ảnh |
|---|---|---|---:|
| 07-24 (trước gỡ Dango) | Plain / Forge / OptiFine | Đạt / Đạt / Đạt | 11 / 11 / 11 |
| 09-46 (sau gỡ Dango, nhạc v2, menu mới) | Plain / Forge / OptiFine | Đạt / Đạt / Đạt | 11 / 11 / 11 |

## Các sửa đổi được xác minh

- Hook `renderSky` từng nhắm cả overload `(float, int)` và
  `(WorldRenderer, float, boolean)`, gây `InvalidInjectionException`.
  Chỉ định `renderSky(FI)V` loại bỏ lỗi áp Mixin ở cả ba chế độ.
- Một lượt Forge crash tại `lwjgl_stb.dll`, stack qua
  `ScreenshotManager → AssetManager.loadImage → STBImage.stbi_load_from_memory`.
  Ảnh bitmap hiện giải mã bằng Java ImageIO; buffer RGBA upload NanoVG dùng
  cấp phát/giải phóng tường minh trong `finally`. Lượt cuối không còn đi qua
  đường giải mã STB này và không ghi nhận crash native. Chưa xác định đầy đủ
  nguyên nhân bên trong bộ giải mã native cũ.
- Công cụ smoke lưu riêng ảnh/log mới, kiểm tra world, marker, ảnh bắt buộc,
  lỗi Mixin và crash report; giới hạn 180 giây cho mỗi chế độ.

## Kiểm tra riêng: khởi chạy qua stdin (25/11/2026)

Sau khi bỏ `launch.json`, cấu hình launch (kèm session token) đi vào
`MixClient-Launcher.jar --launch-stdin` qua stdin. Một lượt smoke riêng chạy
đúng đường này với loader OptiFine: thoát mã 0 sau 75,1 giây, có
`MIXCLIENT_SMOKE_OK`, không có `Mixin apply failed`, không có chuỗi giống token
trong log (`logs/stdin-smoke.log`). Cùng lượt đó gieo một tài khoản kiểu launcher
giả vào `smoke/mixclient/Account.json`: sau lượt, bản ghi đó bị xóa và tài khoản
còn lại giữ nguyên. Lượt này dùng token giả `0`, nên nó không xác minh hành vi
với token Microsoft thật. Kết quả cập nhật (chữ ký, ghim URL) được kiểm tra bởi
`tools/update-test/run.mjs` (42/42) và `tools/update-test/packaged.mjs --baked`
(6/6) trên bản đóng gói dựng trước khi `LauncherMain` có bộ chuyển kiểu `File`.

## Wardrobe: port bảng màu Lucent "Midnight Cyan" (02/12/2026)

Lấy đúng token từ `ThemeManager` của SILENCE-SIMSOOL/Lucent (theme
"Midnight Cyan": nền `#0A0C13`/`#06080E`, accent `#00D2FF`, accent phụ
`#A5B4FC`, chữ `#FFFFFF`/`#DDDDDD`/`#999999`, viền `#33FFFFFF`, divider
`#1AFFFFFF`) và thay bộ hằng số palette trong `WardrobeView`. Layout, hit-test
và hành vi không đổi; độ đục của panel/card giữ theo bản cũ vì Lucent dùng các
lớp đó cho hàng cài đặt nhỏ, không dùng cho card thumbnail.

- `./gradlew dist --offline` → BUILD SUCCESSFUL (1m45s).
- `smokeTest --offline` (mainmenu) → `MIXCLIENT_SMOKE_OK`, exit 0, 10 ảnh;
  log có `[wardrobe] preview pixels: ready=true changed=33865 colored=20388`.
- Ảnh `ui-mainmenu-wardrobe`, `-hover`, `-worn` đã xem: accent cyan mới, panel
  gần đen, viền sáng hơn rõ rệt; không thấy lỗi SDF/blur/GL.
- Cài vào Mix Client: `sync-local.ps1 -SkipBuild`, **29/29 file khớp SHA-256**.
- Chưa kiểm chứng: matrix 3 loader cho build này, favorite vàng (profile smoke
  không có item favorite sẵn), GUI scale khác 2.

## Wardrobe: hình học control + font Pretendard theo Lucent (02/12/2026)

**Control.** Port hình học từ `Selector`, `ToggleButton`, `Slider` của Lucent:
- Segmented (Dark/Day/Void, All/Equipped/Favorites): một track chung
  `rgba(0,0,0,60)` + viền `HAIRLINE`, pill đang chọn đặt inset 2px, tô
  `accent@100` (39%) — bỏ kiểu 3 nút rời mỗi nút một viền.
- Classic/Slim: track đổi từ `rgba(12,16,24,200)` sang `rgba(0,0,0,60)`, pill
  chọn `accent@48 → accent@100`.
- Auto Rotate: nhãn căn trái + switch 34×18, track `accent@120` khi bật /
  `rgba(153,153,153,90)` khi tắt, thumb trắng r=7 inset 2px kèm drop shadow 3px.
- Shader/SDF vẫn vẽ toàn bộ như cũ; không thêm primitive mới ngoài shadow thumb.
- **Không có slider giá trị nào trong wardrobe** (chỉ cuộn chuột + zoom), nên
  hình học slider của Lucent (track 6px, thumb r10→11) chưa được áp — không tự
  thêm control mới.

**Font.** Thay Poppins bằng Pretendard (SIL OFL 1.1): tải 5 weight TTF
("alternative" vì bản OTF là CFF, stb_truetype của NanoVG không đọc được), subset
Latin `U+0020-00FF` + punctuation/currency bằng fonttools còn ~33 KB/weight, đặt
tại `assets/minecraft/mixclient/fonts/pretendard-*.ttf`; `Fonts.LIGHT/REGULAR/
MEDIUM/DEMIBOLD/BOLD` trỏ sang file mới. Fallback tiếng Việt (InterViet) và CJK
(MiSans) giữ nguyên. Kèm `Pretendard-OFL.txt` trong cùng thư mục.

- `./gradlew dist --offline` → BUILD SUCCESSFUL (1m23s).
- `smokeTest --offline` (mainmenu) → `MIXCLIENT_SMOKE_OK`, exit 0, 10 ảnh;
  không có exception load font (FontManager ném RuntimeException nếu nạp lỗi).
- Ảnh `ui-mainmenu` + `ui-mainmenu-wardrobe` đã xem: track segmented, pill cyan,
  switch có thumb trắng + bóng, chữ đổi sang Pretendard rõ ở wordmark.
- Cài vào Mix Client: **29/29 file khớp SHA-256**.
- Chưa kiểm chứng: tiếng Việt/Trung/Nhật sau khi đổi font (smoke chỉ chạy en),
  matrix 3 loader cho build này, GUI scale ≠ 2, favorite vàng.
- File Poppins cũ vẫn còn trong resources nhưng không còn được tham chiếu
  (~0,79 MB, có thể xoá sau khi xác nhận không còn dùng).

## Wardrobe: bỏ dock/preset, đồng bộ nút với main menu, aura ra sau nhân vật (03/12/2026)

- Bỏ hàng **EQUIPPED** (dock icon) ở đầu panel phải: xoá `buildDock`, phần vẽ
  trong `drawType`, nhánh cuộn chuột và toàn bộ field `dock*`. Toolbar giờ là
  hàng đầu tiên của panel (`toolbarY = rightY + 26`), rail/grid tự dãn theo.
- Bỏ cụm preset **1–5** ở header: xoá hit `Hit.PRESET`, nhãn, tooltip và
  `handlePreset`; nút **Reset All** dời sang phải, rộng 86.
- Nút bấm đồng bộ main menu: `BUTTON_FILL` trắng 12% (hover 31%), viền trắng
  26%, radius 10, nhãn 9 px (Regular/Medium), chữ trắng 217 thay cho xám; áp
  cho Back, Reset All, search, All/Equipped/Favorites, Sort, Classic/Slim,
  Auto Rotate, Reset Pose, Clear search. Pill đang chọn vẫn màu accent cyan.
- Sửa "nhìn xuyên qua skin": aura + hạt glow trước đây được vẽ ở type pass,
  tức là **sau** model 3D, nên hạt nằm đè lên thân nhân vật. Nay chúng có pass
  NanoVG riêng (`drawShowcaseGlow`) chạy **trước** `preview.draw`, nên thân
  che hạt đúng thứ tự. `PreviewPlayer` cũng ghim `glDepthFunc(GL_LEQUAL)`
  trong lúc vẽ model và khôi phục lại sau đó, tránh trường hợp depth func
  còn sót `GL_GEQUAL` làm mặt sau thắng mặt trước.
- `./gradlew compileJava --offline` → exit 0; `./gradlew dist --offline` → exit 0
  (`MixClient.jar` 108.657.996 B, SHA-256 `2fe366bc…5658e36`).
- `smokeTest --offline` (mainmenu) → `MIXCLIENT_SMOKE_OK`, exit 0, 10 ảnh.
  Đã xem `ui-mainmenu-wardrobe` + `-worn`: không còn dock, không còn preset,
  nút cùng tông trắng với main menu, hạt aura bị thân che ở chỗ chồng lên.
- Cài vào Mix Client: **29/29 file khớp SHA-256**.
- Chưa kiểm chứng: skin tối (như `helpezin`) trên nền tối trong game thật,
  GUI scale ≠ 2, hover của Reset Pose khi chạy thật (smoke không hover),
  và toàn bộ thay đổi vẫn chưa commit.

## Wardrobe: quay lại bản dựng theo panel Account (03/12/2026)

- Khôi phục `WardrobeScene.java` từ HEAD (`git checkout HEAD -- …/WardrobeScene.java`),
  tức bản "Accounts panel ported one to one": chrome 18 px margin, Back pill 62x26
  radius 13, cột trái `clamp(170, 222, width * 0.24)` là card preview 3D
  (Classic/Slim, Rotate, tên + loại account), card phải là inventory
  (Cosmetics, Worn only, search, rail category, lưới card). Không có aura/hạt
  chạy quanh model, không có hàng EQUIPPED, không có preset 1–5.
- Giao diện Lucent (WardrobeView + WardrobeCatalog + package `gui/wardrobe`)
  đã **xoá hẳn** khỏi máy theo yêu cầu: không còn trong source tree, trong
  `tools/`, hay trong `%TEMP%`; các thư mục class rỗng còn sót trong `build/`
  cũng đã xoá nên jar không còn entry `mix/client/mixui/gui/wardrobe/` nào.
  Không file nguồn nào còn tham chiếu tới chúng.
- `UiCapture` và `tools/smoke-matrix.mjs` trả về HEAD: 28 dòng hook + 3 ảnh
  (hover/sections/empty) chỉ phục vụ UI mới, bản cũ dùng bộ hook riêng
  (`focusForTest`, `activateEntryForTest`, `setWornOnlyForTest`…).
- `WardrobeInventory` trả về HEAD: bỏ hẳn `ToastSink`/`setToastSink` và helper
  `toast()` (chỉ bản Lucent dùng), khôi phục toàn bộ lời gọi
  `getNotificationManager().post("Wardrobe", …)` như cũ.
- `TranslateText` + `en/cn/ja.properties` trả về HEAD: bỏ 3 key chỉ bản Lucent
  dùng và không còn tham chiếu nào — `WARDROBE_WORN` (`text.wardrobe.worn`),
  `WARDROBE_CLEAR_SEARCH` (`text.wardrobe.clearsearch`), `WARDROBE_SHOW_ALL`
  (`text.wardrobe.showall`). Quét lại toàn bộ enum: 210 key, không còn key
  `WARDROBE_*` nào chết; các key cũ đang dùng (`WARDROBE_WORN_ONLY`,
  `WARDROBE_PASTED`, `WARDROBE_PLAYER`…) giữ nguyên.
- `./gradlew compileJava --offline` exit 0; `dist --offline` exit 0
  (`MixClient.jar` 108.611.048 B, SHA-256 `8ed3963a…08cfd8b3`, không còn
  `WardrobeView`/`WardrobeCatalog`/`gui.wardrobe` trong jar).
- `smokeTest --offline` → `MIXCLIENT_SMOKE_OK`, exit 0; log
  `[wardrobe] preview pixels: … ready=true`. Đã xem `ui-mainmenu-wardrobe`
  và `-worn`: đúng bố cục cũ (model 3D bên trái, inventory bên phải), model
  đứng yên không có hiệu ứng bay quanh.
- Cài vào Mix Client: **29/29 file khớp SHA-256**.
- Lưu ý: font vẫn là Pretendard, các thay đổi palette/control Lucent trong
  bản mới không còn áp dụng. Lỗi "nhìn xuyên qua skin" của bản Lucent không
  còn trong build này; bản cũ dùng đường render riêng của `WardrobeScene`.

## Vấn đề còn lại và giới hạn

- Cả ba chế độ vẫn ghi cảnh báo package sealing LWJGL.
- Forge cũ báo lỗi đọc một số entry `META-INF/versions` của thư viện mới.
- Dango đã bị gỡ hoàn toàn khỏi client (nguồn, jar, mixin, assets), nên các ghi chép
  về Dango bridge cũ phía dưới chỉ còn giá trị lịch sử.
- Một lượt Forge trước đó có `Display not created` lúc server tắt; lượt cuối
  không tái hiện, chưa coi lỗi đó đã được sửa.
- Thời gian plain tăng từ khoảng 98 lên 152 giây giữa các lượt trước/sau
  thay đổi giải mã ảnh. Cần đo riêng chi phí preload screenshot trước khi
  kết luận về hiệu năng; chưa có benchmark có kiểm soát.
- Chưa kiểm tra lại fullscreen/Fast Render, đăng nhập Microsoft, máy chủ,
  kéo thả HUD hoặc khôi phục profile qua lần khởi động mới.
- Bộ cài tạo ở bước phát hành trước chưa chứa các sửa đổi Java của lượt này;
  cần đóng gói lại qua `npm run dist:win` trước khi phân phối.
