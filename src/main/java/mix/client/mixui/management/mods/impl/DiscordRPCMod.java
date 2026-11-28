package mix.client.mixui.management.mods.impl;

import mix.client.mixui.discord.DiscordRPC;
import mix.client.mixui.management.event.EventTarget;
import mix.client.mixui.management.event.impl.EventTick;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.Mod;
import mix.client.mixui.management.mods.ModCategory;

public class DiscordRPCMod extends Mod {

	/* Khởi tạo muộn: Mod constructor gọi setup() -> setToggled() -> onEnable()
	   trước khi field của lớp con được gán, nên không được tạo sẵn ở đây. */
	private DiscordRPC discord;
	private boolean running;

	public DiscordRPCMod() {
		super(TranslateText.DISCORD_RPC, TranslateText.DISCORD_RPC_DESCRIPTION, ModCategory.OTHER);
	}

	@Override
	public void setup() {
		/* Ẩn khỏi mod menu và luôn bật: đây là tính năng nền của client. */
		this.setHide(true);
		this.setToggled(true);
	}

	@Override
	public void setToggled(boolean toggled) {
		/* Profile cũ có thể đã lưu Toggle=false cho module này; luôn giữ bật. */
		super.setToggled(true);
	}

	@Override
	public void onEnable() {
		if(running) {
			return;
		}
		running = true;
		super.onEnable();
	}

	@Override
	public void onDisable() {
		if(!running) {
			return;
		}
		running = false;
		super.onDisable();

		if(discord != null) {
			discord.stop();
		}
	}

	@EventTarget
	public void onTick(EventTick event) {
		if(!running) {
			return;
		}

		if(discord == null) {
			discord = new DiscordRPC();
		}

		discord.update();
	}
}
