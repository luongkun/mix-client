# Mix Client

Client Minecraft **1.8.9**, Java 8, Forge/MCP `stable_22`. Giao diện trong game
dùng Mixin + NanoVG; launcher desktop dùng Electron + React + Vite + Tailwind.

Phiên bản trong source: client **1.8.13**, launcher **1.9.21**. Hai phiên bản
được quản lý độc lập trong `build.gradle` và `launcher-desktop/package.json`.

## Cấu trúc

| Đường dẫn | Nội dung |
|---|---|
| `src/main/java/mix/client/mixui/` | Module, HUD, menu, profile, tài khoản, nhạc và visual |
| `src/main/java/mix/client/bootstrap/` | Bootstrap Mixin cho Plain/Forge/OptiFine |
| `src/launcher/java/` | Launcher Java, dựng classpath và chạy game |
| `src/shared/java/` | Kiểm tra tên profile dùng chung cho client và launcher Java |
| `launcher-desktop/src/` | Renderer React |
| `launcher-desktop/electron/` | IPC, Microsoft OAuth, game/mod installer, updater |
| `mixclient-ornithe/` | *(đã gỡ)* — loader Fabric/Ornithe đã bị loại bỏ, chỉ còn Forge |
| `tools/` | Remap, đóng gói, ký manifest và test |

## Phát triển

Yêu cầu: **JDK 8** (`JAVA_HOME`, `java`, `javac`) cho Forge; launcher cần **Node.js 20+**.
Dependencies Node nằm trong `launcher-desktop/node_modules`. Lần thiết lập
ForgeGradle/Minecraft/mappings đầu tiên cần mạng; xem `HANDOFF.md`.

```powershell
# Từ gốc repo: build client Forge và launcher Java
.\gradlew.bat dist --offline --no-parallel --max-workers=1

# Từ launcher-desktop: build UI và mở launcher từ source
npm run app
```

`npm run dev` chỉ mở Vite; để Electron dùng Vite, đặt
`VITE_DEV_SERVER_URL=http://localhost:5183` rồi chạy `npm start` ở terminal khác.
Không chạy build/remap đồng thời với smoke test hoặc game đang dùng `build/dist`.

## Linux

Trên Linux, client/launcher dùng cùng layout dữ liệu, chỉ khác thư mục gốc:

- Dữ liệu game: `$XDG_DATA_HOME/mixclient` (mặc định `~/.local/share/mixclient`);
  `MIXCLIENT_DATA_HOME` vẫn ghi đè trên cả hai nền tảng (`<home>/.mixclient` cùng
  `<home>/.minecraft`). Cấu hình Electron: `~/.config/mixclient-launcher`.
- Token tài khoản đăng nhập trong game đi qua Secret Service (`secret-tool`/
  libsecret) thay DPAPI; không có Secret Service thì session chỉ sống trong
  phiên chạy, như khi DPAPI không khả dụng trên Windows.
- Build/smoke: `./gradlew dist --no-parallel --max-workers=1` (cần JDK 8) và
  `node tools/smoke-matrix.mjs [--mainmenu]` (cần `java` 8 trên PATH khi chạy
  matrix). Nếu jar vanilla không nằm ở `~/.minecraft/versions/1.8.9/1.8.9.jar`,
  đặt `MIXCLIENT_MC_JAR` trỏ tới file jar.
- Đóng gói/phát hành: xem `RELEASING.md` (`npm run dist:linux`).
  Thẻ nhạc hệ thống qua SMTC là Windows-only: trên Linux thẻ này rỗng, nhạc
  cục bộ vẫn phát bình thường.

## Profile hoạt động thế nào

1. Trong **Mods**, bật/tắt các mod muốn dùng, nhập tên và summary, chọn **Use as profile**.
2. Profile ghi lại danh sách mod đang bật, phiên bản đọc được và SHA-256. **Profiles**,
   Home hoặc **Settings → General → Default profile**
   khôi phục danh sách đó; thiếu JAR thì báo lỗi thay vì áp dụng dở dang.
3. Nút Play truyền tên profile qua stdin → launcher Java → `-Dmixclient.profile`.
   HUD/settings trong game được đọc và lưu ở `mixclient/profile/<tên>.json`.
   Profile mới dùng `Default.json` làm cấu hình ban đầu nếu chưa có file riêng.

Profile cũ mặc định **Shared game folder**, giữ nguyên worlds/saves, resource pack,
Minecraft options và thư mục JAR hiện tại ở `%APPDATA%/.mixclient/game`.
**Profiles** cho chỉnh RAM, Java, width/height, fullscreen và loader riêng. Bật
**Override** mới ghi đè; tắt thì kế thừa cấu hình hiện tại trong Settings/Versions.
Nút Play dùng giá trị hiệu lực của profile, không lấy nhầm RAM/loader chung.

- **Create empty** tạo profile rỗng; **Duplicate current** nhân bản HUD/settings
  và danh sách mod. Tên mới không được ghi đè profile hay HUD file sẵn có.
- **New isolated instance** tạo game folder mới tại
  `%APPDATA%/.mixclient/instances/<stable-id>/game`. Mod JAR, options/config,
  worlds, HUD và account trong game không còn dùng chung; libraries/assets và
  bộ native dùng chung vẫn do launcher quản lý. Instance mới không migrate từ
  `.minecraft`. Duplicate sang isolated chỉ chép options/HUD và các JAR mod được
  chọn, không chép world hoặc account. Không tự chuyển profile cũ sang isolated.
- Rename giữ stable ID và game folder; file HUD được chuyển tên có rollback.
  `Default.json` được giữ làm fallback nếu đổi tên profile Default.
- **Export/Import** dùng JSON `mixclient-profile` version 1 (Minecraft 1.8.9),
  gồm HUD, options và runtime/mod manifest. Không mang JAR, world, account hoặc
  đường dẫn Java sang máy khác. Import tạo ID mới, không tự chọn profile, tải
  mod hay ghi đè options của shared folder. Import tên trùng sẽ bị từ chối;
  chọn tên khác. Nút folder cạnh từng profile mở đúng thư mục mods, kể cả khi
  profile chưa chọn được vì thiếu JAR; bổ sung bản đúng hash rồi chọn lại.

Thay đổi bộ mod chỉ được ghi vào profile khi bấm **Use as profile** lại. Đây cũng
là thao tác xác nhận SHA-256 mới khi chủ động thay phiên bản JAR. Không đổi
profile/mod trong lúc game đang chuẩn bị/chạy, update hoặc restore. Forge cài
OptiFine đi kèm khi chưa có bản nào; một bản OptiFine đã bị tắt được giữ nguyên.

**Close launcher when the game starts** ẩn cửa sổ sau khi Java spawn thành công,
không giết tiến trình theo dõi game. Cửa sổ hiện lại khi game thoát hoặc lỗi.

## Backup & Restore

- Mục **Backup & Restore** ở sidebar tạo snapshot thủ công và liệt kê các điểm
  khôi phục local. Tự tạo trước thay đổi settings/profile/mod hoặc client update;
  các lần thay đổi cùng loại trong 60 giây dùng chung một pre-change snapshot.
- Nội dung có allowlist: file HUD của profile, `options.txt`, `optionsof.txt`,
  runtime mặc định/override, mod bật và phiên bản/hash. Không đọc hoặc đóng gói
  `Account.json`, session/token, log, world, mod config khác hay nội dung JAR.
  Đây là backup **thiết lập**, không phải backup toàn bộ Minecraft/world.
- Lưu JSON local trong `backups/` dưới Electron userData; giữ **5 snapshot gần
  nhất toàn launcher**, giới hạn **160 MB**, mỗi snapshot tối đa 32 MB, mỗi file
  options/HUD tối đa 8 MB. Không auto-xóa snapshot hỏng; nếu chúng chiếm hết
  quota thì thao tác dừng và báo cần di chuyển chúng để kiểm tra.
- Restore cần đúng stable profile ID/storage mode và đúng JAR có SHA-256 đã
  ghi. Có native confirmation mặc định Cancel và tạo **recovery snapshot trước
  restore**. Thiếu JAR thì bổ sung bản gốc trước; restore không tự tải hay thay JAR.
- Nếu file/metadata commit lỗi thì rollback các file đã chạm. Snapshot trước
  restore vẫn còn để khôi phục thủ công. Các đường dẫn lách thư mục/junction
  không được dùng để backup hoặc restore.
- Với shared profile, keybind/video options và runtime mặc định là dữ liệu chung:
  restore chúng cũng ảnh hưởng các shared profile đang kế thừa. Dialog có nêu rõ.

## Mod compatibility

- **Mods → Check compatibility** đọc `mcmod.info` (cả nhiều mod trong một JAR),
  hiển thị mod ID, kiểm tra trùng ID, Minecraft version, dependency bắt buộc và
  range phiên bản đơn giản. JAR disabled không gây báo trùng ID.
- Bản scan không có metadata, metadata hỏng, range chưa hỗ trợ hoặc version
  chưa resolve được được báo là **incomplete/warning**, không gọi là fully compatible.
  Dependency chỉ nằm trong annotation Java/coremod/Mixin/runtime có thể không thấy.
- Preflight trước tải/chạy game cũng scan bộ mod sắp dùng. Xung đột metadata có
  dialog mặc định hủy; có thể **Launch anyway** khi đã xem xét vì metadata có thể
  cũ. JAR khác hash đã lưu không bị bỏ qua theo dialog này: cần phục hồi JAR gốc
  hoặc chủ động **Use as profile** để ghi nhận bộ mod mới.
- Kiểm tra ZIP metadata có giới hạn giải nén; không thực thi bytecode hay tải
  thêm dependency. Hiện chưa có catalog Modrinth/CurseForge hoặc tự sửa xung đột.

## Lưu tài khoản và cập nhật

- Electron dùng `safeStorage`. Khi OS không bảo vệ được dữ liệu, session mới
  chỉ ở bộ nhớ, có thông báo; không ghi JSON/base64 chứa token xuống đĩa.
  Bản ghi plaintext cũ được chuyển sang mã hóa khi đọc, hoặc chuyển vào bộ nhớ
  nếu keystore không khả dụng. Ciphertext không đọc được được giữ lại.
- Tài khoản đăng nhập trong game dùng Windows **DPAPI CurrentUser** qua PowerShell
  có sẵn. `Account.json` lưu `Protected Token`, không lưu refresh token thô.
  Tài khoản launcher tiếp tục chỉ tồn tại trong bộ nhớ của game. Khi không có
  DPAPI, session mới không được lưu; thông tin tài khoản vẫn được giữ.
- Không thể chuyển session đã mã hóa sang tài khoản Windows/máy khác bằng cách
  chép file; cần đăng nhập lại. Token cũ được migrate khi ứng dụng đọc kho tài khoản,
  không phải ngay khi chỉ build source.
- Update bắt buộc chữ ký Ed25519 và SHA-256. Play, cập nhật thủ công và cập nhật
  tự động có khóa loại trừ nhau. JAR và `version.json` cùng rollback khi swap lỗi.
  Nếu rollback thất bại, `.update/backup/` được giữ và lần cập nhật sau dừng lại
  để không xóa bản còn có thể khôi phục.
- Renderer có CSP và bị chặn điều hướng/cửa sổ mới. OAuth dùng cửa sổ riêng.

## Home và Launch Center

- **Home** hiển thị profile đang chọn, loader, build client, runtime Java đã
  kiểm tra, lịch sử và thời gian chạy thực tế. Đã bỏ tin tức, bạn bè và số người
  chơi server demo. Không có backend social hoặc server ping giả.
- **Launch Center** (icon terminal ở sidebar) hiển thị các bước Account → Java
  → Client → Libraries → Assets → Loader → Game process. Các file đang tải có
  tiến trình byte/tốc độ khi máy chủ cung cấp kích thước. Có nút hủy trong lúc
  chuẩn bị hoặc verify/repair; không dùng nút này để giết game đang chơi.
- Java được probe bằng executable thật trước khi launch; cần **Java 8 x64**.
  Lựa chọn Java trong Settings cũng được truyền xuống tiến trình game, không bị
  launcher Java tự chọn lại một runtime khác.
- Log được tail từ `%APPDATA%/.mixclient/logs/latest.log`, chỉ nhận phần ghi
  mới của lượt chạy. UI giữ tối đa 500 dòng, hiển thị 200 dòng khớp filter.
  Có tìm kiếm, lọc mức lỗi và đọc giới hạn báo cáo crash mới nhất khi game lỗi.
- Chẩn đoán theo dấu hiệu trong log: RAM, Java, file hỏng/thiếu, mod/Mixin,
  native/graphics, mạng hoặc account. Đây là gợi ý có bằng chứng, không phải
  kết luận chắc chắn cho mọi crash. Không có marker phù hợp thì báo chưa rõ.
- **Verify files** tính checksum file Minecraft và thư viện Forge có metadata;
  **Repair files** lấy metadata chuẩn và tải lại file thiếu/hỏng, dựng lại
  native Minecraft. Không sửa saves, JAR mod tự thêm, tài khoản hay config.
  File Mix Client bị thiếu cần cập nhật client hoặc build lại, không tải từ Mojang.
  File Forge cũ không có checksum được đếm riêng là **unverified**, không gọi là
  hash-verified. OptiFine đi kèm và các native tùy biến của client chưa được
  verify/repair bởi chức năng này.
- Bộ tải chung cho Minecraft/Forge/update có checksum, file tạm, retry giới hạn,
  timeout và Range resume khi server hỗ trợ. Forge installer được ghim SHA-1
  của đúng build 1.8.9; không còn tải installer không hash.
- **Export diagnostics** chỉ tạo JSON ở vị trí được chọn, không upload. Token
  session đã biết và các dạng token phổ biến được lọc trước khi đến UI/export;
  báo cáo có thể vẫn chứa tên mod, tài khoản/nick hoặc nội dung chat trong log.
- Lịch sử lưu ở `play-history.json` trong Electron userData, không chứa token
  hoặc log. Chỉ đếm phiên sau marker `GAME_STARTED` từ launcher Java; thời gian
  tính từ tiến trình game bắt đầu đến khi thoát, gồm cả loading/menu. Không tính
  thời gian tải file. Sau restart launcher không suy đoán thời gian của phiên bị
  ngắt. History bắt đầu từ tính năng này, không dựng lại dữ liệu chơi cũ.

## Kiểm tra

```powershell
# Gốc repo: event bus + profile names + token store/DPAPI
.\gradlew.bat regressionTest --offline --no-parallel --max-workers=1

# Gốc repo: ký manifest, swap, rollback, relaunch trên fixture
node tools/update-test/run.mjs

# Electron thật + preload IPC + tiến trình Java fixture, userData/game tạm
# Bao gồm backup/profile/import-export và compatibility suite
node tools/regression/electron-launch-center.mjs

# launcher-desktop: logic IPC/renderer, credential migration, mod profiles, rollback
npm run test:regression
npm run build

# launcher-desktop, sau khi build dist: smoke lần lượt Plain / Forge / OptiFine
npm run smoke:mainmenu
npm run smoke:matrix

# Gốc repo: main menu + HUD profile riêng trong 3 thư mục test hoàn toàn mới
node tools/smoke-matrix.mjs --mainmenu --isolated
```

Phạm vi test và browser QA: [`tools/regression/README.md`](tools/regression/README.md).
Đóng gói/phát hành: [`RELEASING.md`](RELEASING.md).
Lịch sử kiểm tra runtime: [`SMOKE-REPORT.md`](SMOKE-REPORT.md).
Các bản Wardrobe Lucent/SDF và Badlion port trong tài liệu cũ đã được gỡ;
không dùng các ghi chép đó làm mô tả source hiện tại.
