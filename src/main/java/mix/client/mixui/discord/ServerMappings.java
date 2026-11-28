package mix.client.mixui.discord;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import mix.client.mixui.Mix;
import mix.client.mixui.logger.MixLogger;

/**
 * Dữ liệu <a href="https://github.com/LunarClient/ServerMappings">Server Mappings</a>
 * mà các client dùng cho Discord status: tên đẹp và logo của server.
 *
 * <p>Danh sách lấy từ CDN chính thức (servermappings.lunarclientcdn.com), cache
 * xuống {@code mixclient/cache/server-mappings.json} và chỉ tải lại sau 24 giờ.
 * Tải ở thread nền nên không chặn game; chưa có dữ liệu thì presence dùng
 * banner mặc định.</p>
 */
public class ServerMappings {

	private static final String LIST_URL = "https://servermappings.lunarclientcdn.com/servers.json";
	private static final String LOGO_URL = "https://servermappings.lunarclientcdn.com/logos/";
	private static final String CACHE_NAME = "server-mappings.json";
	private static final long CACHE_TTL = 24L * 60L * 60L * 1000L;

	private static final ServerMappings INSTANCE = new ServerMappings();

	public static ServerMappings getInstance() {
		return INSTANCE;
	}

	/** Kết quả tra cứu: tên hiển thị và URL logo của server. */
	public static final class Entry {

		public final String name;
		public final String logoUrl;

		Entry(String name, String logoUrl) {
			this.name = name;
			this.logoUrl = logoUrl;
		}
	}

	private static final class Record {

		final String name;
		final String logoUrl;
		final String[] addresses;

		Record(String name, String logoUrl, String[] addresses) {
			this.name = name;
			this.logoUrl = logoUrl;
			this.addresses = addresses;
		}
	}

	private final List<Record> records = new ArrayList<Record>();
	private volatile boolean loading;

	private ServerMappings() {}

	/** Tải dữ liệu ở thread nền (gọi 1 lần lúc bật module). */
	public void load() {

		if(loading) {
			return;
		}

		loading = true;

		Thread thread = new Thread(new Runnable() {
			@Override
			public void run() {
				try {
					loadBlocking();
				} catch (Throwable t) {
					MixLogger.error("Server mappings: không tải được " + LIST_URL + " (" + t + ")");
				} finally {
					loading = false;
				}
			}
		}, "MixClient-ServerMappings");

		thread.setDaemon(true);
		thread.start();
	}

	/**
	 * Tra cứu theo host đang chơi. Address trong Server Mappings là hậu tố,
	 * nên {@code play.3fmc.com} khớp với entry {@code 3fmc.com}.
	 */
	public Entry lookup(String host) {

		if(host == null) {
			return null;
		}

		String target = host.toLowerCase(Locale.ROOT);
		List<Record> snapshot;

		synchronized(records) {
			if(records.isEmpty()) {
				return null;
			}
			snapshot = new ArrayList<Record>(records);
		}

		for(Record record : snapshot) {
			for(String address : record.addresses) {
				if(target.equals(address) || target.endsWith("." + address)) {
					return new Entry(record.name, record.logoUrl);
				}
			}
		}

		return null;
	}

	private void loadBlocking() {

		File cache = cacheFile();

		if(cache != null && cache.isFile() && System.currentTimeMillis() - cache.lastModified() < CACHE_TTL) {
			try {
				if(parse(readFile(cache))) {
					return;
				}
			} catch (Throwable t) {
				// cache hỏng: tải lại từ CDN bên dưới
			}
		}

		String json = download();

		if(json == null) {
			return;
		}

		if(parse(json) && cache != null) {
			try {
				writeFile(cache, json);
			} catch (Throwable t) {
				// không ghi được cache cũng không sao, dữ liệu đã nằm trong bộ nhớ
			}
		}
	}

	private boolean parse(String json) {

		JsonElement root = new JsonParser().parse(json);

		if(root == null || !root.isJsonArray()) {
			return false;
		}

		JsonArray array = root.getAsJsonArray();
		List<Record> parsed = new ArrayList<Record>(array.size());

		for(JsonElement element : array) {

			if(!element.isJsonObject()) {
				continue;
			}

			JsonObject object = element.getAsJsonObject();
			String id = string(object, "id");

			if(id == null || id.isEmpty()) {
				continue;
			}

			JsonElement inactive = object.get("inactive");
			if(inactive != null && inactive.isJsonPrimitive() && inactive.getAsBoolean()) {
				continue;
			}

			JsonElement addressesElement = object.get("addresses");

			if(addressesElement == null || !addressesElement.isJsonArray()) {
				continue;
			}

			JsonArray addressesArray = addressesElement.getAsJsonArray();
			List<String> addresses = new ArrayList<String>(addressesArray.size());

			for(JsonElement address : addressesArray) {
				String value = address.isJsonPrimitive() ? address.getAsString().trim().toLowerCase(Locale.ROOT) : "";
				if(!value.isEmpty()) {
					addresses.add(value);
				}
			}

			if(addresses.isEmpty()) {
				continue;
			}

			String name = string(object, "name");

			if(name == null || name.isEmpty()) {
				name = id;
			}

			parsed.add(new Record(name, LOGO_URL + id + ".png", addresses.toArray(new String[addresses.size()])));
		}

		if(parsed.isEmpty()) {
			return false;
		}

		synchronized(records) {
			records.clear();
			records.addAll(parsed);
		}

		return true;
	}

	private static String string(JsonObject object, String key) {

		JsonElement element = object.get(key);

		if(element == null || !element.isJsonPrimitive()) {
			return null;
		}

		return element.getAsString();
	}

	private String download() {

		HttpURLConnection connection = null;

		try {
			connection = (HttpURLConnection) new URL(LIST_URL).openConnection();
			connection.setConnectTimeout(5000);
			connection.setReadTimeout(10000);
			connection.setRequestProperty("User-Agent", "MixClient/" + Mix.getInstance().getVersion());

			if(connection.getResponseCode() != 200) {
				return null;
			}

			InputStream input = connection.getInputStream();

			try {
				return readAll(input);
			} finally {
				input.close();
			}
		} catch (Throwable t) {
			return null;
		} finally {
			if(connection != null) {
				connection.disconnect();
			}
		}
	}

	private File cacheFile() {

		try {
			return new File(Mix.getInstance().getFileManager().getCacheDir(), CACHE_NAME);
		} catch (Throwable t) {
			return null;
		}
	}

	private static String readFile(File file) throws Exception {

		InputStream input = new FileInputStream(file);

		try {
			return readAll(input);
		} finally {
			input.close();
		}
	}

	private static void writeFile(File file, String content) throws Exception {

		FileOutputStream output = new FileOutputStream(file);

		try {
			output.write(content.getBytes(StandardCharsets.UTF_8));
		} finally {
			output.close();
		}
	}

	private static String readAll(InputStream input) throws Exception {

		ByteArrayOutputStream buffer = new ByteArrayOutputStream(1 << 16);
		byte[] chunk = new byte[8192];
		int read;

		while((read = input.read(chunk)) > 0) {
			buffer.write(chunk, 0, read);
		}

		return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
	}
}
