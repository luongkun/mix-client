package mix.client.mixui.management.profile;

import java.awt.Color;
import java.io.File;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.CopyOnWriteArrayList;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import mix.client.mixui.Mix;
import mix.client.mixui.logger.MixLogger;
import mix.client.mixui.management.color.ColorManager;
import mix.client.mixui.management.color.Theme;
import mix.client.mixui.management.file.FileManager;
import mix.client.mixui.management.language.Language;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.HUDMod;
import mix.client.mixui.management.mods.Mod;
import mix.client.mixui.management.mods.ModManager;
import mix.client.mixui.management.mods.settings.Setting;
import mix.client.mixui.management.mods.settings.impl.BooleanSetting;
import mix.client.mixui.management.mods.settings.impl.ColorSetting;
import mix.client.mixui.management.mods.settings.impl.ComboSetting;
import mix.client.mixui.management.mods.settings.impl.ImageSetting;
import mix.client.mixui.management.mods.settings.impl.KeybindSetting;
import mix.client.mixui.management.mods.settings.impl.NumberSetting;
import mix.client.mixui.management.mods.settings.impl.SoundSetting;
import mix.client.mixui.management.mods.settings.impl.TextSetting;
import mix.client.mixui.management.profile.mainmenu.BackgroundManager;
import mix.client.mixui.utils.ColorUtils;
import mix.client.mixui.utils.JsonUtils;
import mix.client.mixui.utils.file.FileUtils;
import mix.client.shared.ProfileNames;

public class ProfileManager {

	private static final int THEME_SCHEMA = 2;
	private static final int BACKGROUND_SCHEMA = 2;
	private CopyOnWriteArrayList<Profile> profiles = new CopyOnWriteArrayList<Profile>();
	private BackgroundManager backgroundManager;
	private final String launchProfile = ProfileNames.normalize(System.getProperty("mixclient.profile"));
	
	public ProfileManager() {
		
		backgroundManager = new BackgroundManager();
		
		this.loadProfiles(true);
	}
	
	public void loadProfiles(boolean loadDefaultProfile) {
		
		File profileDir = Mix.getInstance().getFileManager().getProfileDir();
		int id = 0;
		
		profiles.clear();
		
		File selected = ProfileNames.file(profileDir, launchProfile);
		if (loadDefaultProfile) {
			File initial = selected.isFile() ? selected : ProfileNames.file(profileDir, "Default");
			if (initial.isFile()) load(initial);
		}
		File[] files = profileDir.listFiles();
		if (files == null) {
			files = new File[0];
		}
        for (File f : files) {
            if (FileUtils.getExtension(f).equals("json")) {
                try (Reader reader = Files.newBufferedReader(f.toPath(), StandardCharsets.UTF_8)) {
                    String serverIp = "";
                    ProfileIcon icon = ProfileIcon.GRASS;
                    ProfileType type = ProfileType.ALL;

                    Gson gson = new Gson();
                    JsonObject jsonObject = gson.fromJson(reader, JsonObject.class);
                    JsonObject profileData = JsonUtils.getObjectProperty(jsonObject, "Profile Data");

                    serverIp = JsonUtils.getStringProperty(profileData, "Server", "");
                    icon = ProfileIcon.getIconById(JsonUtils.getIntProperty(profileData, "Icon", ProfileIcon.GRASS.getId()));
                    type = ProfileType.getTypeById(JsonUtils.getIntProperty(profileData, "Type", ProfileType.ALL.getId()));

                    Profile p = new Profile(id, serverIp, f, icon);
                    p.setType(type);
                    profiles.add(p);
                    id++;
                } catch (Exception e) {
                    MixLogger.error("Failed to load profile", e);
                }
            }
        }
		profiles.add(new Profile(999, "", null, null));
	}
	
	public void save(File file, String serverIp, ProfileType type, ProfileIcon icon) {
		
		Mix instance = Mix.getInstance();
		ModManager modManager = instance.getModManager();
		ColorManager colorManager = instance.getColorManager();
		
		Path temp = null;
		try {
			Path target = file.toPath();
			Files.createDirectories(target.getParent());
			
			Gson gson = new Gson();
			
			JsonObject jsonObject = new JsonObject();
			JsonObject appJsonObject = new JsonObject();
			JsonObject modJsonObject = new JsonObject();
			JsonObject profileData = new JsonObject();
			
			profileData.addProperty("Icon", icon.getId());
			profileData.addProperty("Type", type.getId());
			profileData.addProperty("Server", serverIp);
			
			jsonObject.add("Profile Data", profileData);
			
			appJsonObject.addProperty("Accent Color", colorManager.getCurrentColor().getName());
			appJsonObject.addProperty("Theme", colorManager.getTheme().getId());
			appJsonObject.addProperty("Background", backgroundManager.getCurrentBackground().getId());
			appJsonObject.addProperty("Language", instance.getLanguageManager().getCurrentLanguage().getId());
			appJsonObject.addProperty("Theme Schema", THEME_SCHEMA);
			appJsonObject.addProperty("Background Schema", BACKGROUND_SCHEMA);
			
			jsonObject.add("Appearance", appJsonObject);
			
			for(Mod m : modManager.getMods()) {
				
				JsonObject mJsonObject = new JsonObject();
				
				mJsonObject.addProperty("Toggle", m.isToggled());
				
				if(m instanceof HUDMod) {
					
					HUDMod hMod = (HUDMod)m;
					
					mJsonObject.addProperty("Toggle", hMod.isToggled());
					mJsonObject.addProperty("X", hMod.getX());
					mJsonObject.addProperty("Y", hMod.getY());
					mJsonObject.addProperty("Width", hMod.getWidth());
					mJsonObject.addProperty("Height", hMod.getHeight());
					mJsonObject.addProperty("Scale", hMod.getScale());
				}
				
				modJsonObject.add(m.getNameKey(), mJsonObject);
				
				if(modManager.getSettingsByMod(m) != null) {
					
					JsonObject sJsonObject = new JsonObject();
					
					for(Setting s : modManager.getSettingsByMod(m)) {
						
						if(s instanceof ColorSetting) {
							
							ColorSetting cSetting = (ColorSetting) s;
							
							sJsonObject.addProperty(s.getNameKey(), cSetting.getColor().getRGB());
						}
						
						if(s instanceof BooleanSetting) {
							
							BooleanSetting bSetting = (BooleanSetting) s;
							
							sJsonObject.addProperty(s.getNameKey(), bSetting.isToggled());
						}
						
						if(s instanceof ComboSetting) {
							
							ComboSetting cSetting = (ComboSetting) s;
							
							sJsonObject.addProperty(s.getNameKey(), cSetting.getOption().getNameKey());
						}
						
						if(s instanceof NumberSetting) {
							
							NumberSetting nSetting = (NumberSetting) s;
							
							sJsonObject.addProperty(s.getNameKey(), nSetting.getValue());
						}
						
						if(s instanceof TextSetting) {
							
							TextSetting tSetting = (TextSetting) s;
							
							sJsonObject.addProperty(s.getNameKey(), tSetting.getText());
						}
						
						if(s instanceof KeybindSetting) {
							
							KeybindSetting kSetting = (KeybindSetting) s;
							
							sJsonObject.addProperty(s.getNameKey(), kSetting.getKeyCode());
						}
						
						if(s instanceof ImageSetting) {
							
							ImageSetting iSetting = (ImageSetting) s;
							
							sJsonObject.addProperty(s.getNameKey(), iSetting.getImage() == null ? "null" : iSetting.getImage().getName());
						}
						
						if(s instanceof SoundSetting) {
							
							SoundSetting sSetting = (SoundSetting) s;
							
							sJsonObject.addProperty(s.getNameKey(), sSetting.getSound() == null ? "null" : sSetting.getSound().getName());
						}
					}
					
					mJsonObject.add("Settings", sJsonObject);
				}
			}
			
			jsonObject.add("Mods", modJsonObject);
			
			temp = Files.createTempFile(target.getParent(), "profile-", ".tmp");
			try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
				gson.toJson(jsonObject, writer);
			}
			try {
				Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException exception) {
				Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch(Exception e) {
			MixLogger.error("Failed to save profile", e);
		} finally {
			if (temp != null) {
				try { Files.deleteIfExists(temp); } catch (Exception ignored) { }
			}
		}
	}
	
	public void save() {
		save(ProfileNames.file(Mix.getInstance().getFileManager().getProfileDir(), launchProfile), "", ProfileType.ALL, ProfileIcon.GRASS);
	}
	
	public void load(File file) {
		
		Mix instance = Mix.getInstance();
		ModManager modManager = instance.getModManager();
		ColorManager colorManager = instance.getColorManager();
		FileManager fileManager = instance.getFileManager();
		
		if(file == null) {
			return;
		}
		
		try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
			
            Gson gson = new Gson();
            JsonObject jsonObject = gson.fromJson(reader, JsonObject.class);
            JsonObject appJsonObject = JsonUtils.getObjectProperty(jsonObject, "Appearance");
			JsonObject modJsonObject = JsonUtils.getObjectProperty(jsonObject, "Mods");
			
			int themeSchema = JsonUtils.getIntProperty(appJsonObject, "Theme Schema", 1);
			int themeId = JsonUtils.getIntProperty(appJsonObject, "Theme", Theme.DARK.getId());
			if (themeSchema < THEME_SCHEMA && themeId == Theme.LIGHT.getId()) {
				themeId = Theme.DARK.getId();
			}
			colorManager.setCurrentColor(colorManager.getColorByName(JsonUtils.getStringProperty(appJsonObject, "Accent Color", "Default")));
			colorManager.setTheme(Theme.getThemeById(themeId));
			int backgroundSchema = JsonUtils.getIntProperty(appJsonObject, "Background Schema", 1);
			int backgroundId = JsonUtils.getIntProperty(appJsonObject, "Background", 0);
			if (backgroundSchema < BACKGROUND_SCHEMA && backgroundId >= 1 && backgroundId <= 3) {
				backgroundId = 0;
			}
			backgroundManager.setCurrentBackground(backgroundManager.getBackgroundById(backgroundId));
			instance.getLanguageManager().setCurrentLanguage(Language.getLanguageById(JsonUtils.getStringProperty(appJsonObject, "Language", Language.ENGLISH.getId())));
			
			for(Mod m : modManager.getMods()) {
				
				JsonObject mJsonObject = JsonUtils.getObjectProperty(modJsonObject, m.getNameKey());
				
				if(mJsonObject != null) {
					
					m.setToggled(m.isForced() || JsonUtils.getBooleanProperty(mJsonObject, "Toggle", false));
					
					if(m instanceof HUDMod) {
						
						HUDMod hMod = (HUDMod) m;
						
						hMod.setX(JsonUtils.getIntProperty(mJsonObject, "X", 100));
						hMod.setY(JsonUtils.getIntProperty(mJsonObject, "Y", 100));
						hMod.setWidth(JsonUtils.getIntProperty(mJsonObject, "Width", 100));
						hMod.setHeight(JsonUtils.getIntProperty(mJsonObject, "Height", 100));
						hMod.setScale(JsonUtils.getFloatProperty(mJsonObject, "Scale", 1));
					}
					
					if(modManager.getSettingsByMod(m) != null) {
						
						JsonObject sJsonObject = JsonUtils.getObjectProperty(mJsonObject, "Settings");
						
						if(sJsonObject != null) {
							for(Setting s : modManager.getSettingsByMod(m)) {
								
								if(s instanceof ColorSetting) {
									
									ColorSetting cSetting = (ColorSetting) s;
									
									cSetting.setColor(ColorUtils.getColorByInt(JsonUtils.getIntProperty(sJsonObject, s.getNameKey(), Color.RED.getRGB())));
								}
								
								if(s instanceof BooleanSetting) {
									
									BooleanSetting bSetting = (BooleanSetting) s;
									
									/* Missing key (setting added after this profile was saved)
									   keeps the setting's own default instead of forcing false. */
									bSetting.setToggled(JsonUtils.getBooleanProperty(sJsonObject, s.getNameKey(), bSetting.isToggled()));
								}
								
								if(s instanceof ComboSetting) {
									
									ComboSetting cSetting = (ComboSetting) s;
									String optionKey = JsonUtils.getStringProperty(sJsonObject, s.getNameKey(), cSetting.getDefaultOption().getNameKey());
									if (themeSchema < THEME_SCHEMA
											&& s.getNameKey().equals(TranslateText.HUD_THEME.getKey())
											&& optionKey.equals(TranslateText.NORMAL.getKey())) {
										optionKey = TranslateText.LIQUID_GLASS.getKey();
									}
									cSetting.setOption(cSetting.getOptionByNameKey(optionKey));
								}
								
								if(s instanceof NumberSetting) {
									
									NumberSetting nSetting = (NumberSetting) s;
									
									nSetting.setValue(JsonUtils.getDoubleProperty(sJsonObject, s.getNameKey(), nSetting.getDefaultValue()));
								}
								
								if(s instanceof TextSetting) {
									
									TextSetting tSetting = (TextSetting) s;
									
									tSetting.setText(JsonUtils.getStringProperty(sJsonObject, s.getNameKey(), tSetting.getDefaultText()));
								}
								
								if(s instanceof KeybindSetting) {
									
									KeybindSetting kSetting = (KeybindSetting) s;
									
									kSetting.setKeyCode(JsonUtils.getIntProperty(sJsonObject, s.getNameKey(), kSetting.getDefaultKeyCode()));
								}
								
								if(s instanceof ImageSetting) {
									
									ImageSetting iSetting = (ImageSetting) s;
									
									File cacheDir = new File(fileManager.getCacheDir(), "custom-image");
									
									if(cacheDir.exists()) {
										
										File image = new File(cacheDir, JsonUtils.getStringProperty(sJsonObject, s.getNameKey(), null));
										
										if(image != null && image.exists()) {
											iSetting.setImage(image);
										}
									}
								}
								
								if(s instanceof SoundSetting) {
									
									SoundSetting sSetting = (SoundSetting) s;
									
									File cacheDir = new File(fileManager.getCacheDir(), "custom-sound");
									
									if(cacheDir.exists()) {
										
										File image = new File(cacheDir, JsonUtils.getStringProperty(sJsonObject, s.getNameKey(), null));
										
										if(image != null && image.exists()) {
											sSetting.setSound(image);
										}
									}
								}
							}
						}
					}
				}
			}
		} catch (Exception e) {
			MixLogger.error("Failed to load profile", e);
		}
	}
	
	public void delete(Profile profile) {
		profiles.remove(profile);
		profile.getJsonFile().delete();
	}
	
	public BackgroundManager getBackgroundManager() {
		return backgroundManager;
	}

	public CopyOnWriteArrayList<Profile> getProfiles() {
		return profiles;
	}
}
