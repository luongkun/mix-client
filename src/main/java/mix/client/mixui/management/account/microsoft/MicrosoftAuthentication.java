package mix.client.mixui.management.account.microsoft;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.util.UUIDTypeAdapter;

import mix.client.mixui.Mix;
import mix.client.mixui.MixAPI;
import mix.client.mixui.injection.interfaces.IMixinMinecraft;
import mix.client.mixui.logger.MixLogger;
import mix.client.mixui.management.account.Account;
import mix.client.mixui.management.account.AccountManager;
import mix.client.mixui.management.account.AccountType;
import mix.client.mixui.management.account.skin.SkinDownloader;
import mix.client.mixui.management.cape.CapeManager;
import mix.client.mixui.management.file.FileManager;
import mix.client.mixui.management.profile.mainmenu.BackgroundManager;
import mix.client.mixui.management.profile.mainmenu.impl.CustomBackground;
import mix.client.mixui.utils.network.HttpUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Session;

public class MicrosoftAuthentication {

	/**
	 * Completion for a refresh/sign-in attempt. Runs on the Minecraft thread, so
	 * the caller can touch UI state directly: {@code account} is non-null on
	 * success, {@code error} holds a short user-facing message otherwise.
	 */
	public interface Callback {
		void onResult(Account account, String error);
	}

	private Minecraft mc = Minecraft.getMinecraft();

	private SkinDownloader skinDownloader;

	public MicrosoftAuthentication() {
		skinDownloader = new SkinDownloader();
	}

	public void loginWithRefreshToken(String refreshToken) {
		loginWithRefreshToken(refreshToken, null);
	}

	public void loginWithRefreshToken(final String refreshToken, final Callback callback) {

		try {

			if (refreshToken == null || refreshToken.trim().isEmpty()) {
				complete(callback, null, "Microsoft rejected the sign-in. Add the account again.");
				return;
			}

			Map<String, String> params = new HashMap<String, String>();
			params.put("client_id", "00000000402b5328");
			params.put("grant_type", "refresh_token");
			params.put("refresh_token", refreshToken);
			JsonObject response = HttpUtils.postForm("https://login.live.com/oauth20_token.srf", params);

			if(response == null || !response.has("access_token")) {
				complete(callback, null, "Microsoft rejected the sign-in. Add the account again.");
				return;
			}

			getXboxLiveToken(response.get("access_token").getAsString(),
					response.has("refresh_token") ? response.get("refresh_token").getAsString() : refreshToken, callback);

		} catch (Throwable t) {
			logFailure("Failed to refresh the Microsoft token", t);
			complete(callback, null, "Microsoft sign-in failed. Check your connection.");
		}
	}

	public void loginWithUrl(String url) {
		try {
			getMicrosoftToken(new URL(url));
		} catch (MalformedURLException e) {}
	}

	public void loginWithPopUpWindow(Runnable afterLogin) {
		new MicrosoftLoginWindow(afterLogin);
	}

    /** Extracts and URL-decodes the OAuth {@code code} query parameter safely. */
	public static String extractAuthorizationCode(URL tokenURL) {
		if (tokenURL == null) {
			return null;
		}
		String query = tokenURL.getQuery();
		if (query == null || query.isEmpty()) {
			return null;
		}
		for (String pair : query.split("&")) {
			int eq = pair.indexOf('=');
			if (eq <= 0) {
				continue;
			}
			if ("code".equals(pair.substring(0, eq))) {
				String value = HttpUtils.decode(pair.substring(eq + 1));
				return value.isEmpty() ? null : value;
			}
		}
		return null;
	}

    private void getMicrosoftToken(URL tokenURL) {

        try {

            String code = extractAuthorizationCode(tokenURL);
            if (code == null) {
                MixLogger.error("Microsoft browser sign-in redirect had no authorization code.");
                return;
            }

            Map<String, String> params = new HashMap<String, String>();
            params.put("client_id", "00000000402b5328");
            params.put("grant_type", "authorization_code");
            params.put("redirect_uri", "https://login.live.com/oauth20_desktop.srf");
            params.put("code", code);
            JsonObject response = HttpUtils.postForm("https://login.live.com/oauth20_token.srf", params);

            if(response == null || !response.has("access_token") || !response.has("refresh_token")) {
                MixLogger.error("Microsoft rejected the browser sign-in.");
                return;
            }

            getXboxLiveToken(response.get("access_token").getAsString(), response.get("refresh_token").getAsString(), null);

        } catch (Throwable t) {
            logFailure("Failed to finish the Microsoft browser sign-in", t);
        }
    }

    private void getXboxLiveToken(String token, String refreshToken, Callback callback) {

        try {

            JsonObject properties = new JsonObject();
            properties.addProperty("AuthMethod", "RPS");
            properties.addProperty("SiteName", "user.auth.xboxlive.com");
            properties.addProperty("RpsTicket", "d=" + token);

            JsonObject request = new JsonObject();
            request.add("Properties", properties);
            request.addProperty("RelyingParty", "http://auth.xboxlive.com");
            request.addProperty("TokenType", "JWT");

            JsonObject response = HttpUtils.postJson("https://user.auth.xboxlive.com/user/authenticate", request);

            if(response == null || !response.has("Token")) {
                complete(callback, null, "Xbox Live rejected the sign-in.");
                return;
            }

            getXSTS(response.get("Token").getAsString(), refreshToken, callback);

        } catch (Throwable t) {
            logFailure("Failed to exchange the Microsoft token with Xbox Live", t);
            complete(callback, null, "Microsoft sign-in failed. Check your connection.");
        }
    }

    private void getXSTS(String token, String refreshToken, Callback callback) {

        try {

            JsonPrimitive jsonToken = new JsonPrimitive(token);
            JsonArray userTokens = new JsonArray();
            userTokens.add(jsonToken);

            JsonObject properties = new JsonObject();
            properties.addProperty("SandboxId", "RETAIL");
            properties.add("UserTokens", userTokens);

            JsonObject request = new JsonObject();
            request.add("Properties", properties);
            request.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
            request.addProperty("TokenType", "JWT");

            JsonObject response = HttpUtils.postJson("https://xsts.auth.xboxlive.com/xsts/authorize", request);

            if(response == null) {
                complete(callback, null, "Xbox Live rejected the sign-in.");
                return;
            }

            if (response.has("XErr")) {
                String error = response.get("XErr").getAsString();
                switch (error) {
                    case "2148916233":
                        complete(callback, null, "This account doesn't have an Xbox profile.");
                        break;
                    case "2148916235":
                        complete(callback, null, "Xbox Live isn't available in your country.");
                        break;
                    case "2148916238":
                        complete(callback, null, "This account is under 18 and must be added to a Microsoft family first.");
                        break;
                    default:
                        complete(callback, null, "Xbox Live refused the sign-in (" + error + ").");
                        break;
                }
                return;
            }

            if(!response.has("Token") || !response.has("DisplayClaims")) {
                complete(callback, null, "Xbox Live rejected the sign-in.");
                return;
            }

            getMinecraftToken(response.getAsJsonObject("DisplayClaims").get("xui").getAsJsonArray().get(0).getAsJsonObject().get("uhs").getAsString(), response.get("Token").getAsString(), refreshToken, callback);

        } catch (Throwable t) {
            logFailure("Failed to authorize the session with XSTS", t);
            complete(callback, null, "Microsoft sign-in failed. Check your connection.");
        }
    }

    private void getMinecraftToken(String uhs, String token, String refreshToken, Callback callback) {

        try {

            JsonObject request = new JsonObject();
            request.addProperty("identityToken", String.format("XBL3.0 x=%s;%s", uhs, token));

            JsonObject response = HttpUtils.postJson("https://api.minecraftservices.com/authentication/login_with_xbox", request);

            if(response == null || !response.has("access_token")) {
                complete(callback, null, "Minecraft services rejected the sign-in.");
                return;
            }

            checkMinecraftOwnership(response.get("access_token").getAsString(), refreshToken, callback);

        } catch (Throwable t) {
            logFailure("Failed to sign in to Minecraft services", t);
            complete(callback, null, "Microsoft sign-in failed. Check your connection.");
        }
    }

    private void checkMinecraftOwnership(String token, String refreshToken, Callback callback) {

        try {

            Map<String, String> headers = new HashMap<String, String>();
            boolean ownsMinecraft = false;

            headers.put("Authorization", "Bearer " + token);

            JsonObject request = HttpUtils.readJson("https://api.minecraftservices.com/entitlements/mcstore", headers);

            if(request != null && request.has("items") && request.get("items").isJsonArray()) {

                JsonArray items = request.getAsJsonArray("items");

                for (int i = 0; i < items.size(); i++) {
                    String itemName = items.get(i).getAsJsonObject().get("name").getAsString();
                    if (itemName.equals("product_minecraft") || itemName.equals("game_minecraft")) {
                        ownsMinecraft = true;
                        break;
                    }
                }
            }

            if (!ownsMinecraft) {
                complete(callback, null, "This account doesn't own Minecraft.");
            } else {
                getMinecraftProfile(token, refreshToken, callback);
            }

        } catch (Throwable t) {
            logFailure("Failed to check Minecraft ownership", t);
            complete(callback, null, "Microsoft sign-in failed. Check your connection.");
        }
    }

    private void getMinecraftProfile(String token, String refreshToken, Callback callback) {

        try {

            Mix instance = Mix.getInstance();
            AccountManager accountManager = instance.getAccountManager();
            FileManager fileManager = instance.getFileManager();
            File headDir = new File(fileManager.getCacheDir(), "head");

            Map<String, String> headers = new HashMap<String, String>();
            headers.put("Authorization", "Bearer " + token);

            JsonObject request = HttpUtils.readJson("https://api.minecraftservices.com/minecraft/profile", headers);

            if(request == null || !request.has("name") || !request.has("id")) {
                complete(callback, null, "This account has no Minecraft profile.");
                return;
            }

            final String name = request.get("name").getAsString();
            final String uuid = request.get("id").getAsString();
            final Account account = new Account(name, uuid, refreshToken, AccountType.MICROSOFT);

            if(!headDir.exists()) {
                fileManager.createDir(headDir);
            }

            skinDownloader.downloadFace(headDir, name, UUIDTypeAdapter.fromString(uuid));

            runOnClientThread(() -> {
                ((IMixinMinecraft) mc).setSession(new Session(name, uuid, token, "mojang"));

                Account previous = accountManager.getAccountByName(account.getName());
                if(previous == null) {
                    accountManager.getAccounts().add(account);
                } else {
                    accountManager.getAccounts().set(accountManager.getAccounts().indexOf(previous), account);
                }

                accountManager.setCurrentAccount(account);
                accountManager.save();

                check();
            });

            complete(callback, account, null);

        } catch (Throwable t) {
            logFailure("Failed to read the Minecraft profile", t);
            complete(callback, null, "Microsoft sign-in failed. Check your connection.");
        }
    }

    /**
     * Delivers the result on the Minecraft thread. {@code null} callbacks (the
     * startup refresh and the browser flow) keep the old fire-and-forget path.
     */
    private void complete(final Callback callback, final Account account, final String error) {

        if(callback == null) {
            return;
        }

        runOnClientThread(() -> callback.onResult(account, error));
    }

    private void runOnClientThread(Runnable task) {
        Minecraft.getMinecraft().addScheduledTask(task);
    }

    private void logFailure(String message, Throwable throwable) {

        if(throwable instanceof Exception) {
            MixLogger.error(message, (Exception) throwable);
        } else if(throwable != null) {
            MixLogger.error(message + " (" + throwable + ")", new Exception(throwable));
        } else {
            MixLogger.error(message);
        }
    }

    private void check() {

        Mix instance = Mix.getInstance();
        MixAPI api = Mix.getInstance().getApi();
        CapeManager capeManager = instance.getCapeManager();
        BackgroundManager backgroundManager = instance.getProfileManager().getBackgroundManager();

        if(!api.isSpecialUser()) {

            if(capeManager.getCurrentCape().isPremium()) {
                capeManager.resetCurrentCape();
            }

            if(backgroundManager.getCurrentBackground() instanceof CustomBackground) {
                backgroundManager.setCurrentBackground(backgroundManager.getBackgroundById(0));
            }
        }
    }

    public SkinDownloader getSkinDownloader() {
		return skinDownloader;
	}
}
