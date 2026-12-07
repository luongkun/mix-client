package mix.client.mixui.management.mods.impl;

import java.util.ArrayList;
import java.util.List;

import mix.client.mixui.management.event.EventTarget;
import mix.client.mixui.management.event.impl.EventRendererLivingEntity;
import mix.client.mixui.management.event.impl.EventUpdate;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.Mod;
import mix.client.mixui.management.mods.ModCategory;
import mix.client.mixui.management.mods.settings.impl.BooleanSetting;
import mix.client.mixui.management.mods.settings.impl.NumberSetting;
import mix.client.mixui.utils.ServerUtils;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;

public class FPSBoostMod extends Mod {

	private static FPSBoostMod instance;

	private BooleanSetting chunkDelaySetting = new BooleanSetting(TranslateText.CHUNK_DELAY, this, false);
	private NumberSetting delaySetting = new NumberSetting(TranslateText.DELAY, this, 5, 1, 12, true);
	private BooleanSetting hideArmorStandSetting = new BooleanSetting(TranslateText.HIDE_ARMOR_STAND, this, false);
	private BooleanSetting removeBotSetting = new BooleanSetting(TranslateText.REMOVE_BOT, this, false);

	public FPSBoostMod() {
		super(TranslateText.FPS_BOOST, TranslateText.FPS_BOOST_DESCRIPTION, ModCategory.OTHER);

		instance = this;
	}

	@EventTarget
	public void onUpdate(EventUpdate event) {
		if (removeBotSetting.isToggled() && mc.theWorld != null) {
			List<Entity> toRemove = null;
			for (Entity entity : mc.theWorld.loadedEntityList) {
				if (entity != null && entity != mc.thePlayer && entity.isInvisible() && !ServerUtils.isInTablist(entity)) {
					if (toRemove == null) {
						toRemove = new ArrayList<Entity>();
					}
					toRemove.add(entity);
				}
			}
			if (toRemove != null) {
				for (Entity entity : toRemove) {
					mc.theWorld.removeEntity(entity);
				}
			}
		}
	}

	@EventTarget
	public void onRendererLivingEntity(EventRendererLivingEntity event) {
		if (hideArmorStandSetting.isToggled()) {
			Entity entity = event.getEntity();
			if (entity instanceof EntityArmorStand) {
				event.setCancelled(true);
			}
		}
	}

	public static FPSBoostMod getInstance() {
		return instance;
	}

	public BooleanSetting getChunkDelaySetting() {
		return chunkDelaySetting;
	}

	public NumberSetting getDelaySetting() {
		return delaySetting;
	}
}
