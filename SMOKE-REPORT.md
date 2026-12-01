# Runtime smoke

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
