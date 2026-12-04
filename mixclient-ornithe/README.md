# mixclient-ornithe

Bản Mix Client cho **OrnitheMC 1.8.9 + Fabric Loader** (nền Vulkan/Astatine).
**Pha 2.1**: build, mixin pipeline, lớp `shared`. **Pha 2.2**: nhóm
MainMenu/ModMenu/HUD đã chạy trong game thật qua `UiRenderer` + renderer GL-compat
(không dùng NanoVG). Các nhóm còn lại port tiếp ở Pha 2.3.

Đây là **Gradle build riêng**, không nằm trong `settings.gradle` ở gốc repo:
build Forge ở gốc dùng Gradle 4.7 + JDK 8, còn Loom/Ploceus 1.18 bắt buộc JDK 25
và Gradle 9.

## Build

```bash
cd mixclient-ornithe
./gradlew build dist      # build + verifyJar + chép jar vào ../build/dist
```

Kết quả: `../build/dist/MixClient-ornithe.jar`. Launcher tự nạp jar này qua
`-Dfabric.addMods` khi chọn loader **Fabric (Vulkan)**.

## JDK 25 (không hardcode đường dẫn)

`gradle/gradle-daemon-jvm.properties` khai báo `toolchainVersion=25`. Gradle
chọn JVM cho daemon theo thứ tự:

1. `JAVA_HOME` trỏ tới JDK 25, hoặc
   `-Dorg.gradle.java.installations.paths=<path>` để Gradle thấy một JDK 25 đã
   giải nén mà nó không tự dò (ví dụ trong `.tmp/toolchains`).
2. JDK 25 đã cài — Gradle tự dò (`JAVA_HOME`, `Program Files`, SDKMAN…).
3. Không có ⇒ Gradle tải Temurin JDK 25 theo `toolchainUrl.WINDOWS.X86_64` ghim
   trong file criteria.

`org.gradle.java.home` **không** thắng daemon criteria (Gradle vẫn đi tìm JDK 25
riêng), nên build này không dùng nó.

Máy đã có JDK 25 thì chỉ cần chạy `./gradlew`; không cần script nào.

Muốn ghim một JDK 25 cục bộ (offline, hoặc bản tải sẵn trong `.tmp`) thì dùng
file override **bị gitignore**:

```properties
# mixclient-ornithe/gradle.local.properties
jdk25.home=C:/Users/<you>/.jdks/temurin-25
```

và để `tools/bootstrap-ornithe-jdk.ps1` lo phần còn lại:

```powershell
# dò theo thứ tự: -JdkHome -> MIXCLIENT_JDK25 -> gradle.local.properties
#                 -> .tmp/toolchains/jdk-25*  -> tải Temurin JDK 25
powershell -NoProfile -ExecutionPolicy Bypass -File ..\tools\bootstrap-ornithe-jdk.ps1
powershell ... -File ..\tools\bootstrap-ornithe-jdk.ps1 -Build   # in ra cách dùng rồi build luôn
```

Script chỉ in đường dẫn và hai cách dùng đã kiểm chứng (`JAVA_HOME=…` hoặc
`-Dorg.gradle.java.installations.paths=…`); nó không ghi vào file nào trong repo.
`-Build` đặt `JAVA_HOME` cho tiến trình con rồi chạy `gradlew.bat build dist`.

## Cấu hình

| Thành phần | Phiên bản / lựa chọn |
|---|---|
| Gradle | 9.8.0 (wrapper trong thư mục này) |
| JDK chạy Gradle | 25, khai báo bằng daemon JVM criteria (không hardcode path) |
| Java bytecode của mod | 8 (`options.release = 8`) — chạy trên JVM 25 |
| Loom / Ploceus | 1.18.4 / 1.18.1, `setIntermediaryGeneration(2)` |
| Mappings | `ploceus.mcpMappings('stable', '1.8.9', '22')` — giữ tên MCP `stable_22` |
| Fabric Loader | 0.20.1 |
| Mixin | Sponge 0.17.5 + mixin 0.8.7 (refmap do AP sinh, `useLegacyMixinAp = true`) |

Giữ MCP `stable_22` là điểm mấu chốt: 104 mixin và 1176 file MixUI viết theo tên
MCP dùng lại được, chỉ khác tầng ánh xạ runtime (Calamus Intermediary Gen2).

## Đã port ở Pha 2.2

| Mixin (Ornithe) | Thay cho bản Forge | Việc |
|---|---|---|
| `MixinGuiMainMenu` | `mixins.gui.MixinGuiMainMenu` | thay `GuiMainMenu` bằng menu Mix |
| `MixinGuiIngame` | `mixins.gui.MixinGuiIngame` (nhánh HUD) | vẽ HUD ở cuối `renderGameOverlay` |
| `MixinMinecraft` | `mixins.client.MixinMinecraft` (phần lõi) | boot runtime, tick, RShift mở mod menu |

Tầng vẽ: `ui/UiRenderer` + `ui/GlCompatUiRenderer`. Renderer chỉ dùng
`Gui.drawRect` và font vanilla — dưới Vulkan, `GLCompatPlugin` của Astatine
rewrite LWJGL GL11 nên cùng code chạy trên cả OpenGL (Forge) và Vulkan (Fabric).
Module state lưu ở `<gameDir>/mixclient/ornithe/lite.properties`.

Nút dùng chung `ui/UiButton` (không còn `GuiButton` vanilla): style `PRIMARY` cho
menu (nền `SURFACE_HIGH`, hover pha accent, viền trái accent, chữ căn giữa) và
style `TOGGLE` cho hàng module (nền `SURFACE_ROW`, switch phải). Cùng component
này dựng cả 4 nút main menu, 4 hàng module và nút Close của mod menu.

### Self-check trong game thật

```bash
cd mixclient-ornithe && ./gradlew dist
cd .. && node tools/ornithe-selfcheck.mjs
```

Harness chạy client Fabric Vulkan với `-Dmixclient.ornithe.selfcheck=true`; mod tự
đi qua main menu → mod menu → bật module → world phẳng → HUD, chụp 4 ảnh vào
`<gameDir>/screenshots` rồi copy sang `build/qa/ornithe-phase2/`, in marker
`MIXCLIENT_ORNITHE_SELFCHECK_OK` và tự thoát. Ảnh/khung hình là bằng chứng thật
trên GPU, không phải build xanh.

## `verifyJar`

`build` phụ thuộc `verifyJar`, task này fail nếu jar thiếu `fabric.mod.json`,
mixin config, refmap, lớp `shared`, hoặc refmap không map `Minecraft#startGame`
sang tên intermediary (`m_<hash>`) — tức annotation processor chưa chạy đúng.
