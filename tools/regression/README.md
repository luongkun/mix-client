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

## Launcher và renderer

Sau khi cài dependencies phát triển của launcher, chạy từ `launcher-desktop`:

```powershell
npm run test:regression
```

Các test nạp source thật trong VM, thay Electron, tiến trình Java, mạng và
React hooks bằng mock để điều khiển chính xác thứ tự hoàn tất tác vụ. Chúng
kiểm tra:

- Chặn hai lượt Play đồng thời trong lúc chuẩn bị hoặc khi game đã chạy.
- Cho phép thử lại khi tải dữ liệu hoặc spawn Java thất bại.
- Bỏ qua sự kiện thoát trễ từ tiến trình cũ.
- Giữ lựa chọn OptiFine khi chuyển cấu hình từ hai cờ loader cũ.
- Lưu refresh token mới vào cả session hiện tại và tài khoản đã lưu.
- Không hạ phiên Microsoft hết hạn xuống một lần launch offline khi refresh lỗi.
- Không khôi phục phiên đăng nhập đã hủy/đăng xuất hoặc chạy bằng tài khoản cũ.
- Không kẹt màn hình Loading hay nút Play khi IPC từ chối promise.
- Chỉ gửi một yêu cầu launch khi nhấn Play liên tiếp.

Fixture nằm trong thư mục tạm `opencode/mix-regression-*` và được xóa sau mỗi
test; không dùng tài khoản hay cài đặt launcher thật. Node cần cờ
`--experimental-vm-modules`, đã có trong npm script. Kiểm tra JSX dùng esbuild
đi kèm dependencies Vite hiện tại.

Đây là kiểm tra logic, không thay thế kiểm tra DOM, đăng nhập Microsoft thật
hoặc khởi chạy từ bản Electron đã đóng gói.

## Runtime game

Sau khi build bằng `.\gradlew.bat dist --offline`, chạy từ `launcher-desktop`:

```powershell
npm run smoke:matrix

# Accounts -> Esc -> Wardrobe, trên cả ba loader
npm run smoke:mainmenu
```

Smoke chạy Plain, Forge và OptiFine tuần tự. `UiCapture` cũng xác minh kích
thước image NanoVG của live glass khi framebuffer blur khả dụng. Không chạy
hai smoke cùng lúc hoặc build lại `build/dist` khi smoke đang sử dụng nó.

Nhánh mainmenu kiểm tra thêm pixel trước/sau khi vẽ model, bắt preview không
vẽ được hoặc mất màu texture (vẫn chấp nhận skin thật sự đơn sắc). Harness yêu
cầu marker preview hợp lệ và ảnh Accounts/Wardrobe khác hash, không chỉ dựa
vào marker kết thúc chung.
