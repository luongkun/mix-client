package mix.client.mixui.management.wardrobe.models;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL11;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;

/**
 * Standard Blockbench / Minecraft item JSON model loader & OpenGL Display-List renderer for 1.8.9.
 * Compiles static multi-element geometry into per-texture OpenGL Display Lists ({@code glCallList})
 * on first draw so subsequent frames render entire 3D hats/masks/pets in a single GPU call.
 */
public final class BlockbenchJsonModel {

    private static final Map<String, BlockbenchJsonModel> CACHE = new HashMap<String, BlockbenchJsonModel>();
    private static final float INV16 = 1.0F / 16.0F;

    private final Map<String, ResourceLocation> textures = new HashMap<String, ResourceLocation>();
    private final List<Element> elements = new ArrayList<Element>();
    private final Map<Long, List<CompiledGroup>> compiledVariants = new HashMap<Long, List<CompiledGroup>>();

    // display.head transform (defaults match Minecraft ModelTransform)
    private float headTx = 0.0F, headTy = 0.0F, headTz = 0.0F;
    private float headRx = 0.0F, headRy = 0.0F, headRz = 0.0F;
    private float headSx = 1.0F, headSy = 1.0F, headSz = 1.0F;

    private BlockbenchJsonModel() {
    }

    public static BlockbenchJsonModel get(String modelName) {
        if (modelName == null) {
            return null;
        }
        if (CACHE.containsKey(modelName)) {
            return CACHE.get(modelName);
        }
        BlockbenchJsonModel loaded = load(modelName);
        CACHE.put(modelName, loaded);
        return loaded;
    }

    /**
     * Releases all compiled OpenGL Display Lists (e.g., on resource reload or shutdown).
     */
    public static void clearCompiledLists() {
        for (BlockbenchJsonModel model : CACHE.values()) {
            if (model == null) {
                continue;
            }
            for (List<CompiledGroup> groups : model.compiledVariants.values()) {
                for (CompiledGroup g : groups) {
                    if (g.listId > 0) {
                        GLAllocation.deleteDisplayLists(g.listId);
                    }
                }
            }
            model.compiledVariants.clear();
        }
    }

    private static BlockbenchJsonModel load(String modelName) {
        ResourceLocation loc = new ResourceLocation("mixclient/cosmetics/wardrobe/models/" + modelName + ".json");
        try {
            InputStream is = Minecraft.getMinecraft().getResourceManager().getResource(loc).getInputStream();
            try (InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                JsonObject root = new JsonParser().parse(reader).getAsJsonObject();
                return parse(root);
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static BlockbenchJsonModel parse(JsonObject root) {
        BlockbenchJsonModel model = new BlockbenchJsonModel();

        if (root.has("textures") && root.get("textures").isJsonObject()) {
            JsonObject texObj = root.getAsJsonObject("textures");
            for (Map.Entry<String, JsonElement> e : texObj.entrySet()) {
                if (e.getValue().isJsonPrimitive()) {
                    String val = e.getValue().getAsString();
                    if (val.startsWith("#")) {
                        continue;
                    }
                    int slash = val.lastIndexOf('/');
                    String base = slash >= 0 ? val.substring(slash + 1) : val;
                    int colon = base.indexOf(':');
                    if (colon >= 0) {
                        base = base.substring(colon + 1);
                    }
                    model.textures.put(e.getKey(),
                            new ResourceLocation("mixclient/cosmetics/wardrobe/textures/" + base + ".png"));
                }
            }
        }

        if (root.has("display") && root.get("display").isJsonObject()) {
            JsonObject display = root.getAsJsonObject("display");
            if (display.has("head") && display.get("head").isJsonObject()) {
                JsonObject head = display.getAsJsonObject("head");
                if (head.has("translation") && head.get("translation").isJsonArray()) {
                    JsonArray a = head.getAsJsonArray("translation");
                    if (a.size() >= 3) {
                        model.headTx = a.get(0).getAsFloat();
                        model.headTy = a.get(1).getAsFloat();
                        model.headTz = a.get(2).getAsFloat();
                    }
                }
                if (head.has("rotation") && head.get("rotation").isJsonArray()) {
                    JsonArray a = head.getAsJsonArray("rotation");
                    if (a.size() >= 3) {
                        model.headRx = a.get(0).getAsFloat();
                        model.headRy = a.get(1).getAsFloat();
                        model.headRz = a.get(2).getAsFloat();
                    }
                }
                if (head.has("scale") && head.get("scale").isJsonArray()) {
                    JsonArray a = head.getAsJsonArray("scale");
                    if (a.size() >= 3) {
                        model.headSx = a.get(0).getAsFloat();
                        model.headSy = a.get(1).getAsFloat();
                        model.headSz = a.get(2).getAsFloat();
                    }
                }
            }
        }

        if (root.has("elements") && root.get("elements").isJsonArray()) {
            for (JsonElement je : root.getAsJsonArray("elements")) {
                if (!je.isJsonObject()) {
                    continue;
                }
                JsonObject eo = je.getAsJsonObject();
                Element el = new Element();
                JsonArray from = eo.getAsJsonArray("from");
                JsonArray to = eo.getAsJsonArray("to");
                if (from == null || to == null || from.size() < 3 || to.size() < 3) {
                    continue;
                }
                el.x1 = from.get(0).getAsFloat() * INV16;
                el.y1 = from.get(1).getAsFloat() * INV16;
                el.z1 = from.get(2).getAsFloat() * INV16;
                el.x2 = to.get(0).getAsFloat() * INV16;
                el.y2 = to.get(1).getAsFloat() * INV16;
                el.z2 = to.get(2).getAsFloat() * INV16;

                if (eo.has("rotation") && eo.get("rotation").isJsonObject()) {
                    JsonObject ro = eo.getAsJsonObject("rotation");
                    el.rotAngle = ro.has("angle") ? ro.get("angle").getAsFloat() : 0.0F;
                    el.rotAxis = ro.has("axis") ? ro.get("axis").getAsString() : "y";
                    if (ro.has("origin") && ro.get("origin").isJsonArray()) {
                        JsonArray orig = ro.getAsJsonArray("origin");
                        if (orig.size() >= 3) {
                            el.ox = orig.get(0).getAsFloat() * INV16;
                            el.oy = orig.get(1).getAsFloat() * INV16;
                            el.oz = orig.get(2).getAsFloat() * INV16;
                        }
                    }
                }

                if (eo.has("faces") && eo.get("faces").isJsonObject()) {
                    JsonObject faces = eo.getAsJsonObject("faces");
                    parseFace(model, el, faces, "north", Dir.NORTH);
                    parseFace(model, el, faces, "south", Dir.SOUTH);
                    parseFace(model, el, faces, "east", Dir.EAST);
                    parseFace(model, el, faces, "west", Dir.WEST);
                    parseFace(model, el, faces, "up", Dir.UP);
                    parseFace(model, el, faces, "down", Dir.DOWN);
                }

                if (!el.faces.isEmpty()) {
                    model.elements.add(el);
                }
            }
        }
        return model;
    }

    private static void parseFace(BlockbenchJsonModel model, Element el, JsonObject faces, String key, Dir dir) {
        if (!faces.has(key) || !faces.get(key).isJsonObject()) {
            return;
        }
        JsonObject fo = faces.getAsJsonObject(key);
        Face face = new Face();
        face.dir = dir;

        String texKey = fo.has("texture") ? fo.get("texture").getAsString() : "#0";
        if (texKey.startsWith("#")) {
            texKey = texKey.substring(1);
        }
        face.texture = model.textures.get(texKey);
        if (face.texture == null && !model.textures.isEmpty()) {
            face.texture = model.textures.values().iterator().next();
        }

        if (fo.has("uv") && fo.get("uv").isJsonArray()) {
            JsonArray uv = fo.getAsJsonArray("uv");
            if (uv.size() >= 4) {
                face.u1 = uv.get(0).getAsFloat() * INV16;
                face.v1 = uv.get(1).getAsFloat() * INV16;
                face.u2 = uv.get(2).getAsFloat() * INV16;
                face.v2 = uv.get(3).getAsFloat() * INV16;
            }
        } else {
            switch (dir) {
                case NORTH:
                case SOUTH:
                    face.u1 = el.x1;
                    face.v1 = 1.0F - el.y2;
                    face.u2 = el.x2;
                    face.v2 = 1.0F - el.y1;
                    break;
                case EAST:
                case WEST:
                    face.u1 = el.z1;
                    face.v1 = 1.0F - el.y2;
                    face.u2 = el.z2;
                    face.v2 = 1.0F - el.y1;
                    break;
                case UP:
                case DOWN:
                default:
                    face.u1 = el.x1;
                    face.v1 = el.z1;
                    face.u2 = el.x2;
                    face.v2 = el.z2;
                    break;
            }
        }

        face.uvRotation = fo.has("rotation") ? fo.get("rotation").getAsInt() : 0;
        face.tintIndex = fo.has("tintindex") ? fo.get("tintindex").getAsInt() : -1;
        el.faces.add(face);
    }

    /**
     * Renders this Blockbench model attached to {@code ModelPlayer.bipedHead} space
     * using vanilla Minecraft 1.8.9 {@code LayerCustomHead} + {@code display.head} transform
     * and pre-compiled OpenGL Display Lists.
     */
    public void renderOnHead(int tintRgb, boolean tintAll, float extraYOffset) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null || elements.isEmpty()) {
            return;
        }

        List<CompiledGroup> groups = getOrCompile(tintRgb, tintAll);
        if (groups == null || groups.isEmpty()) {
            return;
        }

        GlStateManager.pushMatrix();
        GlStateManager.enableTexture2D();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.disableCull();
        GL11.glDisable(GL11.GL_CULL_FACE);
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.05F);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        // Exact vanilla LayerCustomHead transform from bipedHead local space (+Y down, -Z forward)
        final float headScale = 0.625F;
        GlStateManager.translate(0.0F, -0.25F, 0.0F);
        GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
        GlStateManager.scale(headScale, -headScale, -headScale);

        // Apply display.head transform (in item-space where +Y is UP, -Z is NORTH/front)
        GlStateManager.translate(headTx * INV16, (headTy * INV16) + extraYOffset, headTz * INV16);
        if (headRx != 0.0F) {
            GlStateManager.rotate(headRx, 1.0F, 0.0F, 0.0F);
        }
        if (headRy != 0.0F) {
            GlStateManager.rotate(headRy, 0.0F, 1.0F, 0.0F);
        }
        if (headRz != 0.0F) {
            GlStateManager.rotate(headRz, 0.0F, 0.0F, 1.0F);
        }
        GlStateManager.scale(headSx, headSy, headSz);

        // Center [0..1] Blockbench space to [-0.5..+0.5]
        GlStateManager.translate(-0.5F, -0.5F, -0.5F);

        for (int i = 0; i < groups.size(); i++) {
            CompiledGroup g = groups.get(i);
            mc.getTextureManager().bindTexture(g.texture);
            GL11.glCallList(g.listId);
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableCull();
        GL11.glEnable(GL11.GL_CULL_FACE);
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    /**
     * Renders this Blockbench model centered around origin (Blockbench [8,8,8] -> [0,0,0], +Y UP)
     * without head transforms. Used for Wings and 3D held weapons like Asura Wings / Asura Sword.
     */
    public void renderRaw(int tintRgb, boolean tintAll) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null || elements.isEmpty()) {
            return;
        }
        List<CompiledGroup> groups = getOrCompile(tintRgb, tintAll);
        if (groups == null || groups.isEmpty()) {
            return;
        }

        GlStateManager.pushMatrix();
        GlStateManager.enableTexture2D();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.disableCull();
        GL11.glDisable(GL11.GL_CULL_FACE);
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.05F);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        GlStateManager.translate(-0.5F, -0.5F, -0.5F);

        for (int i = 0; i < groups.size(); i++) {
            CompiledGroup g = groups.get(i);
            mc.getTextureManager().bindTexture(g.texture);
            GL11.glCallList(g.listId);
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableCull();
        GL11.glEnable(GL11.GL_CULL_FACE);
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    private List<CompiledGroup> getOrCompile(int tintRgb, boolean tintAll) {
        long key = (((long) tintRgb) << 1) | (tintAll ? 1L : 0L);
        List<CompiledGroup> cached = compiledVariants.get(key);
        if (cached != null) {
            return cached;
        }

        // Group faces by ResourceLocation so each texture group compiles into 1 Display List
        Map<ResourceLocation, List<ElementFace>> byTex = new LinkedHashMap<ResourceLocation, List<ElementFace>>();
        for (int i = 0; i < elements.size(); i++) {
            Element el = elements.get(i);
            for (int f = 0; f < el.faces.size(); f++) {
                Face face = el.faces.get(f);
                if (face.texture == null) {
                    continue;
                }
                List<ElementFace> bucket = byTex.get(face.texture);
                if (bucket == null) {
                    bucket = new ArrayList<ElementFace>();
                    byTex.put(face.texture, bucket);
                }
                bucket.add(new ElementFace(el, face));
            }
        }

        float tr = 1.0F, tg = 1.0F, tb = 1.0F;
        boolean hasTint = tintRgb >= 0;
        if (hasTint) {
            tr = ((tintRgb >> 16) & 0xFF) / 255.0F;
            tg = ((tintRgb >> 8) & 0xFF) / 255.0F;
            tb = (tintRgb & 0xFF) / 255.0F;
        }

        List<CompiledGroup> out = new ArrayList<CompiledGroup>(byTex.size());
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();

        for (Map.Entry<ResourceLocation, List<ElementFace>> entry : byTex.entrySet()) {
            int listId = GLAllocation.generateDisplayLists(1);
            GL11.glNewList(listId, GL11.GL_COMPILE);
            List<ElementFace> bucket = entry.getValue();

            // Batch all non-rotated quads in a single Tessellator draw, and rotated elements in their own local transform
            boolean batchOpen = false;
            for (int i = 0; i < bucket.size(); i++) {
                ElementFace ef = bucket.get(i);
                Element el = ef.el;
                Face face = ef.face;
                float shade = face.dir.shade;
                boolean applyTint = hasTint && (tintAll || face.tintIndex >= 0);
                float cr = (applyTint ? tr : 1.0F) * shade;
                float cg = (applyTint ? tg : 1.0F) * shade;
                float cb = (applyTint ? tb : 1.0F) * shade;

                boolean rotated = Math.abs(el.rotAngle) > 0.001F;
                if (rotated) {
                    if (batchOpen) {
                        tess.draw();
                        batchOpen = false;
                    }
                    GL11.glPushMatrix();
                    GL11.glTranslatef(el.ox, el.oy, el.oz);
                    if ("x".equalsIgnoreCase(el.rotAxis)) {
                        GL11.glRotatef(el.rotAngle, 1.0F, 0.0F, 0.0F);
                    } else if ("z".equalsIgnoreCase(el.rotAxis)) {
                        GL11.glRotatef(el.rotAngle, 0.0F, 0.0F, 1.0F);
                    } else {
                        GL11.glRotatef(el.rotAngle, 0.0F, 1.0F, 0.0F);
                    }
                    GL11.glTranslatef(-el.ox, -el.oy, -el.oz);
                    wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
                    appendFace(wr, el, face, cr, cg, cb);
                    tess.draw();
                    GL11.glPopMatrix();
                } else {
                    if (!batchOpen) {
                        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
                        batchOpen = true;
                    }
                    appendFace(wr, el, face, cr, cg, cb);
                }
            }
            if (batchOpen) {
                tess.draw();
            }
            GL11.glEndList();
            out.add(new CompiledGroup(entry.getKey(), listId));
        }

        compiledVariants.put(key, out);
        return out;
    }

    private static void appendFace(WorldRenderer wr, Element el, Face face, float r, float g, float b) {
        float[] u = new float[] { face.u1, face.u1, face.u2, face.u2 };
        float[] v = new float[] { face.v1, face.v2, face.v2, face.v1 };
        int rotSteps = ((face.uvRotation / 90) % 4 + 4) % 4;
        if (rotSteps != 0) {
            float[] ru = new float[4];
            float[] rv = new float[4];
            for (int i = 0; i < 4; i++) {
                int src = (i + rotSteps) & 3;
                ru[i] = u[src];
                rv[i] = v[src];
            }
            u = ru;
            v = rv;
        }

        float x1 = el.x1, y1 = el.y1, z1 = el.z1;
        float x2 = el.x2, y2 = el.y2, z2 = el.z2;

        switch (face.dir) {
            case NORTH:
                wr.pos(x2, y2, z1).tex(u[0], v[0]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x2, y1, z1).tex(u[1], v[1]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x1, y1, z1).tex(u[2], v[2]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x1, y2, z1).tex(u[3], v[3]).color(r, g, b, 1.0F).endVertex();
                break;
            case SOUTH:
                wr.pos(x1, y2, z2).tex(u[0], v[0]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x1, y1, z2).tex(u[1], v[1]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x2, y1, z2).tex(u[2], v[2]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x2, y2, z2).tex(u[3], v[3]).color(r, g, b, 1.0F).endVertex();
                break;
            case WEST:
                wr.pos(x1, y2, z1).tex(u[0], v[0]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x1, y1, z1).tex(u[1], v[1]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x1, y1, z2).tex(u[2], v[2]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x1, y2, z2).tex(u[3], v[3]).color(r, g, b, 1.0F).endVertex();
                break;
            case EAST:
                wr.pos(x2, y2, z2).tex(u[0], v[0]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x2, y1, z2).tex(u[1], v[1]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x2, y1, z1).tex(u[2], v[2]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x2, y2, z1).tex(u[3], v[3]).color(r, g, b, 1.0F).endVertex();
                break;
            case UP:
                wr.pos(x1, y2, z1).tex(u[0], v[0]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x1, y2, z2).tex(u[1], v[1]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x2, y2, z2).tex(u[2], v[2]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x2, y2, z1).tex(u[3], v[3]).color(r, g, b, 1.0F).endVertex();
                break;
            case DOWN:
                wr.pos(x1, y1, z2).tex(u[0], v[0]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x1, y1, z1).tex(u[1], v[1]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x2, y1, z1).tex(u[2], v[2]).color(r, g, b, 1.0F).endVertex();
                wr.pos(x2, y1, z2).tex(u[3], v[3]).color(r, g, b, 1.0F).endVertex();
                break;
        }
    }

    private enum Dir {
        UP(1.0F),
        DOWN(0.68F),
        NORTH(0.92F),
        SOUTH(0.92F),
        EAST(0.80F),
        WEST(0.80F);

        final float shade;

        Dir(float shade) {
            this.shade = shade;
        }
    }

    private static final class Element {
        float x1, y1, z1, x2, y2, z2;
        float ox, oy, oz;
        float rotAngle;
        String rotAxis = "y";
        final List<Face> faces = new ArrayList<Face>();
    }

    private static final class Face {
        Dir dir;
        ResourceLocation texture;
        float u1, v1, u2, v2;
        int uvRotation;
        int tintIndex = -1;
    }

    private static final class ElementFace {
        final Element el;
        final Face face;

        ElementFace(Element el, Face face) {
            this.el = el;
            this.face = face;
        }
    }

    private static final class CompiledGroup {
        final ResourceLocation texture;
        final int listId;

        CompiledGroup(ResourceLocation texture, int listId) {
            this.texture = texture;
            this.listId = listId;
        }
    }
}
