package mix.client.mixui.management.security;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.security.MessageDigest;

/**
 * Uses the freedesktop Secret Service through the optional secret-tool CLI.
 * No token is placed in argv or an environment variable. Distributions that
 * do not ship a Secret Service simply get the existing session-only behavior.
 */
public final class LinuxSecretToolProtector implements AccountTokenStore.Protector {
    private static final String ATTRIBUTE_PREFIX = "mixclient-";

    @Override
    public String protect(String token) throws Exception {
        String attribute = attribute(token);
        invoke(new String[] { "secret-tool", "store", "--label=Mix Client account", "account", attribute }, token, true);
        return attribute;
    }

    @Override
    public String unprotect(String protectedToken) throws Exception {
        if (protectedToken == null || !protectedToken.startsWith(ATTRIBUTE_PREFIX)
                || protectedToken.length() != ATTRIBUTE_PREFIX.length() + 64) {
            throw new IllegalStateException("Unknown Secret Service account");
        }
        return invoke(new String[] { "secret-tool", "lookup", "account", protectedToken }, null, false);
    }

    private static String attribute(String token) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        StringBuilder result = new StringBuilder(ATTRIBUTE_PREFIX);
        for (byte value : digest) result.append(String.format("%02x", value & 0xff));
        return result.toString();
    }

    private String invoke(String[] command, String input, boolean store) throws Exception {
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .start();
        try {
            if (store) {
                try (OutputStream output = process.getOutputStream()) {
                    output.write(input.getBytes(StandardCharsets.UTF_8));
                    output.write('\n');
                }
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream stream = process.getInputStream()) {
                byte[] buffer = new byte[1024];
                int read;
                while ((read = stream.read(buffer)) != -1) {
                    if (bytes.size() + read > 32768) {
                        throw new IllegalStateException("Secret Service response too large");
                    }
                    bytes.write(buffer, 0, read);
                }
            }
            if (!process.waitFor(10, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IllegalStateException("Secret Service is unavailable");
            }
            String result = new String(bytes.toByteArray(), StandardCharsets.UTF_8).trim();
            if (store) return "stored";
            if (result.isEmpty()) {
                throw new IllegalStateException("Secret Service returned no credential");
            }
            return result;
        } finally {
            process.destroyForcibly();
        }
    }
}
