package mix.client.mixui.injection.mixin.mixins.lwjgl;

import java.lang.reflect.Method;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "org.lwjgl.opengl.LinuxKeyboard")
public class MixinLinuxKeyboard {

	@Shadow
	@Final
	private int numlock_mask, modeswitch_mask, caps_lock_mask, shift_lock_mask;

	@Overwrite(remap = false)
	private int getKeycode(long eventp, int eventState) {
		
		boolean shift = (eventState & (1 | shift_lock_mask)) != 0;
		int group = (eventState & modeswitch_mask) != 0 ? 1 : 0;
		long keysym;
		
		if((eventState & numlock_mask) != 0 && isKeypadKeysym(keysym = getKeySym(eventp, group, 1))) {
			if(shift)
				keysym = getKeySym(eventp, group, 0);
		}
		else {
			keysym = getKeySym(eventp, group, 0);
			if(shift ^ ((eventState & caps_lock_mask) != 0))
				keysym = toUpper(keysym);
		}
		
		return mapKeySymToLWJGLKeyCode(keysym);
	}

	/* LinuxKeycodes is package-private, so the mapping goes through one cached
	   reflective handle instead of a Mixin invoker interface: with Mixin
	   0.7.11 that interface gets loaded as a plain class before its target is
	   conformed and the game dies on the first keyboard event. */
	private static Method mapKeySymMethod;

	private static int mapKeySymToLWJGLKeyCode(long keysym) {
		try {
			if (mapKeySymMethod == null) {
				mapKeySymMethod = Class.forName("org.lwjgl.opengl.LinuxKeycodes")
						.getMethod("mapKeySymToLWJGLKeyCode", long.class);
				mapKeySymMethod.setAccessible(true);
			}
			return (Integer) mapKeySymMethod.invoke(null, keysym);
		} catch (Exception e) {
			throw new RuntimeException("Failed to map keysym " + keysym, e);
		}
	}

	@Shadow
	private static boolean isKeypadKeysym(long keysym) {
		throw new UnsupportedOperationException();
	}

	@Shadow
	private static long getKeySym(long eventp, int group, int index) {
		throw new UnsupportedOperationException();
	}

	@Shadow
	private static native long toUpper(long keysym);

}