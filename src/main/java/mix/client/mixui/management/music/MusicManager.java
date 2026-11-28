package mix.client.mixui.management.music;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.imageio.ImageIO;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import mix.client.mixui.Mix;
import mix.client.mixui.management.file.FileManager;
import mix.client.mixui.management.mods.impl.GlobalSettingsMod;
import mix.client.mixui.management.music.audio.AudioEngine;
import mix.client.mixui.management.music.audio.Mp3Decoder;
import mix.client.mixui.management.music.audio.PcmDecoder;
import mix.client.mixui.management.music.audio.WavDecoder;
import mix.client.mixui.management.music.ytdlp.Ytdlp;
import mix.client.mixui.utils.Multithreading;
import mix.client.mixui.mp3agic.Mp3File;
import mix.client.mixui.mp3agic.interfaces.ID3v2;
import mix.client.mixui.utils.ImageUtils;
import mix.client.mixui.utils.JsonUtils;
import mix.client.mixui.utils.Multithreading;
import mix.client.mixui.utils.file.FileUtils;

/**
 * The local music library and its player.
 *
 * <p>Playback runs on the bundled {@link AudioEngine}: Java Sound plus the
 * bundled MP3 decoder, nothing else to install and nothing that depends on
 * JavaFX (whose native libraries are absent from the game's JRE, which is why
 * the old JavaFX-based player never actually produced sound). What the
 * computer plays elsewhere — Spotify, a browser — is not played here; the
 * {@link mix.client.mixui.management.music.systemmedia.SystemMediaBridge}
 * reports that separately.</p>
 */
public class MusicManager {

	private CopyOnWriteArrayList<Music> musics = new CopyOnWriteArrayList<Music>();
	private Ytdlp ytdlp = new Ytdlp();

	private final AudioEngine engine = new AudioEngine();

	private volatile Music currentMusic;

	public MusicManager() {
		load();
		loadData();
	}

	/* ---------------- library ---------------- */

	public void loadData() {

		FileManager fileManager = Mix.getInstance().getFileManager();
		File cacheDir = new File(fileManager.getCacheDir(), "music");
		File dataJson = new File(cacheDir, "Data.json");

		ArrayList<String> favorites = new ArrayList<String>();

		if(!dataJson.exists()) {
			fileManager.createFile(dataJson);
		}

		try (FileReader reader = new FileReader(dataJson)) {

			Gson gson = new Gson();
			JsonObject jsonObject = gson.fromJson(reader, JsonObject.class);

			if(jsonObject != null) {

				JsonArray jsonArray = JsonUtils.getArrayProperty(jsonObject, "Favorite Musics");

				if(jsonArray != null) {

					Iterator<JsonElement> iterator = jsonArray.iterator();

					while(iterator.hasNext()) {

						JsonElement jsonElement = (JsonElement) iterator.next();
						JsonObject rJsonObject = gson.fromJson(jsonElement, JsonObject.class);

						favorites.add(JsonUtils.getStringProperty(rJsonObject, "Favorite", "null"));
					}
				}
			}
		} catch (Exception e) {}

		for(Music m : musics) {
			if(favorites.contains(m.getName())) {
				m.setType(MusicType.FAVORITE);
			}
		}
	}

	public void saveData() {

		FileManager fileManager = Mix.getInstance().getFileManager();
		File cacheDir = new File(fileManager.getCacheDir(), "music");
		File dataJson = new File(cacheDir, "Data.json");

		if(!dataJson.exists()) {
			fileManager.createFile(dataJson);
		}

		try(FileWriter writer = new FileWriter(dataJson)) {

			JsonObject jsonObject = new JsonObject();
			JsonArray jsonArray = new JsonArray();
			Gson gson = new Gson();

			for(Music m : musics) {

				if(m.getType().equals(MusicType.FAVORITE)) {

					JsonObject innerJsonObject = new JsonObject();

					innerJsonObject.addProperty("Favorite", m.getName());

					jsonArray.add(innerJsonObject);
				}
			}

			jsonObject.add("Favorite Musics", jsonArray);

			gson.toJson(jsonObject, writer);

		} catch(Exception e) {}
	}

	/* ---------------- playback ---------------- */

	public void play() {

		if(currentMusic == null) {
			return;
		}

		final Music music = currentMusic;
		final PcmDecoder decoder = openDecoder(music);
		if(decoder == null) {
			return;
		}

		/* only the engine knows about JavaFX-style volume any more */
		setVolume();

		engine.play(decoder, 0F, () -> {
			/* end of track: advance the way next() does, on the audio thread */
			Music next = nextAfter(music);
			if(next != null) {
				currentMusic = next;
				play();
			}
		});
	}

	/** Opens the file as a decoder, or null when the format cannot be played. */
	private PcmDecoder openDecoder(Music music) {

		File audio = music.getAudio();

		try {
			String extension = FileUtils.getExtension(audio);
			if(extension.equals("mp3")) {
				return new Mp3Decoder(() -> new FileInputStream(audio), audio.length());
			}
			return new WavDecoder(audio);
		} catch(Exception e) {
			return null;
		}
	}

	/** The row after this one in the library, wrapping around; null only when the library is empty. */
	private Music nextAfter(Music music) {
		if(musics.isEmpty()) {
			return null;
		}
		int index = musics.indexOf(music);
		if(index < 0) {
			index = 0;
		}
		return musics.get((index + 1) % musics.size());
	}

	public void setVolume() {
		engine.setVolume(GlobalSettingsMod.getInstance().getVolumeSetting().getValueFloat());
	}

	public void next() {

		Music next = nextAfter(currentMusic);
		if(next != null) {
			currentMusic = next;
			play();
		}
	}

	public void back() {

		if(currentMusic == null || musics.isEmpty()) {
			return;
		}

		int index = musics.indexOf(currentMusic);
		if(index < 0) {
			index = 0;
		}

		currentMusic = musics.get((index - 1 + musics.size()) % musics.size());
		play();
	}

	public void switchPlayBack() {
		if(currentMusic == null) {
			return;
		}
		if(engine.isPaused() && engine.isActive()) {
			engine.setPaused(false);
		}else if(engine.isActive()) {
			engine.setPaused(true);
		}else {
			play();
		}
	}

	/**
	 * Pauses, keeping the playhead where it is.
	 *
	 * <p>For "the player will come back" moments (entering the menu) —
	 * {@link #stop()} resets the position. Only a loaded player is touched;
	 * when the music module is not initialized this is a no-op so a broken
	 * player cannot break the menu.</p>
	 */
	public void pause() {
		try {
			if(engine.isActive() && !engine.isPaused()) {
				engine.setPaused(true);
			}
		} catch (Throwable t) {
			// 音乐模块自己出问题，不能连累菜单
		}
	}

	/**
	 * Jumps to a position in seconds.
	 *
	 * <p>Values beyond the end are clamped to just before it: the last pixels
	 * of a progress bar can compute to a few dozen milliseconds past the
	 * length, and seeking straight to the end plays the end-of-track callback
	 * and skips the song.</p>
	 */
	public void seek(double seconds) {
		if(!engine.isActive()) {
			return;
		}
		float total = engine.duration();
		double target = Math.max(0.0D, seconds);
		if(total > 0.0F) {
			target = Math.min(target, Math.max(0.0F, total - 0.25F));
		}
		engine.seek((float) target);
	}

	/** Resumes from a pause; a stopped or playing player is left alone. */
	public void resume() {
		try {
			if(engine.isActive() && engine.isPaused()) {
				engine.setPaused(false);
			}
		} catch (Throwable t) {
			// 同上
		}
	}

	public void stop() {
		currentMusic = null;
		engine.stop();
	}

	public boolean isPlaying() {
		return currentMusic != null && engine.isActive() && !engine.isPaused();
	}

	public float getCurrentTime() {
		return engine.position();
	}

	public float getEndTime() {
		return Math.max(0F, engine.duration());
	}

	/** True when the local player holds a track, playing or paused. */
	public boolean isLoaded() {
		return currentMusic != null && engine.isActive();
	}

	public AudioEngine getEngine() {
		return engine;
	}

	/* ---------------- library scanning ---------------- */

	public void load() {

		FileManager fileManager = Mix.getInstance().getFileManager();
		File musicDir = fileManager.getMusicDir();
		File cacheDir = new File(fileManager.getCacheDir(), "music");

		if(!cacheDir.exists()) {
			fileManager.createDir(cacheDir);
		}

		for(File f : musicDir.listFiles()) {

			if(FileUtils.getExtension(f).equals("mp3")) {

				File imageFile = new File(cacheDir, f.getName().replace(".mp3", ""));

				if(!imageFile.exists()) {

					try {

						Mp3File mp3File = new Mp3File(f);

						if(mp3File.hasId3v2Tag()) {

							ID3v2 id3v2tag = mp3File.getId3v2Tag();

							if(id3v2tag.getAlbumImage() != null) {

								byte[] imageData = id3v2tag.getAlbumImage();

								FileOutputStream fos = new FileOutputStream(imageFile);

								fos.write(imageData);
								fos.close();

								ImageIO.write(ImageUtils.resize(ImageIO.read(imageFile), 256, 256), "png", imageFile);
							}
						}

					} catch(Exception e) {}
				}
			}
		}

		for(File f : musicDir.listFiles()) {
			if(FileUtils.isAudioFile(f)) {

				if(getMusicByAudioFile(f) != null) {
					continue;
				}

				if(FileUtils.getExtension(f).equals("mp3")) {

					File imageFile = new File(cacheDir, f.getName().replace(".mp3", ""));

					if(imageFile.exists()) {
						musics.add(new Music(f, imageFile, MusicType.ALL));
					}else {
						musics.add(new Music(f, null, MusicType.ALL));
					}
				}else {
					musics.add(new Music(f, null, MusicType.ALL));
				}
			}
		}
	}

	public void loadAsync() {
		Multithreading.runAsync(()-> {
			load();
		});
	}

	public Music getMusicByName(String name) {

		for(Music m : musics) {
			if(m.getName().equals(name)) {
				return m;
			}
		}

		return null;
	}

	public Music getMusicByAudioFile(File file) {

		for(Music m : musics) {
			if(m.getAudio().equals(file)) {
				return m;
			}
		}

		return null;
	}

	public void delete(Music m) {
		musics.remove(m);
		if(currentMusic == m) {
			stop();
		}
		m.getAudio().delete();
		load();
	}

	public CopyOnWriteArrayList<Music> getMusics() {
		return musics;
	}

	public Music getCurrentMusic() {
		return currentMusic;
	}

	public void setCurrentMusic(Music currentMusic) {
		this.currentMusic = currentMusic;
	}

	public Ytdlp getYtdlp() {
		return ytdlp;
	}
}
