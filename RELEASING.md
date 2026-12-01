# Phát hành Mix Client trên Windows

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

Pipeline xóa `build/dist` cũ, chạy Gradle `dist`, kiểm tra phiên bản client,
các JAR chính và OptiFine, rồi build renderer trước khi chạy electron-builder.
Nếu một bước lỗi, pipeline dừng và không chạy bước đóng gói tiếp theo.
Không chạy pipeline đồng thời với một lần build hay khởi chạy game khác.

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

# đóng gói kèm nguồn cập nhật; bản không có URL sẽ không tự cập nhật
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

`MIXCLIENT_UPDATE_URL` chỉ có tác dụng lúc đóng gói: pipeline ghi nó vào
`launcher-desktop/electron/update-config.json`, file này đi vào `app.asar` và
còn được ghi vào `build/release-receipt.json`. Bản đã đóng gói không đọc biến môi
trường này khi chạy; người dùng vẫn có thể nhập URL khác trong Settings, nhưng
manifest ở đó cũng phải có chữ ký. `tools/make-update-manifest.mjs` dừng với lỗi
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
Mỗi release phải tăng version trong `build.gradle` và `launcher-desktop/package.json`.

```powershell
# Build launcher với URL update đã nhúng
$env:MIXCLIENT_UPDATE_URL='https://github.com/luongkun/mix-client/releases/latest/download/update.json'
npm run dist:win -- --offline

# Ký manifest; --github-release làm phẳng tên asset cho GitHub Releases
node ../tools/make-update-manifest.mjs `
  --base https://github.com/luongkun/mix-client/releases/latest/download `
  --launcher release/<version-uuid>/win-unpacked/resources `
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
Launcher kiểm tra manifest khi mở, tải client ngay và staging `app.asar` để thay
khi ứng dụng thoát.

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
