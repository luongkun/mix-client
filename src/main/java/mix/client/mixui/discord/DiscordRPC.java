package mix.client.mixui.discord;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import mix.client.mixui.discord.ipc.IPCClient;
import mix.client.mixui.discord.ipc.IPCListener;
import mix.client.mixui.discord.ipc.entities.RichPresence;
import mix.client.mixui.discord.ipc.exceptions.NoDiscordClientException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

public class DiscordRPC {

	/* Discord lấy tên ứng dụng từ application có ID dưới đây, và ảnh từ các
	   asset đã upload trên Developer Portal của application đó. */
	private static final long APPLICATION_ID = 1497947597292175400L;

	/* Banner của client: asset tên "icon". */
	private static final String CLIENT_IMAGE_KEY = "icon";
	private static final String CLIENT_IMAGE_TEXT = "Mix Client";

	/* Dòng đầu của presence, giống Badlion: "Playing Minecraft 1.8.9". */
	private static final String GAME_VERSION = "1.8.9";

	private static final long RECONNECT_DELAY = 10000L;
	private static final long REFRESH_INTERVAL = 15000L;

	/* Fallback khi server không có trong Server Mappings: nhãn host -> tên
	   hiển thị, và nhãn cũng là tên asset banner đã upload trên Developer Portal. */
	private static final Map<String, String> KNOWN_SERVERS = new LinkedHashMap<String, String>();

	static {
		KNOWN_SERVERS.put("hypixel", "Hypixel");
		KNOWN_SERVERS.put("minemen", "Minemen Club");
		KNOWN_SERVERS.put("pvpland", "PvP Land");
		KNOWN_SERVERS.put("cubecraft", "CubeCraft");
		KNOWN_SERVERS.put("2b2t", "2b2t");
		KNOWN_SERVERS.put("mccentral", "MC-Central");
		KNOWN_SERVERS.put("3fmc", "3FMC");
	}

	/* Lấy tại thời điểm gọi: module được tạo ở tick đầu, không giữ tham chiếu cũ. */
	private Minecraft mc() {
		return Minecraft.getMinecraft();
	}

	private IPCClient client;
	private OffsetDateTime startTimestamp;
	private long lastAttempt;
	private long lastRefresh;
	private String lastDetails, lastState, lastImage;

	public void start() {

		if(client != null) {
			return;
		}

		lastAttempt = System.currentTimeMillis();
		startTimestamp = OffsetDateTime.now();

		/* Danh sách server (tên + logo) chạy ở thread nền, không chặn game. */
		ServerMappings.getInstance().load();

		IPCClient newClient = new IPCClient(APPLICATION_ID);

		newClient.setListener(new IPCListener() {
			@Override
			public void onReady(IPCClient readyClient) {

				lastDetails = null;
				lastState = null;
				lastImage = null;

				send(readyClient);
			}
		});

		try {
			newClient.connect();
			client = newClient;
		} catch (NoDiscordClientException e) {
			client = null;
		} catch (RuntimeException e) {
			// Pipe lỗi khi Discord đang khởi động: để tick sau thử lại.
			client = null;
		}
	}

	/* Được gọi mỗi tick: tự kết nối lại khi Discord chưa mở, và cập nhật
	   presence khi người chơi đổi server. */
	public void update() {

		if(client == null) {
			if(System.currentTimeMillis() - lastAttempt >= RECONNECT_DELAY) {
				start();
			}
			return;
		}

		send(client);
	}

	private void send(IPCClient target) {

		if(target == null) {
			return;
		}

		String details = "Playing Minecraft " + GAME_VERSION;
		String state = getState();
		String imageKey = getImageKey();
		String imageText = getImageText();

		long now = System.currentTimeMillis();
		boolean changed = !details.equals(lastDetails)
				|| (state == null ? lastState != null : !state.equals(lastState))
				|| !imageKey.equals(lastImage);

		if(!changed && now - lastRefresh < REFRESH_INTERVAL) {
			return;
		}

		RichPresence.Builder builder = new RichPresence.Builder()
				.setDetails(details)
				.setState(state)
				.setLargeImage(imageKey, imageText);

		/* Server có logo riêng thì ảnh nhỏ là logo Mix Client, giống badge
		   của Badlion; server lạ thì banner client đã nằm ở ảnh lớn rồi. */
		if(!imageKey.equals(CLIENT_IMAGE_KEY)) {
			builder.setSmallImage(CLIENT_IMAGE_KEY, CLIENT_IMAGE_TEXT);
		}

		if(startTimestamp != null) {
			builder.setStartTimestamp(startTimestamp);
		}

		try {
			target.sendRichPresence(builder.build());
			lastDetails = details;
			lastState = state;
			lastImage = imageKey;
			lastRefresh = now;
		} catch (Exception e) {
			// Discord vừa đóng: nhả client để tick sau kết nối lại.
			stop();
		}
	}

	/* Dòng thứ hai: "on <server>" khi chơi multiplayer, "Singleplayer" khi
	   chơi một mình, không có gì ở main menu. */
	private String getState() {

		Minecraft mc = mc();

		if(mc == null || mc.thePlayer == null) {
			return null;
		}

		if(mc.isSingleplayer()) {
			return "Singleplayer";
		}

		String host = getServerHost();

		if(host == null) {
			return "Multiplayer";
		}

		return "on " + getServerName(host);
	}

	/* Tên server: ưu tiên Server Mappings (nguồn các client dùng), sau đó tới
	   danh sách tự khai báo, cuối cùng là tên miền rút gọn. */
	private String getServerName(String host) {

		ServerMappings.Entry entry = ServerMappings.getInstance().lookup(host);

		if(entry != null) {
			return entry.name;
		}

		String label = serverLabel(host);

		if(label == null) {
			return host;
		}

		if(KNOWN_SERVERS.containsKey(label)) {
			return KNOWN_SERVERS.get(label);
		}

		if(label.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
			return label;
		}

		return Character.toUpperCase(label.charAt(0)) + label.substring(1);
	}

	/* Banner: logo server lấy trực tiếp từ CDN Server Mappings (Rich Presence
	   nhận URL https cho ảnh), không có thì asset đã upload, cuối cùng là
	   banner Mix Client. */
	private String getImageKey() {

		String host = getServerHost();

		if(host != null) {
			ServerMappings.Entry entry = ServerMappings.getInstance().lookup(host);

			if(entry != null) {
				return entry.logoUrl;
			}

			String label = serverLabel(host);

			if(label != null && KNOWN_SERVERS.containsKey(label)) {
				return label;
			}
		}

		return CLIENT_IMAGE_KEY;
	}

	private String getImageText() {

		String host = getServerHost();

		if(host != null) {
			ServerMappings.Entry entry = ServerMappings.getInstance().lookup(host);

			if(entry != null) {
				return entry.name;
			}

			String label = serverLabel(host);

			if(label != null && KNOWN_SERVERS.containsKey(label)) {
				return KNOWN_SERVERS.get(label);
			}
		}

		return CLIENT_IMAGE_TEXT;
	}

	/* Host của server đang chơi (không gồm port), null nếu không ở multiplayer. */
	private String getServerHost() {

		Minecraft mc = mc();

		if(mc == null || mc.thePlayer == null || mc.isSingleplayer()) {
			return null;
		}

		ServerData serverData = mc.getCurrentServerData();

		if(serverData == null || serverData.serverIP == null || serverData.serverIP.isEmpty()) {
			return null;
		}

		String host = serverData.serverIP.trim();
		int portIndex = host.indexOf(':');

		if(portIndex > 0) {
			host = host.substring(0, portIndex);
		}

		return host.isEmpty() ? null : host;
	}

	/* Nhãn server: phần đầu tên miền, bỏ các tiền tố phổ biến, ví dụ
	   "play.hypixel.net" -> "hypixel", "3fmc.net" -> "3fmc". */
	private String serverLabel(String host) {

		String lower = host.trim().toLowerCase(Locale.ROOT);
		int portIndex = lower.indexOf(':');

		if(portIndex > 0) {
			lower = lower.substring(0, portIndex);
		}

		if(lower.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
			return lower;
		}

		for(String prefix : new String[] {"www.", "play.", "mc.", "hub."}) {
			if(lower.startsWith(prefix) && lower.length() > prefix.length()) {
				lower = lower.substring(prefix.length());
				break;
			}
		}

		int dotIndex = lower.indexOf('.');
		String label = dotIndex > 0 ? lower.substring(0, dotIndex) : lower;

		return label.isEmpty() ? null : label;
	}

	public void stop() {

		if(client != null) {
			try {
				client.close();
			} catch (Exception e) {
				// bỏ qua: pipe đã đóng
			}
			client = null;
		}

		lastDetails = null;
		lastState = null;
		lastImage = null;
	}

	public IPCClient getClient() {
		return client;
	}

	public boolean isStarted() {
		return client != null;
	}
}
