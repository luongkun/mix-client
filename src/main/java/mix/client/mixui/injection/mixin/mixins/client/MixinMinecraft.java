package mix.client.mixui.injection.mixin.mixins.client;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.GuiSplashScreen;
import mix.client.mixui.injection.interfaces.IMixinEntityLivingBase;
import mix.client.mixui.injection.interfaces.IMixinMinecraft;
import mix.client.mixui.management.event.impl.EventClickMouse;
import mix.client.mixui.management.event.impl.EventKey;
import mix.client.mixui.management.event.impl.EventPreRenderTick;
import mix.client.mixui.management.event.impl.EventRenderTick;
import mix.client.mixui.management.event.impl.EventScrollMouse;
import mix.client.mixui.management.event.impl.EventTick;
import mix.client.mixui.management.event.impl.EventToggleFullscreen;
import mix.client.mixui.management.event.impl.EventUpdateDisplay;
import mix.client.mixui.management.event.impl.EventUpdateFramebufferSize;
import mix.client.mixui.management.mods.impl.FPSLimiterMod;
import mix.client.mixui.management.mods.impl.FPSSpooferMod;
import mix.client.mixui.management.mods.impl.HitDelayFixMod;
import mix.client.mixui.management.mods.impl.OldAnimationsMod;
import mix.client.mixui.management.mods.impl.ViaVersionMod;
import mix.client.mixui.viaversion.fixes.AttackOrder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenWorking;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.DefaultResourcePack;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.stream.IStream;
import net.minecraft.entity.Entity;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Session;
import net.minecraft.util.Timer;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft implements IMixinMinecraft {

	@Shadow
    private Timer timer = new Timer(20.0F);
	
    @Shadow
    public int displayWidth;
    
    @Shadow
    public int displayHeight;
    
    @Shadow
    private Session session;
    
    @Shadow
    public PlayerControllerMP playerController;
    
    @Shadow
    public MovingObjectPosition objectMouseOver;
    
    @Shadow
    public EffectRenderer effectRenderer;
    
    @Shadow
    public EntityPlayerSP thePlayer;
    
    @Shadow
    private int leftClickCounter;
    
    @Shadow
    public WorldClient theWorld;
    
    @Shadow
    public GameSettings gameSettings;
    
    @Shadow
    public GuiScreen currentScreen;
    
    @Shadow 
    private boolean fullscreen;
    
    @Shadow
    private boolean inGameHasFocus;
    
    @Shadow
    @Final
    private DefaultResourcePack mcDefaultResourcePack;
    
    @Shadow(aliases = "aw")
    public abstract void clickMouse();
    
    @Shadow
    public abstract void rightClickMouse();
    
	@Shadow
    public abstract void displayGuiScreen(GuiScreen guiScreenIn);
	
	@Shadow
	public abstract void updateDisplay();
	
	@Shadow 
	public EntityRenderer entityRenderer;
	
	@Shadow
    private static int debugFPS;
	
	@Shadow
	private Entity renderViewEntity;
	
    @Shadow 
    private boolean enableGLErrorChecking;
    
    @Inject(method = "startGame", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;ingameGUI:Lnet/minecraft/client/gui/GuiIngame;", shift = At.Shift.AFTER))
    public void preStartGame(CallbackInfo ci) {
    	Mix.getInstance().start();
    }
    
	@Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;next()Z"))
	public boolean nextMouse() {
		
		boolean next = Mouse.next();

		if(next) {
			
			EventClickMouse event = new EventClickMouse(Mouse.getEventButton());
			event.call();
			
			if(event.isCancelled()) {
				next = nextMouse();
			}
		}

		return next;
	}
	
    @Inject(method = "run", at = @At("HEAD"))
    public void preRun(CallbackInfo callbackInfo) {
    	
        if (displayWidth < 1100) {
        	displayWidth = 1100;
        }
            
        if (displayHeight < 630) {
        	displayHeight = 630;
        }
    }
    
    @Inject(method = "shutdownMinecraftApplet", at = @At("HEAD"))
    public void preShutdown(CallbackInfo ci) {
    	Mix.getInstance().stop();
    }
    
    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;dispatchKeypresses()V", shift = At.Shift.AFTER))
    private void onKey(CallbackInfo ci) {
        if (Keyboard.getEventKeyState() && Minecraft.getMinecraft().currentScreen == null) {
        	new EventKey(Keyboard.getEventKey() == 0 ? Keyboard.getEventCharacter() + 256 : Keyboard.getEventKey()).call();
        }
    }

	@Inject(method = "clickMouse", at = @At("HEAD"))
	public void fixHitDelay(CallbackInfo ci) {
		HitDelayFixMod mod = HitDelayFixMod.getInstance();
		if(mod != null && mod.isToggled()) {
			leftClickCounter = 0;
		}
		/* Vanilla raycasts once at the start of runTick, before this tick's
		   rotation and movement are applied, so the target a click uses can
		   lag the crosshair by up to a tick. Re-raycast at click time (one
		   broadphase per click) so the hit is tested against where the
		   player is aiming right now. getMouseOver stores the result into
		   objectMouseOver itself, exactly as the runTick call does.
	
		   Gated by the same Frame Input setting as the pump and OFF by
		   default: fresher aim registers borderline hits vanilla would
		   miss, and servers judging reach from their own tick positions
		   can flag those as reach violations. Opt in per profile. */
		if (mod != null && mod.getFrameInputSetting().isToggled()
				&& this.theWorld != null && this.thePlayer != null) {
			this.entityRenderer.getMouseOver(1.0F);
		}
	}

	/* FPS cap for FPSLimiterMod. Vanilla returns 30 only when no world is
	   loaded and a screen is open (main menu), otherwise the user's
	   framerateLimit slider (max 260). The mod's GUI cap replaces that 30;
	   its max cap lifts the in-game ceiling above the slider range.
	   Display.sync(getLimitFramerate()) in updateDisplay is the only
	   consumer, so this runs once per frame. */
	@Inject(method = "getLimitFramerate", at = @At("RETURN"), cancellable = true)
	public void mixLimitFramerate(CallbackInfoReturnable<Integer> cir) {
		FPSLimiterMod mod = FPSLimiterMod.getInstance();
		if (mod == null || !mod.isToggled()) {
			return;
		}
		if (this.theWorld == null && this.currentScreen != null) {
			if (mod.getLimitGuiFpsSetting().isToggled()) {
				cir.setReturnValue(mod.getGuiFpsSetting().getValueInt());
			}
		} else if (mod.getLimitMaxFpsSetting().isToggled()) {
			cir.setReturnValue(mod.getMaxFpsSetting().getValueInt());
		}
	}

	/* Frame-rate mouse input pump.
	
	   Vanilla only drains the LWJGL mouse queue inside runTick, which runs
	   at most 20 times a second; on frames where no tick is due the queue
	   (and any attack click in it) waits for the next tick boundary, up to
	   50ms. This runs after the tick loop of runGameLoop and before render:
	   on frames where a tick ran, vanilla already drained the queue and
	   this is a no-op; on tickless frames it processes button/wheel events
	   the same way the runTick mouse loop does and fires pending attack
	   presses immediately (clickMouse re-raycasts, see fixHitDelay).
	
	   Motion parity: MouseHelper.mouseXYChange assigns Mouse.getDX() of
	   the last event read, so draining the queue here instead of in the
	   next runTick leaves the exact same value for the next tick to read.
	
	   Left to vanilla untouched: any open screen, unfocused window,
	   spectator mode, and attack bound to a keyboard key (keycode >= 0),
	   whose events only exist in the runTick keyboard loop. */
	@Inject(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;updateCameraAndRender(FJ)V", shift = At.Shift.BEFORE))
	public void pumpMouseInput(CallbackInfo ci) {
		HitDelayFixMod mod = HitDelayFixMod.getInstance();
		if (mod == null || !mod.getFrameInputSetting().isToggled()) {
			return;
		}
		Minecraft mc = Minecraft.getMinecraft();
		if (mc == null || mc.currentScreen != null || mc.thePlayer == null || mc.theWorld == null
				|| !this.inGameHasFocus || mc.thePlayer.isSpectator()
				|| mc.gameSettings.keyBindAttack.getKeyCode() >= 0) {
			return;
		}

		while (Mouse.next()) {
			if (forgePostMouseEvent()) {
				continue;
			}
			int button = Mouse.getEventButton();
			EventClickMouse event = new EventClickMouse(button);
			event.call();
			if (event.isCancelled()) {
				continue;
			}
			/* Vanilla ignores queue entries older than 200ms for presses
			   and wheel (stale events after a lag spike or alt-tab). */
			boolean fresh = (System.nanoTime() - Mouse.getEventNanoseconds()) / 1000000L <= 200L;
			if (button >= 0) {
				KeyBinding.setKeyBindState(button - 100, Mouse.getEventButtonState());
				if (fresh && Mouse.getEventButtonState()) {
					KeyBinding.onTick(button - 100);
				}
			}
			if (fresh) {
				int wheel = Mouse.getEventDWheel();
				if (wheel != 0) {
					mc.thePlayer.inventory.changeCurrentItem(wheel);
				}
			}
		}

		if (mc.thePlayer.isUsingItem()) {
			/* Vanilla discards attack presses while using an item. */
			while (mc.gameSettings.keyBindAttack.isPressed()) {
			}
		} else {
			while (mc.gameSettings.keyBindAttack.isPressed()) {
				this.clickMouse();
			}
		}
	}

	/* ForgeHooksClient.postMouseEvent(), reached reflectively: this mixin
	   also applies on the plain/notch launch path where net.minecraftforge
	   does not exist, and a direct reference makes the Mixin preprocessor
	   fail the whole Minecraft transform with ClassNotFoundException.
	   Resolved once; absent Forge simply means "not cancelled". */
	private static java.lang.reflect.Method forgePostMouseEventMethod;
	private static boolean forgePostMouseEventTried;

	private static boolean forgePostMouseEvent() {
		if (!forgePostMouseEventTried) {
			forgePostMouseEventTried = true;
			try {
				Class<?> hooks = Class.forName("net.minecraftforge.client.ForgeHooksClient");
				forgePostMouseEventMethod = hooks.getMethod("postMouseEvent");
			} catch (Throwable ignored) {
			}
		}
		if (forgePostMouseEventMethod == null) {
			return false;
		}
		try {
			return (Boolean) forgePostMouseEventMethod.invoke(null);
		} catch (Throwable ignored) {
			return false;
		}
	}
	
	@Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/EffectRenderer;updateEffects()V"))
	public void fixEffectRenderer(EffectRenderer effectRenderer) {
		try {
			effectRenderer.updateEffects();
		}
		catch(Exception e) {}
	}
	
    @Inject(method = "startGame", at = @At("TAIL"))
    private void disableGlErrorChecking(CallbackInfo ci) {
        this.enableGLErrorChecking = false;
    }
    
	@Inject(method = "setIngameFocus", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/MouseHelper;grabMouseCursor()V"))
	public void fixKeyBinding(CallbackInfo callback) {
		for(KeyBinding keyBinding : gameSettings.keyBindings) {
			try {
				KeyBinding.setKeyBindState(keyBinding.getKeyCode(), keyBinding.getKeyCode() < 256 && Keyboard.isKeyDown(keyBinding.getKeyCode()));
			}
			catch (Exception e) {}
		}
	}
	
    @Inject(method = "runTick", at = @At("TAIL"))
    private void onTick(final CallbackInfo ci) {
    	new EventTick().call();
    }
    
    @Inject(method = "sendClickBlockToController", at = @At("HEAD"))
    public void preSendClickBlockToController(boolean leftClick, CallbackInfo ci) {
    	
    	OldAnimationsMod mod = OldAnimationsMod.getInstance();
    	
        if (mod.isToggled() && mod.getBlockHitSetting().isToggled() && mod.getPushingSetting().isToggled() && gameSettings.keyBindUseItem.isKeyDown()) {
            if (leftClickCounter <= 0 && leftClick && objectMouseOver != null && objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                if (!theWorld.isAirBlock(objectMouseOver.getBlockPos()) && thePlayer.isAllowEdit()) {
                	
                    if (mod.getPushingParticleSetting().isToggled()) {
                        effectRenderer.addBlockHitEffects(objectMouseOver.getBlockPos(), objectMouseOver.sideHit);
                    }
                    
                    if (!thePlayer.isSwingInProgress || thePlayer.swingProgressInt >= ((IMixinEntityLivingBase) thePlayer).getArmSwingAnimation() / 2 || thePlayer.swingProgressInt < 0) {
                        thePlayer.swingProgressInt = -1;
                        thePlayer.isSwingInProgress = true;
                    }
                }
            } else {
                playerController.resetBlockRemoving();
            }
        }
    }
    
    @Inject(method = "updateDisplay", at = @At("HEAD"))
    public void onUpdateDisplay(CallbackInfo ci) {
    	if(Mix.getInstance().getEventManager() != null) {
    		new EventUpdateDisplay().call();
    	}
    }
    
	@Redirect(method = "createDisplay", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;setTitle(Ljava/lang/String;)V"))
	public void overrideTitle(String title) {
		/* Tiêu đề cửa sổ: "Mix Client <phiên bản Minecraft>" — vd "Mix Client 1.8.9".
		   Vanilla truyền vào "Minecraft 1.8.9" nên bỏ tiền tố "Minecraft" đi. */
		String gameVersion = title == null ? "" : title.replaceFirst("(?i)^Minecraft\\s*", "").trim();

		Display.setTitle(gameVersion.isEmpty() ? "Mix Client" : "Mix Client " + gameVersion);
	}
	
    @Inject(method = "updateFramebufferSize", at = @At("HEAD"))
    private void onUpdateFramebufferSize(CallbackInfo ci) {
    	if(Mix.getInstance().getEventManager() != null) {
        	new EventUpdateFramebufferSize().call();
    	}
    }
    
	@Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getEventDWheel()I"))
	public int onScroll() {
		
		int dWheel = Mouse.getEventDWheel();
		
		EventScrollMouse event = new EventScrollMouse(dWheel);
		event.call();
		
		if(dWheel != 0) {
			if(event.isCancelled()) {
				dWheel = 0;
			}
		}

		return dWheel;
	}
	
	@Inject(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/achievement/GuiAchievement;updateAchievementWindow()V", shift = At.Shift.BEFORE))
	public void preRenderTick(CallbackInfo ci) {
		new EventPreRenderTick().call();
	}
	
	@Inject(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/achievement/GuiAchievement;updateAchievementWindow()V", shift = At.Shift.AFTER))
	public void postRenderTick(CallbackInfo ci) {
		new EventRenderTick().call();
	}
	
	/* The earlier FPS-limiter attempt used @Overwrite on getLimitFramerate
	   and isFramerateLimitBelowMax, which never bound under the notch
	   mapping; the mixLimitFramerate @Inject at RETURN above replaces it
	   and goes through the same refmap as every other injection here. */
	
    @Inject(method = "drawSplashScreen", at = @At("HEAD"), cancellable = true)
    public void overrideSplash(TextureManager textureManagerInstance, CallbackInfo ci) {
    	new GuiSplashScreen().draw();
    	ci.cancel();
    }
    
    @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At("HEAD"))
    private void clearLoadedMaps(WorldClient worldClientIn, String loadingMessage, CallbackInfo ci) {
        if (worldClientIn != this.theWorld) {
            this.entityRenderer.getMapItemRenderer().clearLoadedMaps();
        }
    }
    
    @Redirect(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At(value = "INVOKE", target = "Ljava/lang/System;gc()V"))
    private void optimizedWorldSwapping() {}
    
    @Redirect(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/stream/IStream;func_152935_j()V"))
    private void skipTwitchCode1(IStream instance) {}

    @Redirect(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/stream/IStream;func_152922_k()V"))
    private void skipTwitchCode2(IStream instance) {}
    
    @ModifyArg(method = "launchIntegratedServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;displayGuiScreen(Lnet/minecraft/client/gui/GuiScreen;)V", ordinal = 1))
    private GuiScreen displayWorkingScreen(GuiScreen original) {
        return new GuiScreenWorking();
    }
    
	@Inject(method = "toggleFullscreen", at = @At("HEAD"), cancellable = true)
	public void handleToggle(CallbackInfo ci) {
		
		EventToggleFullscreen event = new EventToggleFullscreen(!fullscreen);
		event.call();
		
		if(event.isCancelled()) {
			ci.cancel();
			gameSettings.fullScreen = fullscreen;
		}else if(!event.isApplyState()) {
			ci.cancel();
			gameSettings.fullScreen = (fullscreen = !fullscreen);
		}
	}
    
    @Redirect(method = "clickMouse", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;swingItem()V"))
    private void redirectSwing() {
    	if(ViaVersionMod.getInstance().isToggled() && ViaVersionMod.getInstance().isLoaded()) {
    		AttackOrder.sendConditionalSwing(objectMouseOver);
    	}else {
    		thePlayer.swingItem();
    	}
    }
    
    @Redirect(method = "clickMouse", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/PlayerControllerMP;attackEntity(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/entity/Entity;)V"))
    private void redirectAttack() {
    	if(ViaVersionMod.getInstance().isToggled() && ViaVersionMod.getInstance().isLoaded()) {
    		AttackOrder.sendFixedAttack(thePlayer, objectMouseOver.entityHit);
    	}else {
    		playerController.attackEntity(thePlayer, objectMouseOver.entityHit);
    	}
    }
    
	/* The getDebugFPS override that used to sit here is gone.

	   It replaced Minecraft#getDebugFPS so FPSSpooferMod could multiply the value
	   shown by the F3 debug screen. Forge's patched Minecraft does not expose the
	   method under the name the notch mapping lists, so the @Overwrite could not
	   bind and took this mixin -- the Mix UI's whole event source -- down with it.
	   The F3 counter now shows the real framerate and FPSSpooferMod is inert. */
	
    @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;loadEntityShader(Lnet/minecraft/entity/Entity;)V"))
    private void keepShadersOnPerspectiveChange(EntityRenderer entityRenderer, Entity entityIn) {}
    
	@Override
	public Timer getTimer() {
		return timer;
	}

	@Override
	public void setSession(Session session) {
		this.session = session;
	}

	@Override
	public void callClickMouse() {
		clickMouse();
	}
	
	@Override
	public void callRightClickMouse() {
		rightClickMouse();
	}
	
    @Override
    public DefaultResourcePack getMcDefaultResourcePack() {
    	return this.mcDefaultResourcePack;
    }
    
    @Override
    public Entity getRenderViewEntity() {
    	return renderViewEntity;
    }
    
	@Override
	@Accessor
	public abstract boolean isRunning();
	
	@Override
	@Invoker("resize")
	public abstract void resizeWindow(int width, int height);
	
	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/resources/SkinManager;<init>(Lnet/minecraft/client/renderer/texture/TextureManager;Ljava/io/File;Lcom/mojang/authlib/minecraft/MinecraftSessionService;)V"))
	public void splashSkinManager(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/chunk/storage/AnvilSaveConverter;<init>(Ljava/io/File;)V"))
	public void splashSaveLoader(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/audio/SoundHandler;<init>(Lnet/minecraft/client/resources/IResourceManager;Lnet/minecraft/client/settings/GameSettings;)V"))
	public void splashSoundHandler(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/audio/MusicTicker;<init>(Lnet/minecraft/client/Minecraft;)V"))
	public void splashMusicTicker(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/FontRenderer;<init>(Lnet/minecraft/client/settings/GameSettings;Lnet/minecraft/util/ResourceLocation;Lnet/minecraft/client/renderer/texture/TextureManager;Z)V"))
	public void splashFontRenderer(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/util/MouseHelper;<init>()V"))
	public void splashMouseHelper(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/texture/TextureMap;<init>(Ljava/lang/String;)V"))
	public void splashTextureMap(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/resources/model/ModelManager;<init>(Lnet/minecraft/client/renderer/texture/TextureMap;)V"))
	public void splashModelManager(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/RenderItem;<init>(Lnet/minecraft/client/renderer/texture/TextureManager;Lnet/minecraft/client/resources/model/ModelManager;)V"))
	public void splashRenderItem(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/RenderManager;<init>(Lnet/minecraft/client/renderer/texture/TextureManager;Lnet/minecraft/client/renderer/entity/RenderItem;)V"))
	public void splashRenderManager(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ItemRenderer;<init>(Lnet/minecraft/client/Minecraft;)V"))
	public void splashItemRenderer(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/EntityRenderer;<init>(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/resources/IResourceManager;)V"))
	public void splashEntityRenderer(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/BlockRendererDispatcher;<init>(Lnet/minecraft/client/renderer/BlockModelShapes;Lnet/minecraft/client/settings/GameSettings;)V"))
	public void splashBlockRenderDispatcher(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/RenderGlobal;<init>(Lnet/minecraft/client/Minecraft;)V"))
	public void splashRenderGlobal(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/achievement/GuiAchievement;<init>(Lnet/minecraft/client/Minecraft;)V"))
	public void splashGuiAchivement(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/particle/EffectRenderer;<init>(Lnet/minecraft/world/World;Lnet/minecraft/client/renderer/texture/TextureManager;)V"))
	public void splashEffectRenderer(CallbackInfo callback) {
		updateDisplay();
	}

	@Inject(method = "startGame", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiIngame;<init>(Lnet/minecraft/client/Minecraft;)V"))
	public void splashGuiIngame(CallbackInfo callback) {
		updateDisplay();
	}
}
