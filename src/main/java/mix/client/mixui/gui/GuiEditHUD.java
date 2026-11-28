package mix.client.mixui.gui;

import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import mix.client.mixui.Mix;
import mix.client.mixui.management.color.palette.ColorPalette;
import mix.client.mixui.management.color.palette.ColorType;
import mix.client.mixui.management.event.impl.EventRender2D;
import mix.client.mixui.management.event.impl.EventRenderNotification;
import mix.client.mixui.management.mods.HUDMod;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.utils.MathUtils;
import mix.client.mixui.utils.animation.normal.Animation;
import mix.client.mixui.utils.animation.normal.Direction;
import mix.client.mixui.utils.animation.normal.easing.EaseBackIn;
import mix.client.mixui.utils.mouse.MouseUtils;
import mix.client.mixui.utils.render.BlurUtils;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;

public class GuiEditHUD extends GuiScreen {

	private Animation introAnimation;
	private boolean fromModMenu;
	private GuiScreen returnScreen;
	private boolean snapping, canSnap;
	private ArrayList<HUDMod> mods;
	
	public GuiEditHUD(boolean fromModMenu) {
		this(fromModMenu, null);
	}

	public GuiEditHUD(GuiScreen returnScreen) {
		this(false, returnScreen);
	}

	private GuiEditHUD(boolean fromModMenu, GuiScreen returnScreen) {
		this.fromModMenu = fromModMenu;
		this.returnScreen = returnScreen;
		this.mods = Mix.getInstance().getModManager().getHudMods();
		Collections.reverse(mods);
	}
	
	@Override
	public void initGui() {
		
		for(HUDMod m : mods) {
			m.setDragging(false);
			m.getAnimation().setValue(0.0F);
		}
		
		introAnimation = new EaseBackIn(320, 1.0F, 2.0F);
		introAnimation.setDirection(Direction.FORWARDS);
	}
	
	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		
		ScaledResolution sr = new ScaledResolution(mc);
		Mix instance = Mix.getInstance();
		NanoVGManager nvg = instance.getNanoVGManager();
		ColorPalette palette = instance.getColorManager().getPalette();

	    snapping = false;
	    
		if(introAnimation.isDone(Direction.BACKWARDS)) {
			mc.displayGuiScreen(null);
		}
		
		BlurUtils.drawBlurScreen((float) (Math.min(introAnimation.getValue(), 1) * 20) + 1F);
		
		nvg.setupAndDraw(() -> {
			
			int halfScreenWidth = sr.getScaledWidth() / 2;
			int halfScreenHeight = sr.getScaledHeight() / 2;
			
			nvg.drawRect(0, halfScreenHeight, sr.getScaledWidth(), 0.5F, palette.getBackgroundColor(ColorType.DARK));
			nvg.drawRect(halfScreenWidth, 0, 0.5F, sr.getScaledHeight(), palette.getBackgroundColor(ColorType.DARK));
			
			for(HUDMod m : mods) {
				
				if(m.isToggled() && !m.isHide()) {
					
					boolean isInside = MouseUtils.isInside(mouseX, mouseY, m.getX(), m.getY(), m.getWidth(), m.getHeight()) && mods.stream().filter(m2 -> m2.isToggled() && 
							MouseUtils.isInside(mouseX, mouseY, m2.getX(), m2.getY(), m2.getWidth(), m2.getHeight())).findFirst().get().equals(m);
					
					if(isInside) {
						
						int dWheel = Mouse.getDWheel();

						if (dWheel != 0) {
						    float scaleChange = 0.1F;
						    float newScale = m.getScale();

						    if (dWheel > 1) {
						        newScale += scaleChange;
						    }

						    if (dWheel < 1) {
						        newScale -= scaleChange;
						    }

						    float roundedScale = Math.round(newScale * 10.0F) / 10.0F;
						    
						    System.out.println(roundedScale);
						    m.setScale(roundedScale);
						}
					}
					
					m.getAnimation().setAnimation(isInside ? 1.0F : 0.0F, 14);
					
					if(m.isDragging()) {
						m.setX(mouseX + m.getDraggingX());
						m.setY(mouseY + m.getDraggingY());
					}
					
					int modX = m.getX();
					int modY = m.getY();
					int modWidth = m.getWidth();
					int modHeight = m.getHeight();
					
					int snapRange = 5;
					
					m.setX(Math.max(0, Math.min(modX, sr.getScaledWidth() - modWidth)));
					m.setY(Math.max(0, Math.min(modY, sr.getScaledHeight() - modHeight)));
					
					if(canSnap) {
				        if (MathUtils.isInRange(modX + (modWidth / 2), halfScreenWidth - snapRange, halfScreenWidth + snapRange)) {
				            m.setX(halfScreenWidth - (modWidth / 2));
				        }

				        if (MathUtils.isInRange(modY + (modHeight / 2), halfScreenHeight - snapRange, halfScreenHeight + snapRange)) {
				            m.setY(halfScreenHeight - (modHeight / 2));
				        }
					}
			        
					for(HUDMod m2 : instance.getModManager().getHudMods()) {
						
						if(m2.isToggled() && m.isDragging() && !m2.equals(m) && !snapping && canSnap) {
							
							int mod2X = m2.getX();
							int mod2Y = m2.getY();
							int mod2Width = m2.getWidth();
							int mod2Height = m2.getHeight();
							
			                if (MathUtils.isInRange(mod2X, modX - snapRange, modX + snapRange)) {
			                	nvg.drawRect(mod2X, 0, 0.5F, sr.getScaledHeight(), new Color(217, 60, 255));
			                    snapping = true;
			                    m.setX(mod2X);
			                }

			                if (MathUtils.isInRange(mod2Y, modY - snapRange, modY + snapRange)) {
			                	nvg.drawRect(0, mod2Y, sr.getScaledWidth(), 0.5F, new Color(217, 60, 255));
			                    snapping = true;
			                    m.setY(mod2Y);
			                }

			                if (MathUtils.isInRange(mod2X + mod2Width, modX - snapRange, modX + snapRange)) {
			                	nvg.drawRect(mod2X + mod2Width, 0, 0.5F, sr.getScaledHeight(), new Color(217, 60, 255));
			                    snapping = true;
			                    m.setX(mod2X + mod2Width);
			                }

			                if (MathUtils.isInRange(mod2Y + mod2Height, modY - snapRange, modY + snapRange)) {
			                	nvg.drawRect(0, mod2Y + mod2Height, sr.getScaledWidth(), 0.5F, new Color(217, 60, 255));
			                    snapping = true;
			                    m.setY(mod2Y + mod2Height);
			                }

			                if (MathUtils.isInRange(mod2X, modX + modWidth - snapRange, modX + modWidth + snapRange)) {
			                	nvg.drawRect(mod2X, 0, 0.5F, sr.getScaledHeight(), new Color(217, 60, 255));
			                    snapping = true;
			                    m.setX(mod2X - modWidth);
			                }

			                if (MathUtils.isInRange(mod2Y, modY + modHeight - snapRange, modY + modHeight + snapRange)) {
			                	nvg.drawRect(0, mod2Y, sr.getScaledWidth(), 0.5F, new Color(217, 60, 255));
			                    snapping = true;
			                    m.setY(mod2Y - modHeight);
			                }

			                if (MathUtils.isInRange(mod2X + mod2Width, modX + modWidth - snapRange, modX + modWidth + snapRange)) {
			                	nvg.drawRect(mod2X + mod2Width, 0, 0.5F, sr.getScaledHeight(), new Color(217, 60, 255));
			                    snapping = true;
			                    m.setX(mod2X + mod2Width - modWidth);
			                }
			                
			                if (MathUtils.isInRange(mod2Y + mod2Height, modY + modHeight - snapRange, modY + modHeight + snapRange)) {
			                    nvg.drawRect(0, mod2Y + mod2Height, sr.getScaledWidth(), 0.5F, new Color(217, 60, 255));
			                    snapping = true;
			                    m.setY(mod2Y + mod2Height - modHeight);
			                }
						}
					}
				}
				
				nvg.drawOutlineRoundedRect(m.getX() - 2, m.getY() - 2, m.getWidth() + 4, m.getHeight() + 4, 6.5F * m.getScale(), 2, palette.getBackgroundColor(ColorType.DARK, (int) (m.getAnimation().getValue() * 255)));
			}
		});
		
		new EventRender2D(partialTicks).call();
		new EventRenderNotification().call();
	}
	
	@Override
	public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
		
		for(HUDMod m : mods) {
			if(m.isToggled() && !m.isHide()) {
				
				boolean isInside = MouseUtils.isInside(mouseX, mouseY, m.getX(), m.getY(), m.getWidth(), m.getHeight()) && mods.stream().filter(m2 -> m2.isToggled() && 
						MouseUtils.isInside(mouseX, mouseY, m2.getX(), m2.getY(), m2.getWidth(), m2.getHeight())).findFirst().get().equals(m);
				
				if(mouseButton == 0) {
					canSnap = true;
				}
				
				if(mouseButton == 1) {
					canSnap = false;
				}
				
				if(mouseButton == 2 && isInside) {
					m.setScale(1.0F);
				}
				
				if(isInside) {
					m.setDragging(true);
					m.setDraggingX(m.getX() - mouseX);
					m.setDraggingY(m.getY() - mouseY);
				}
			}
		}
		
		super.drawScreen(mouseX, mouseY, mouseButton);
	}
	
	@Override
	public void mouseReleased(int mouseX, int mouseY, int mouseButton) {
		
		for(HUDMod m : mods) {
			m.setDragging(false);
			// 松手这一刻记下「贴不贴边、贴哪边、离边多少像素」。
			// 计分板这类 HUD 的宽高是每帧按内容现算的（换服务器后条目多少 / 字符串长短都不一样），
			// 而拖动时的夹紧只按「当时的宽度」算过一次；没有这个锚点，换服务器后宽度变大，
			// 右边缘就会被推出屏幕。captureAnchor 之后 setWidth/setHeight 会自己按锚点重算坐标。
			m.captureAnchor();
		}
		
		// GuiScreen.mouseClicked 在 1.8.9 里不抛 IOException；这里原先是 try/catch(IOException)，
		// 但那个 catch 分支永远不可达、javac 直接报「不抛该异常」。这个文件以前不在
		// sources.txt 里、从不参与编译，所以这处从未暴露过。
		try {
			super.mouseClicked(mouseX, mouseY, mouseButton);
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}
	
	@Override
	public void keyTyped(char typedChar, int keyCode) {
		if(keyCode == Keyboard.KEY_ESCAPE) {
			if(returnScreen != null) {
				Mix.getInstance().getProfileManager().save();
				mc.displayGuiScreen(returnScreen);
			}else if(fromModMenu) {
				mc.displayGuiScreen(Mix.getInstance().getApi().getModMenu());
			}else {
				introAnimation.setDirection(Direction.BACKWARDS);
			}
		}
	}
	
	@Override
	public boolean doesGuiPauseGame() {
		return false;
	}
}
