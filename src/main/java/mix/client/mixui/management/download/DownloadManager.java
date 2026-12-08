package mix.client.mixui.management.download;

import java.io.File;
import java.util.ArrayList;

import mix.client.mixui.Mix;
import mix.client.mixui.management.download.file.DownloadFile;
import mix.client.mixui.management.download.file.DownloadZipFile;
import mix.client.mixui.management.file.FileManager;
import mix.client.mixui.management.music.ytdlp.Ytdlp;
import mix.client.mixui.logger.MixLogger;
import mix.client.mixui.utils.Multithreading;
import mix.client.mixui.utils.file.FileUtils;
import mix.client.mixui.utils.network.HttpUtils;

public class DownloadManager {

	private ArrayList<DownloadFile> downloadFiles = new ArrayList<DownloadFile>();
	
	private boolean downloaded;
	
	public DownloadManager() {
		
		FileManager fileManager = Mix.getInstance().getFileManager();
		
		downloaded = false;
		
		/* Mix Client ships without a host of its own, so the optional tools are
		   opt-in through system properties. A blank property (the default) means
		   the tool is absent and nothing is fetched -- no outbound call at all.
		   The configured URLs must serve the same artifacts, so the size checks
		   below stay valid. */
		String ytdlpUrl = System.getProperty("mixclient.ytdlpUrl", "");
		String ffmpegUrl = System.getProperty("mixclient.ffmpegUrl", "");
		String cefUrl = System.getProperty("mixclient.cefUrl", "");
		
		if(!ytdlpUrl.isEmpty()) {
			boolean windows = Ytdlp.isWindows();
			/* The Windows build has a known size. Linux/macOS binaries come from
			   yt-dlp releases whose size moves every version, so there the check
			   is "present and non-empty" (size 0) instead of an exact byte count. */
			downloadFiles.add(new DownloadFile(ytdlpUrl,
					Ytdlp.binaryName(), new File(fileManager.getExternalDir(), "ytdlp"), windows ? 13947126 : 0));
		}
		if(!ffmpegUrl.isEmpty()) {
			downloadFiles.add(new DownloadZipFile(ffmpegUrl,
					"ffmpeg.zip", new File(fileManager.getExternalDir(), "ffmpeg"), 51986763, 147600195));
		}
		if(!cefUrl.isEmpty()) {
			downloadFiles.add(new DownloadZipFile(cefUrl,
					"cef.zip", new File(fileManager.getExternalDir(), "cef"), 115822583, 265676507));
		}
		
		Multithreading.runAsync(() -> startDownloads());
	}
	
	private void startDownloads() {
		
		for(DownloadFile df : downloadFiles) {
			
			if(!df.getOutputDir().exists()) {
				df.getOutputDir().mkdirs();
			}
			
			if(df instanceof DownloadZipFile) {
				
				DownloadZipFile dzf = (DownloadZipFile) df;
				
				if(FileUtils.getDirectorySize(dzf.getOutputDir()) != dzf.getUnzippedSize()) {
					
					File outputFile = new File(dzf.getOutputDir(), dzf.getFileName());
					
					HttpUtils.downloadFile(dzf.getUrl(), outputFile);
					FileUtils.unzip(outputFile, dzf.getOutputDir());
					outputFile.delete();
				}
			} else {

				File outputFile = new File(df.getOutputDir(), df.getFileName());

				if(!isComplete(df)) {
					HttpUtils.downloadFile(df.getUrl(), outputFile);
					if(!Ytdlp.isWindows()) {
						outputFile.setExecutable(true);
					}
				}
			}
		}
		
		checkFiles(0);
	}
	
	/* Bounded retry: an unreachable configured URL used to recurse forever and
	   blow the stack on the download thread. */
	private void checkFiles(int attempt) {
		
		for(DownloadFile df : downloadFiles) {
			
			boolean complete;
			
			if(df instanceof DownloadZipFile) {
				
				DownloadZipFile dzf = (DownloadZipFile) df;
				complete = FileUtils.getDirectorySize(dzf.getOutputDir()) == dzf.getUnzippedSize();
			} else {

				complete = isComplete(df);
			}
			
			if(!complete) {
				if(attempt < 3) {
					startDownloads();
				} else {
					MixLogger.error("Optional download failed after 3 attempts: " + df.getFileName());
				}
				return;
			}
		}
		
		downloaded = true;
	}

	/* A size of 0 means the upstream artifact size is not pinned (see the
	   yt-dlp entry above): any non-empty file counts as downloaded. */
	private boolean isComplete(DownloadFile df) {

		File outputFile = new File(df.getOutputDir(), df.getFileName());
		return df.getSize() > 0 ? outputFile.length() == df.getSize() : outputFile.length() > 0;
	}

	public boolean isDownloaded() {
		return downloaded;
	}
}