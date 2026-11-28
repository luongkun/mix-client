package mix.client.mixui.management.nanovg.font;

import java.nio.ByteBuffer;

import net.minecraft.util.ResourceLocation;

public class Font {

	private String name;
	private ResourceLocation resourceLocation;
	private boolean loaded;
	private ByteBuffer buffer;
	/* the NanoVG font handle returned by nvgCreateFontMem; 0 until loaded */
	private int handle;
	
	public Font(String name, ResourceLocation resourceLocation) {
		this.name = name;
		this.resourceLocation = resourceLocation;
		this.loaded = false;
		this.buffer = null;
	}

	public boolean isLoaded() {
		return loaded;
	}

	public void setLoaded(boolean loaded) {
		this.loaded = loaded;
	}

	public ByteBuffer getBuffer() {
		return buffer;
	}

	public void setBuffer(ByteBuffer buffer) {
		this.buffer = buffer;
	}

	public ResourceLocation getResourceLocation() {
		return resourceLocation;
	}

	public String getName() {
		return name;
	}

	public int getHandle() {
		return handle;
	}

	public void setHandle(int handle) {
		this.handle = handle;
	}
}
