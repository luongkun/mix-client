package mix.client.mixui.management.account;

import java.io.File;
import java.io.FileReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Iterator;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import mix.client.mixui.Mix;
import mix.client.mixui.injection.interfaces.IMixinMinecraft;
import mix.client.mixui.logger.MixLogger;
import mix.client.mixui.management.account.microsoft.MicrosoftAuthentication;
import mix.client.mixui.management.file.FileManager;
import mix.client.mixui.management.security.AccountTokenStore;
import mix.client.mixui.management.notification.NotificationType;
import mix.client.mixui.utils.JsonUtils;
import mix.client.mixui.utils.Multithreading;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Session;

public class AccountManager {

	private Minecraft mc = Minecraft.getMinecraft();
	
	private ArrayList<Account> accounts = new ArrayList<Account>();
	private MicrosoftAuthentication authenticator = new MicrosoftAuthentication();
	private String currentAccount;
	/* Accounts panel toggle (Adapt's "Sign in on launch"); true keeps the old
	   behaviour of restoring the last saved account when the client starts. */
	private boolean autoLogin = true;
	private final AccountTokenStore tokenStore = new AccountTokenStore(MixLogger::error);
	private boolean credentialWarningShown;
	
	public AccountManager() {
		
		FileManager fileManager = Mix.getInstance().getFileManager();
		File microsoftDir = new File(fileManager.getExternalDir(), "microsoft");
		File accountFile = new File(fileManager.getMixDir(), "Account.json");
		File skinDir = new File(fileManager.getCacheDir(), "skin");
		
		if(!microsoftDir.exists()) {
			fileManager.createDir(microsoftDir);
		}
		
		if(!accountFile.exists()) {
			fileManager.createFile(accountFile);
		}
		
		if(!skinDir.exists()) {
			fileManager.createDir(skinDir);
		}
		
		if(accountFile.length() > 0) {
			/* drops launcher accounts that older builds wrote with the session token */
			if(load()) {
				save();
			}
		}
		
		adoptLauncherSession();
		
		if(autoLogin && getAccountByName(currentAccount) != null) {
			
			if(getAccountByName(currentAccount).getType().equals(AccountType.MICROSOFT)
					&& !getAccountByName(currentAccount).getRefreshToken().isEmpty()) {
				Multithreading.runAsync(()-> {
					authenticator.loginWithRefreshToken(getAccountByName(currentAccount).getRefreshToken());
				});
			}else if(AccountType.LAUNCHER.equals(getAccountByName(currentAccount).getType())) {

				Account launcherAcc = getAccountByName(currentAccount);
				File launcherSkin = new File(skinDir, launcherAcc.getName() + ".png");

				((IMixinMinecraft) mc).setSession(new Session(launcherAcc.getName(), launcherAcc.getUuid(), launcherAcc.getRefreshToken(), "mojang"));

				if(launcherSkin.exists()) {
					launcherAcc.setSkinFile(launcherSkin);
				}

			}else if(AccountType.TOKEN.equals(getAccountByName(currentAccount).getType())
					&& !getAccountByName(currentAccount).getRefreshToken().isEmpty()) {

				Account tokenAcc = getAccountByName(currentAccount);
				File tokenSkin = new File(skinDir, tokenAcc.getName() + ".png");

				((IMixinMinecraft) mc).setSession(new Session(tokenAcc.getName(), tokenAcc.getUuid(), tokenAcc.getRefreshToken(), "mojang"));

				if(tokenSkin.exists()) {
					tokenAcc.setSkinFile(tokenSkin);
				}

			}else if(AccountType.OFFLINE.equals(getAccountByName(currentAccount).getType())) {
				
				Account acc = getAccountByName(currentAccount);
				File f = new File(skinDir, acc.getName() + ".png");
				
		        ((IMixinMinecraft) mc).setSession(new Session(acc.getName(), "0", "0", "mojang"));
		        
		        if(f.exists()) {
		        	acc.setSkinFile(f);
		        } else {
					mc.getTextureManager().bindTexture(new ResourceLocation("textures/entity/steve.png"));
		        }
			}
		}
	}
	
	private void adoptLauncherSession() {

		Session session = mc.getSession();

		if(session == null) {
			return;
		}

		String token = session.getToken();
		String name = session.getUsername();

		if(token == null || token.length() < 100 || name == null || name.trim().isEmpty()) {
			return;
		}

		Account existing = getAccountByName(name);

		if(existing != null) {
			accounts.remove(existing);
		}

		Account account = new Account(name, session.getPlayerID(), token, AccountType.LAUNCHER);

		accounts.add(account);
		currentAccount = name;

		/* kept in memory only: the token is the live session and never reaches
		   disk. save() leaves launcher accounts out for the same reason. */
	}
	
	public void save() {
		
		FileManager fileManager = Mix.getInstance().getFileManager();
		
		Path temp = null;
		try {
			 
			Gson gson = new Gson();
			JsonObject jsonObject = new JsonObject();
			JsonArray jsonArray = new JsonArray();
			
			jsonObject.addProperty("Current Account", currentAccount);
			jsonObject.addProperty("Auto Login", autoLogin);
			
			for(Account acc : accounts) {
				
				if(AccountType.LAUNCHER.equals(acc.getType())) {
					continue;
				}
				JsonObject accJsonObject = new JsonObject();
				
				accJsonObject.addProperty("Name", acc.getName());
				accJsonObject.addProperty("UUID", acc.getUuid());
				if (!AccountType.OFFLINE.equals(acc.getType())) {
					String protectedToken = acc.getRefreshToken().isEmpty()
							? acc.getProtectedToken() : tokenStore.protect(acc.getRefreshToken());
					if (protectedToken != null && !protectedToken.isEmpty()) {
						accJsonObject.addProperty("Protected Token", protectedToken);
						acc.setProtectedToken(protectedToken);
					}
				}
				accJsonObject.addProperty("Account Type", acc.getType().getId());
				
				jsonArray.add(accJsonObject);
			}
			
			jsonObject.add("Accounts", jsonArray);
			
			Path target = new File(fileManager.getMixDir(), "Account.json").toPath();
			temp = Files.createTempFile(target.getParent(), "accounts-", ".tmp");
			try (java.io.Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
				gson.toJson(jsonObject, writer);
			}
			try {
				Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException exception) {
				Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
			}
			if (tokenStore.hasWarning() && !credentialWarningShown && Mix.getInstance().getNotificationManager() != null) {
				credentialWarningShown = true;
				Mix.getInstance().getNotificationManager().post("Account storage",
						"Windows credential protection is unavailable. New sign-ins last for this game session only.", NotificationType.ERROR);
			}
		} catch (Exception e) {
			MixLogger.error("Failed to save account", e);
		} finally {
			if (temp != null) {
				try { Files.deleteIfExists(temp); } catch (Exception ignored) { }
			}
		}
	}
	
	public boolean load() {
		boolean dropped = false;
		
		FileManager fileManager = Mix.getInstance().getFileManager();
		
		try (java.io.Reader reader = Files.newBufferedReader(new File(fileManager.getMixDir(), "Account.json").toPath(), StandardCharsets.UTF_8)) {
			
			Gson gson = new Gson();
			JsonObject jsonObject = gson.fromJson(reader, JsonObject.class);
			
			if(jsonObject != null && jsonObject.isJsonObject()) {
				
				JsonArray jsonArray = JsonUtils.getArrayProperty(jsonObject, "Accounts");
				
				currentAccount = JsonUtils.getStringProperty(jsonObject, "Current Account", "null");
				autoLogin = JsonUtils.getBooleanProperty(jsonObject, "Auto Login", true);
				
				if(jsonArray != null) {
					
					Iterator<JsonElement> iterator = jsonArray.iterator();
					
					while(iterator.hasNext()) {
						
						JsonElement jsonElement = (JsonElement) iterator.next();
						JsonObject accJsonObject = gson.fromJson(jsonElement, JsonObject.class);
						
						AccountType type = AccountType.getAccountTypeById(JsonUtils.getIntProperty(accJsonObject, "Account Type", 0));
						if (type == null) continue;
						if(AccountType.LAUNCHER.equals(type)) {
							/* older builds persisted the launcher session's token here */
							dropped = true;
							continue;
						}
						String protectedToken = JsonUtils.getStringProperty(accJsonObject, "Protected Token", "");
						String token = AccountType.OFFLINE.equals(type) ? "0" : tokenStore.unprotect(protectedToken);
						if (accJsonObject.has("Refresh Token")) {
							dropped = true;
							if (protectedToken.isEmpty() && !AccountType.OFFLINE.equals(type)) {
								token = JsonUtils.getStringProperty(accJsonObject, "Refresh Token", "");
							}
						}
						Account account = new Account(JsonUtils.getStringProperty(accJsonObject, "Name", "null"),
								JsonUtils.getStringProperty(accJsonObject, "UUID", "null"), token, type);
						account.setProtectedToken(protectedToken);
						accounts.add(account);
					}
				}
			}
		} catch (Exception e) {
			MixLogger.error("Failed to load account", e);
			return false;
		}
		return dropped;
	}
	
	public Account getCurrentAccount() {
		return getAccountByName(currentAccount);
	}
	
	public void setCurrentAccount(Account account) {
		this.currentAccount = account == null ? null : account.getName();
	}
	
	public Account getAccountByName(String name) {
		
		for(Account acc : accounts) {
			if(acc.getName().equals(name)) {
				return acc;
			}
		}
		
		return null;
	}
	
	public ArrayList<Account> getAccounts() {
		return accounts;
	}

	/** Moves a saved account to {@code index}, keeping the panel's drag order. */
	public void moveAccount(Account account, int index) {

		if(account == null || !accounts.contains(account)) {
			return;
		}

		accounts.remove(account);
		accounts.add(Math.max(0, Math.min(index, accounts.size())), account);
	}

	public boolean isAutoLogin() {
		return autoLogin;
	}

	public void setAutoLogin(boolean autoLogin) {
		this.autoLogin = autoLogin;
		save();
	}

	public MicrosoftAuthentication getAuthenticator() {
		return authenticator;
	}
}
