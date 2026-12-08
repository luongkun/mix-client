package mix.client.mixui.management.music.ytdlp;

import java.io.File;
import java.io.InputStream;
import java.util.Locale;

import mix.client.mixui.Mix;
import mix.client.mixui.management.file.FileManager;

public class Ytdlp {

	public static boolean isWindows() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
	}

	/** yt-dlp publishes the Windows build as an .exe; the Linux/macOS build is a bare binary. */
	public static String binaryName() {
		return isWindows() ? "ytdlp.exe" : "yt-dlp";
	}

	public boolean download(String url) {

		try {

			FileManager fileManager = Mix.getInstance().getFileManager();
			File ytdlpFile = new File(new File(fileManager.getExternalDir(), "ytdlp"), binaryName());
			File ffmpegDir = new File(fileManager.getExternalDir(), "ffmpeg/bin");

			if (!isWindows()) {
				ytdlpFile.setExecutable(true);
			}

			ProcessBuilder builder = new ProcessBuilder(
					ytdlpFile.getAbsolutePath(),
					"-x", "--embed-thumbnail", "--audio-format", "mp3",
					"--ffmpeg-location", ffmpegDir.getAbsolutePath(),
					"-f", "bestaudio",
					"-o", new File(fileManager.getMusicDir(), "%(title)s.%(ext)s").getAbsolutePath(),
					url);
			builder.redirectErrorStream(true);
			Process process = builder.start();
			/* Drain the pipe so a chatty yt-dlp cannot block on a full buffer. */
			Thread drain = new Thread(() -> drain(process), "mixclient-ytdlp-output");
			drain.setDaemon(true);
			drain.start();

			int exitCode = process.waitFor();
			drain.join(1000);

			return exitCode == 0;
		} catch(Exception e) {
			e.printStackTrace();
			return false;
		}
	}

	private static void drain(Process process) {
		try (InputStream input = process.getInputStream()) {
			byte[] buffer = new byte[1024];
			while (input.read(buffer) != -1) {
				/* discarded; the exit code carries the result */
			}
		} catch (Exception ignored) {
		}
	}
}
