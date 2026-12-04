# Kiểm tra hồi quy

## Client Java

Chạy từ thư mục gốc, với JDK 8:

```powershell
.\gradlew.bat regressionTest --offline
```

`src/test/java/mix/client/mixui/management/event/EventManagerRegression.java`
kiểm tra đăng ký handler không trùng, bỏ đăng ký đầy đủ, lọc đúng loại event,
bỏ qua tham số không phải event và xóa registry không phát sinh lỗi iterator.
Không cần mở Minecraft hay tải thêm thư viện kiểm thử.

`regressionTest` còn chạy `ProfileNamesRegression` (14 kiểm tra tên/path profile)
và `AccountTokenStoreRegression` (11 kiểm tra trên Windows, gồm round-trip DPAPI
thật với chuỗi fixture UTF-8). Event bus có 11 kiểm tra, tổng **36** trên Windows.
Trên OS khác, hai kiểm tra DPAPI thật được skip; test lỗi mã hóa vẫn chạy.

## Launcher và renderer

Sau khi cài dependencies phát triển của launcher, chạy từ `launcher-desktop`:

```powershell
npm run test:regression
```

Các test logic nạp source thật trong VM, thay Electron, tiến trình Java và
React hooks bằng mock để điều khiển chính xác thứ tự hoàn tất. Các test download
dùng HTTP loopback thật; test Java runtime probe executable thật. Chúng kiểm tra:

- Chặn hai lượt Play đồng thời trong lúc chuẩn bị hoặc khi game đã chạy.
- Cho phép thử lại khi tải dữ liệu hoặc spawn Java thất bại.
- Bỏ qua sự kiện thoát trễ từ tiến trình cũ.
- Giữ lựa chọn OptiFine khi chuyển cấu hình từ hai cờ loader cũ.
- Lưu refresh token mới vào cả session hiện tại và tài khoản đã lưu.
- Không hạ phiên Microsoft hết hạn xuống một lần launch offline khi refresh lỗi.
- Không khôi phục phiên đăng nhập đã hủy/đăng xuất hoặc chạy bằng tài khoản cũ.
- Không kẹt màn hình Loading hay nút Play khi IPC từ chối promise.
- Chỉ gửi một yêu cầu launch khi nhấn Play liên tiếp.
- Profile được lưu bền, snapshot đúng mod bật, tên đi tới stdin Java; không nhận
  tên đường dẫn hay RAM ngoài phạm vi.
- Close-on-launch không ẩn cửa sổ trước spawn và mở lại khi game thoát.
- Play/update không đè nhau cả khi tải dữ liệu; renderer rollback setting bị lỗi.
- OS keystore không khả dụng/lỗi thì chỉ giữ session ở bộ nhớ, migrate bản cũ,
  không downgrade ciphertext thành plaintext và không xóa ciphertext không đọc được.
- Mod preset kiểm tra thiếu file trước khi đổi và rollback khi rename bị lỗi.
- Fault injection trên updater: restore file sau backup rename, rollback khi
  commit metadata lỗi, giữ backup nếu restore cũng thất bại và cấm retry xóa backup.
- Launch Center: history chỉ ghi khi game bắt đầu, đúng exit code, hủy refresh
  không phục hồi kết quả trễ, file-check giữ khóa đến khi worker kết thúc.
- Tail UTF-8 split/rotation/final chunk, crash report mới, giới hạn log, redaction
  trước UI/export và snapshot IPC cũ không ghi đè job mới.
- Downloader: checksum/size, cache, HTTP retry/404, Range/resume thật khi body
  đang tải bị ngắt, server bỏ qua Range, Content-Range sai, cancellation.
- Verify phát hiện asset hỏng cùng size, chỉ repair file managed, không đụng
  saves/mod/account/config fixture, deduplicate asset và báo thiếu client build.
- Backup allowlist, checksum/tamper rejection, round-trip HUD/options, rollback
  khi metadata commit lỗi, retention/quota và chống path traversal/junction.
- Runtime override kế thừa, isolated duplicate không sao chép world/account,
  stable-ID rename + rollback, import/export không mang Java path và không ghi
  đè shared options. Per-profile settings/gameDir đi đúng vào Java stdin.
- JAR metadata thật (stored/deflated ZIP), nhiều mod/ID trùng, dependency/range,
  thông tin thiếu, bounded inflate và SHA-256 drift khi tên/size/mtime không đổi.
  Preflight cho hủy/confirm metadata conflict; acknowledgement hash là thao tác riêng.

Fixture nằm trong thư mục tạm `opencode/mix-regression-*` và được xóa sau mỗi
test; không dùng tài khoản hay cài đặt launcher thật. Node cần cờ
`--experimental-vm-modules`, đã có trong npm script. Kiểm tra JSX dùng esbuild
đi kèm dependencies Vite hiện tại.

Đây là kiểm tra logic, không thay thế kiểm tra DOM, đăng nhập Microsoft thật
hoặc khởi chạy từ bản Electron đã đóng gói.

### Updater 1.9.19

`updates.test.mjs` kiểm tra feed mặc định/opt-out, sequence và payload conflict,
cache có ký/TTL, semver, installer hash/size, portable/runtime policy, ASAR staging
lỗi vẫn giữ pending trước đó, và helper Windows với EXE C# fixture trả exit 0/7.
`launcher.test.mjs` còn kiểm tra thứ tự pre-Play update → Minecraft, repair managed
file cùng version, lỗi feed/downgrade, Cancel và khóa restart khi game hoạt động.

```powershell
# Từ launcher-desktop
npm run test:updater
```

Lệnh chạy feed E2E cũ + generator có installer/sequence; sau đó
`tools/update-test/installer-handoff.mjs` đóng Electron thật và xác minh helper
vẫn chạy được EXE fixture đã hash-check. Không chạy installer sản phẩm, không
cài/gỡ ứng dụng hay đổi registry. Evidence: `build/qa/updates/electron-installer-handoff.json`.

Sau khi đóng gói Windows directory build bằng pipeline release, kiểm tra feed
mặc định và receipt trong bản thật (không tải update, không chạy installer):

```powershell
node tools/update-test/packaged-source.mjs "<thư mục release>/win-unpacked"
```

Test dùng userData/game-data tạm, tắt auto-install, gửi IPC thật và chứng minh
`MIXCLIENT_UPDATE_URL` ở runtime không ghi đè URL đã nhúng. Kết quả và hash ASAR
không đổi ở `build/qa/updates/packaged-source.json`.

Các file Node: `launcher.test.mjs`, `storage.test.mjs`, `profiles.test.mjs`,
`updates.test.mjs`, `runtime.test.mjs`, `downloads.test.mjs`, `installation.test.mjs`,
`backups.test.mjs`, `profile-service.test.mjs`, `compatibility.test.mjs`.
Test keystore Node dùng mock AES-GCM; nó không thay cho
kiểm tra `safeStorage` thật của Electron. Test Java DPAPI dùng API Windows thật.

Để kiểm tra `safeStorage` thật mà không mở UI hay dùng account thật, chạy từ gốc:

```powershell
node tools/regression/electron-storage.mjs
```

Lệnh mở Electron với userData tạm, kiểm tra keystore + disk/account round-trip
rồi thoát; không dùng kho launcher đang cài. Cần môi trường desktop có keystore.

### E2E Launch Center — Electron/Java thật

```powershell
node tools/regression/electron-launch-center.mjs
```

Lệnh compile `fixtures/LaunchProbe.java` thành launcher JAR tạm, mở **main.js +
preload.cjs + renderer thật** với userData/APPDATA/dist fixture, gửi IPC launch,
chạy Java 8 thật và đọc log fixture. Kiểm tra exit code gốc, stream log, chẩn
đoán thiếu RAM, token redaction và history. Metadata/file đã cache trong fixture,
không dùng account thật, không kết nối server Minecraft hoặc auth Microsoft.
Đây không phải test Minecraft thật; kiểm tra đó là smoke matrix bên dưới.

Lệnh này còn gọi `electron-profile-suite.mjs`: IPC thật cho snapshot/restore/
cancel/recovery snapshot, duplicate isolated, rename/runtime, export/import,
scan SHA-256 và duplicate-ID preflight. Nó thay native dialogs bằng câu trả lời
cancel/confirm và file path trong thư mục tạm, không click dialog trên desktop.
File account/world/token fixture được đối chiếu không thay đổi; không dùng tài
khoản thật. Evidence: `build/qa/profiles-backups/electron-suite.json`.

## Browser QA

`launcher-ui.mjs` default-export hàm `(page, ui)` cho runner Playwright/patchright.
Nó nạp renderer đã build và tiêm IPC fixture, không đọc account thật. Kiểm tra
chọn profile, rollback khi lưu lỗi, thông báo kiểm tra update, trạng thái
credential storage, tạo profile/summary và bố cục 980×620 + 784×496.
Ảnh nằm trong `build/qa/`.

Ví dụ với skill browser-automation đã cài trên máy:

```powershell
# Terminal 1, trong launcher-desktop
node node_modules/vite/bin/vite.js preview --host 127.0.0.1 --port 5191 --strictPort

# Terminal 2, từ gốc repo; thay <browser-skill-dir> bằng thư mục skill thực tế
node <browser-skill-dir>/browser.mjs http://127.0.0.1:5191/ --script tools/regression/launcher-ui.mjs
```

Browser QA là DOM thật + IPC giả; không kiểm tra OAuth hoặc native window Electron.

`updater-ui.mjs` dùng cùng browser runner để kiểm tra 3 công tắc độc lập, versions/
source, changelog, download progress ARIA, chống thao tác lặp, pending banner,
restart lỗi/log action và scroll ở 1180×740, 980×620, 784×496. Ảnh và JSON ở
`build/qa/updates/`. Không gửi IPC cài đặt thật.

`launch-center-ui.mjs` kiểm tra Home không còn data demo, Play/progress, chẩn đoán,
filter/search log, export cục bộ, Verify → Cancel, Repair/report và bố cục
980×620 + 784×496. Chạy bằng runner như trên, đổi `--script` sang
`tools/regression/launch-center-ui.mjs`; ảnh ở `build/qa/launch-center/`.

`profiles-backups-ui.mjs` kiểm tra snapshot create/restore/recovery list, profile
runtime override, isolated duplicate, rename/export/import, inheritance và report
mod duplicate rồi sửa selection. Bố cục 980×620 + 784×496, không tràn ngang.
Chạy bằng cùng runner; ảnh ở `build/qa/profiles-backups/`. Đây là DOM production
và IPC fixture, không thay thế suite Electron thật ở trên.

## Runtime game

Sau khi build bằng `.\gradlew.bat dist --offline`, chạy từ `launcher-desktop`:

```powershell
npm run smoke:matrix

# Accounts -> Esc -> Wardrobe, trên cả ba loader
npm run smoke:mainmenu

# Từ gốc repo, test gameDir/profile trong thư mục trắng của mỗi loader
node tools/smoke-matrix.mjs --mainmenu --isolated
```

Smoke chạy Plain, Forge và OptiFine tuần tự. `UiCapture` cũng xác minh kích
thước image NanoVG của live glass khi framebuffer blur khả dụng. Không chạy
hai smoke cùng lúc hoặc build lại `build/dist` khi smoke đang sử dụng nó.

`--isolated` gửi LaunchConfig qua stdin, dùng gameDir mới dưới `build/smoke/`,
1280×720 và profile có tên riêng cho mỗi loader. Chỉ fixture tạo marker đã xong
onboarding để bài main-menu không mắc trong wizard; production không bị bỏ qua
wizard. Kết quả yêu cầu thêm `profileHudSaved=true`. Build **dist toàn bộ**, không
chỉ `copyLauncherJar`, để tránh dùng client JAR cũ chưa có ProfileManager mới.

Nhánh mainmenu kiểm tra thêm pixel trước/sau khi vẽ model, bắt preview không
vẽ được hoặc mất màu texture (vẫn chấp nhận skin thật sự đơn sắc). Harness yêu
cầu marker preview hợp lệ và ảnh Accounts/Wardrobe khác hash, không chỉ dựa
vào marker kết thúc chung.
