# Phát hành Mix Client

Yêu cầu: JDK 8 (`java` và `javac` trên PATH), Node.js 20+, dependencies trong
`launcher-desktop/node_modules`, Minecraft 1.8.9 và MCP mappings đã được cài theo
`HANDOFF.md`. Cần JAR OptiFine trong `optifine/`; thư mục này không lưu trong Git.
Đóng gói cần thêm JRE ở `launcher-desktop/jre/bin/java.exe`.

Chạy từ `launcher-desktop`:

```powershell
# Build và kiểm tra tài nguyên, chưa đóng gói
npm run release:prepare -- --offline

# Build và tạo thư mục ứng dụng Windows
npm run pack -- --offline

# Build và tạo bộ cài NSIS
npm run dist:win -- --offline
```

Bỏ `--offline` nếu cần tải dependencies Gradle. `npm run build` chỉ build giao
diện để phát triển; lệnh phát hành là `pack` hoặc `dist:win`.

## Linux

Chạy trên máy Linux (JDK 8, Node.js 20+, jar vanilla 1.8.9 ở
`~/.minecraft/versions/1.8.9/` hoặc `MIXCLIENT_MC_JAR`, JAR OptiFine trong
`optifine/`):

```bash
# Thư mục ứng dụng linux-unpacked
npm run pack:linux:dir -- --offline

# AppImage + .deb
npm run dist:linux -- --offline
```

JRE Linux đặt tại `launcher-desktop/jre/` (`bin/java`) sẽ được đóng kèm vào cả
hai gói; thiếu JRE thì gói dùng Java 8 x64 của hệ thống khi chạy lần đầu.
Bản cài AppImage/.deb nằm ở thư mục chỉ-đọc nên launcher không tự thay
`app.asar`: cập nhật bằng cách cài gói mới. Thư mục `linux-unpacked` (ghi
được) vẫn tự cập nhật qua ASAR như bản Windows portable.

Pipeline xóa `build/dist` cũ, chạy Gradle `dist`, kiểm tra phiên bản client,
các JAR chính và OptiFine, rồi build renderer trước khi chạy electron-builder.
Nếu một bước lỗi, pipeline dừng và không chạy bước đóng gói tiếp theo.
Không chạy pipeline đồng thời với một lần build hay khởi chạy game khác.
Pipeline luôn dùng `--no-parallel --max-workers=1` để không chạy nhiều JVM remap
ngốn bộ nhớ cùng lúc, kể cả khi `gradle.properties` cho phép parallel.

`build/release-receipt.json` ghi phiên bản client/launcher và SHA-256 của các
tệp game, renderer vừa chuẩn bị. Mỗi lần đóng gói dùng thư mục riêng
`launcher-desktop/release/<launcher-version>-<uuid>/` và in đường dẫn khi xong,
tránh ghi đè `app.asar` của bản launcher đang mở.
Phiên bản client lấy từ `build.gradle`; phiên bản launcher lấy từ
`launcher-desktop/package.json`, hai phiên bản không cần trùng nhau.

## Chữ ký manifest và nguồn cập nhật

Launcher chỉ cài đặt từ manifest có chữ ký Ed25519. Khóa công khai nằm trong
`launcher-desktop/electron/update.js` (`UPDATE_PUBLIC_KEY_HEX`, `UPDATE_KEY_ID`);
khóa riêng không được đưa vào repo.

```powershell
# một lần cho cả dự án: tạo cặp khóa (từ chối ghi đè nếu đã có)
node tools/make-update-key.mjs

# Không bắt buộc: ghi đè nguồn mặc định bằng CDN riêng
$env:MIXCLIENT_UPDATE_URL='https://cdn.example.com/mixclient/update.json'
npm run dist:win -- --offline

# tạo manifest cho build vừa chuẩn bị (tự ký bằng khóa mặc định)
npm run manifest -- --base https://cdn.example.com/mixclient --changelog "..."

# kiểm tra một manifest bất kỳ
node tools/sign-update-manifest.mjs --verify build/dist/update.json
```

Khóa riêng mặc định ở `%APPDATA%\.mixclient\signing\mixclient-update-ed25519.pem`
(ghi đè bằng `--sign-key <file>` hoặc biến `MIXCLIENT_UPDATE_KEY`). **Cần sao lưu
khóa này**: mất khóa thì mọi launcher đã cài không còn chấp nhận bản cập nhật
nào, phải phát hành bản cài mới mang khóa khác. Để xoay khóa: phát hành trước một
bản launcher mang khóa mới, rồi mới ký bằng khóa mới.

Từ launcher **1.9.19**, mọi lệnh release mặc định nhúng nguồn GitHub bên dưới;
để trống `MIXCLIENT_UPDATE_URL` không còn vô tình tạo bản không có feed.
`--offline` chỉ áp dụng cho Gradle, **không tắt cập nhật**. Muốn một gói test
không có nguồn cập nhật thì truyền `--no-updates` rõ ràng.

`MIXCLIENT_UPDATE_URL` chỉ có tác dụng lúc đóng gói: pipeline ghi nó vào
`launcher-desktop/electron/update-config.json`, file này đi vào `app.asar` và
còn được ghi vào `build/release-receipt.json`. Bản đã đóng gói không đọc biến môi
trường này khi chạy. Override `updateUrl` đã lưu trong `launcher.json` vẫn được
giữ, nhưng manifest ở đó cũng phải có chữ ký. `tools/make-update-manifest.mjs` dừng với lỗi
nếu không tìm thấy khóa, nên không thể tạo ra manifest không chữ ký.

Sau khi đóng gói, kiểm tra bản đã đóng gói nhận được cập nhật từ URL đã ghim:

```powershell
$env:MIXCLIENT_UPDATE_URL='http://127.0.0.1:18765/update.json'
npm run pack -- --offline          # in ra thư mục kết quả
node tools/update-test/packaged.mjs <thư mục kết quả>/win-unpacked --baked
```

Đây là kiểm tra build và tài nguyên. Trước khi phát hành, vẫn cần smoke test
plain, Forge, OptiFine và kiểm tra đăng nhập/khởi chạy từ ứng dụng đã đóng gói.
Các lệnh trên không tự upload hoặc công bố bản phát hành.

## GitHub Releases auto-update

Repo release hiện tại: `luongkun/mix-client`. URL ổn định cho launcher là
`https://github.com/luongkun/mix-client/releases/latest/download/update.json`.
Tăng version phần thực sự thay đổi: client trong `build.gradle`, launcher trong
`launcher-desktop/package.json` và root version trong `package-lock.json`.

```powershell
# Build launcher; nguồn GitHub mặc định đã được nhúng
npm run dist:win -- --offline

# Ký manifest; --github-release làm phẳng tên asset cho GitHub Releases
node ../tools/make-update-manifest.mjs `
  --base https://github.com/luongkun/mix-client/releases/download/v<launcher-version> `
  --launcher release/<version-uuid>/win-unpacked/resources `
  --installer release/<version-uuid>/MixClient-Setup-<launcher-version>.exe `
  --github-release --changelog "..."

# Tạo release nháp và upload asset (không publish)
node ../tools/publish-github-release.mjs --tag v<launcher-version> `
  --launcher release/<version-uuid>/win-unpacked/resources `
  --installer release/<version-uuid>/MixClient-Setup-<launcher-version>.exe

# Sau khi duyệt: publish và mark là Latest
node ../tools/publish-github-release.mjs --tag v<launcher-version> `
  --launcher release/<version-uuid>/win-unpacked/resources `
  --installer release/<version-uuid>/MixClient-Setup-<launcher-version>.exe --publish
```

Private key chỉ nằm ở `%APPDATA%\.mixclient\signing\`; không upload key lên repo.
Manifest nằm ở URL `latest/download/update.json`, nhưng URL của từng artifact
nên ghim vào tag như ví dụ để một lượt tải không bị đổi sang bytes của release
khác khi Latest thay đổi. Tool publish kiểm tra chữ ký, hash/size, URL và trùng
tên asset trước khi gọi GitHub; chỉ sửa release nháp, từ chối ghi đè release đã
public. Các artifact upload trước, `update.json` upload cuối rồi mới publish.

### Hai đường cập nhật launcher

- `--installer <setup.exe>` đưa URL, size và SHA-256 của NSIS EXE vào payload đã
  ký; mặc định `launcher.mode = "installer"`. Khi thoát ứng dụng, helper đợi PID
  launcher kết thúc, kiểm tra bytes lần nữa rồi chạy NSIS `/S --updated
  /currentuser --keep-shortcuts /D=<thư mục đang cài>`; tự restart hoặc nút
  **Restart & update** thêm `--force-run`. Đây là tham số electron-builder, không dùng `/UPDATE /R`
  của Tauri. Không tự chạy bộ cài trong lúc game/maintenance đang hoạt động.
- `--launcher-mode asar` chọn gói nhỏ khi runtime khớp. `release-runtime.json`
  của pipeline được đóng vào `resources/update-runtime.json`, ghi phiên bản
  Electron, hash cây JRE và hash `MixClient-Launcher.jar`. Bản cũ thiếu receipt
  được đo trực tiếp hash bridge/JRE một lần mỗi phiên, không mặc định ép cài lại
  runtime giống hệt. Nếu runtime không khớp manifest thì chuyển sang installer;
  không có installer thì báo cập nhật thủ
  công thay vì ghép app mới với runtime cũ.
- Bản portable tuyệt đối không chạy NSIS. Nó chỉ nhận ASAR khi runtime tương
  thích; nếu không thì báo cần thư mục portable mới, không di chuyển dữ liệu.
- Trạng thái ở `<userData>/update/`: file pending, `launcher-attempt.json`, `installer-attempt.json`,
  `apply-installer.log`, `installer-helper-output.log`. Bản đã thử mà chưa xác
  nhận không tự chạy lại; người chơi bấm **Restart & update** để retry. Launcher
  mới xác nhận version và dọn pending sau khi cài thành công. Installer không có
  rollback toàn bộ ứng dụng; log/ledger chỉ ghi nhận kết quả. ASAR và file client
  vẫn giữ đường rollback riêng.

### Manifest và kiểm tra trước Play

Manifest mới có `sequence` tăng dần, mặc định theo epoch milliseconds (có thể
truyền `--sequence`). Generator từ chối sequence không tăng so với output đã ký
trước đó. Launcher cache nguyên envelope theo URL + key ID, xác minh lại chữ ký,
không nhận sequence thấp hơn hoặc payload khác cùng sequence. Manifest cũ dùng
`generatedAt` làm mốc tương thích. Khi lỗi mạng, cache dưới 24 giờ có thể được
dùng; chữ ký sai/manifest lỗi/replay trực tuyến không được che bằng cache.

Từ launcher 1.9.20, renderer đăng ký event trước rồi gửi `update:ready`; main
giữ snapshot trạng thái/progress có revision để reload hoặc IPC ban đầu trả chậm
không làm mất panel. Phát hiện bản mới tự mở panel có %, bytes và tốc độ; xác
minh xong đếm ngược 5 giây rồi tự đóng/mở launcher. Ưu tiên launcher trước client;
không khởi chạy Minecraft qua một bản launcher đang chuẩn bị restart. Khi game
hoặc maintenance đang chạy, hoãn cập nhật/restart đến khi nhả khóa. Kiểm tra lại
mỗi 60 giây và khi cửa sổ lấy focus (chặn gọi dồn trong 15 giây). ASAR/installer
đã thử thất bại không tự restart lặp; nút retry là thao tác rõ ràng của người chơi.
Các quy tắc đối chiếu với repo tham khảo được ghi tại `tools/update-test/REFERENCE-FLOW.md`.

Mặc định bấm Play kiểm tra lại bằng cùng khóa launch,
và nếu cùng version thì kiểm tra hash file client managed để sửa file hỏng. Tắt
client auto-update không còn tự sửa client ở bước này. Có thể tắt riêng kiểm tra
trước Play và cập nhật launcher. Lỗi feed giữ build đã cài; Cancel hủy fetch/tải
trong lượt chuẩn bị và không khởi chạy Java.

```powershell
# Feed loopback có ký, manifest generator và helper ASAR/installer với fixture
npm run test:updater
npm run test:regression
```

`launcher-handoff.mjs` chạy Electron thật từ ASAR fixture, tự đếm ngược, thay
archive sau khi parent thoát rồi tự mở lại version mới; không sửa bản Programs.
Test installer chỉ biên dịch/chạy một EXE fixture trong thư mục tạm, không chạy
NSIS thật, không sửa bản cài/registry/shortcut. Trước phát hành vẫn phải kiểm tra
NSIS upgrade trên một máy/VM thử nghiệm riêng.

## Kiểm tra runtime

Sau khi chuẩn bị bản build, chạy từ `launcher-desktop`:

```powershell
npm run smoke:matrix

# Accounts -> Esc -> Wardrobe, trên cùng ba loader
npm run smoke:mainmenu
```

Lệnh chạy plain → Forge → OptiFine lần lượt, mỗi chế độ tối đa 180 giây.
Khi quá hạn, chỉ cây tiến trình của lượt test đó bị dừng. Forge phải được cài
trước bằng launcher. Test dùng world và dữ liệu ở `%APPDATA%/.mixclient/smoke`,
không dùng thư mục chơi chính. Không chạy đồng thời nhiều smoke test.

Kết quả ở `build/smoke/<timestamp>/results.json`; từng thư mục chế độ chứa
log của lượt chạy và ảnh mới được tạo. Một lượt chỉ đạt khi exit code bằng 0,
có `MIXCLIENT_SMOKE_OK`, vào world thành công, có các ảnh Home/Modules/Settings/
Music/HUD và không ghi nhận `Mixin apply failed` hay `MIXCLIENT_SMOKE_FAIL`.
`build.json` lưu phiên bản và SHA-256 các JAR được kiểm tra. `dangoUnavailable` không còn tồn tại (Dango đã bị gỡ khỏi client); `diagnostics` ghi
cảnh báo sealing LWJGL, lỗi quét JAR của Forge cũ và lỗi Display khi tắt world.
Các chẩn đoán này không tự làm trượt chuỗi menu/HUD, nên phải đọc cùng kết quả
`passed`, không dùng riêng cờ đó để kết luận runtime không có lỗi.

Smoke xác minh khởi động và chuỗi menu/HUD tự động. Nó chưa xác minh đăng nhập
Microsoft, kết nối máy chủ, kéo thả HUD, hoặc lưu rồi khôi phục profile qua một
lần khởi động mới; cần kiểm tra riêng trước khi gọi bản phát hành là ổn định.

Nhánh `smoke:mainmenu` không tạo world. Nó dùng click thật để mở Accounts, Esc
quay về MainScene, rồi mở Wardrobe; yêu cầu ảnh hai scene khác hash và marker
kiểm tra pixel model. Pixel được so sánh trước/sau render; skin có màu trên
vùng mặt phải tạo được pixel màu trong preview. Ở chế độ capture, preview
đứng yên nhìn thẳng để phép kiểm tra không phụ thuộc tốc độ máy hay góc xoay.
Test vẫn có giới hạn 180 giây mỗi loader và ghi bằng chứng vào thư mục riêng
`build/smoke/<timestamp>-mainmenu/`.

Kiểm tra logic trước khi đóng gói:

```powershell
# Từ gốc repo
.\gradlew.bat regressionTest --offline

# Từ launcher-desktop
npm run test:regression
```

Phạm vi và giới hạn: `tools/regression/README.md`.
