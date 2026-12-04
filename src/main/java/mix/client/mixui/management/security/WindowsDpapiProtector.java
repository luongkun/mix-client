package mix.client.mixui.management.security;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Uses the in-box Windows DPAPI API; credentials travel through stdin, not argv. */
public final class WindowsDpapiProtector implements AccountTokenStore.Protector {
    @Override
    public String protect(String token) throws Exception {
        return invoke("Protect", Base64.getEncoder().encodeToString(token.getBytes(StandardCharsets.UTF_8)));
    }

    @Override
    public String unprotect(String protectedToken) throws Exception {
        return new String(Base64.getDecoder().decode(invoke("Unprotect", protectedToken)), StandardCharsets.UTF_8);
    }

    private String invoke(String method, String input) throws Exception {
        if (!System.getProperty("os.name", "").startsWith("Windows") || input.length() > 24000) {
            throw new IllegalStateException("Windows credential protection is unavailable");
        }
        File powershell = new File(System.getenv("SystemRoot"), "System32/WindowsPowerShell/v1.0/powershell.exe");
        if (!powershell.isFile()) throw new IllegalStateException("PowerShell is unavailable");
        String script = "$ErrorActionPreference='Stop'; $ProgressPreference='SilentlyContinue'; "
                + "[Console]::OutputEncoding=[System.Text.Encoding]::ASCII; Add-Type -AssemblyName System.Security; "
                + "$data=[Convert]::FromBase64String([Console]::In.ReadToEnd()); "
                + "$result=[System.Security.Cryptography.ProtectedData]::" + method
                + "($data,$null,[System.Security.Cryptography.DataProtectionScope]::CurrentUser); "
                + "[Console]::Out.Write([Convert]::ToBase64String($result))";
        String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        Process process = new ProcessBuilder(powershell.getAbsolutePath(), "-NoLogo", "-NoProfile",
                "-NonInteractive", "-WindowStyle", "Hidden", "-EncodedCommand", encoded)
                .redirectErrorStream(true).start();
        ExecutorService reader = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "Mix-credential-output");
            thread.setDaemon(true);
            return thread;
        });
        try {
            Future<String> output = reader.submit(() -> {
                try (InputStream stream = process.getInputStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[1024];
                    int count;
                    while ((count = stream.read(buffer)) != -1) {
                        if (bytes.size() + count > 32768) throw new IllegalStateException("Credential response too large");
                        bytes.write(buffer, 0, count);
                    }
                    return new String(bytes.toByteArray(), StandardCharsets.US_ASCII).trim();
                }
            });
            try (java.io.OutputStream stream = process.getOutputStream()) {
                stream.write(input.getBytes(StandardCharsets.US_ASCII));
            }
            if (!process.waitFor(10, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IllegalStateException("Windows credential operation failed");
            }
            String result = output.get(1, TimeUnit.SECONDS);
            if (result.isEmpty() || !result.matches("[A-Za-z0-9+/=]+")) {
                throw new IllegalStateException("Invalid Windows credential response");
            }
            return result;
        } finally {
            process.destroyForcibly();
            reader.shutdownNow();
        }
    }
}
