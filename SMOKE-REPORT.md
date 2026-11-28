# Runtime smoke — 25/11/2026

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
