package mix.client.mixui.management.account;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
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
			
			if(getAccountByName(currentAccount).getType().equals(AccountType.MICROSOFT)) {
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

			}else if(AccountType.TOKEN.equals(getAccountByName(currentAccount).getType())) {

				Account tokenAcc = getAccountByName(currentAccount);
				File tokenSkin = new File(skinDir, tokenAcc.getName() + ".png");

				((IMixinMinecraft) mc).setSession(new Session(tokenAcc.getName(), tokenAcc.getUuid(), tokenAcc.getRefreshToken(), "mojang"));

				if(tokenSkin.exists()) {
					tokenAcc.setSkinFile(tokenSkin);
				}

			}else {
				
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
		
		try (FileWriter writer = new FileWriter(new File(fileManager.getMixDir(), "Account.json"))) {
			 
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
				accJsonObject.addProperty("Refresh Token", acc.getRefreshToken());
				accJsonObject.addProperty("Account Type", acc.getType().getId());
				
				jsonArray.add(accJsonObject);
			}
			
			jsonObject.add("Accounts", jsonArray);
			
			gson.toJson(jsonObject, writer);
		} catch (Exception e) {
			MixLogger.error("Failed to save account", e);
		}
	}
	
	public boolean load() {
		boolean dropped = false;
		
		FileManager fileManager = Mix.getInstance().getFileManager();
		
		try (FileReader reader = new FileReader(new File(fileManager.getMixDir(), "Account.json"))) {
			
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
						if(AccountType.LAUNCHER.equals(type)) {
							/* older builds persisted the launcher session's token here */
							dropped = true;
							continue;
						}
						accounts.add(new Account(JsonUtils.getStringProperty(accJsonObject, "Name", "null"), JsonUtils.getStringProperty(accJsonObject, "UUID", "null"),
								JsonUtils.getStringProperty(accJsonObject, "Refresh Token", "0"), type));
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
