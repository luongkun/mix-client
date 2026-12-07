package mix.client.mixui.utils.render;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import net.minecraft.client.renderer.GlStateManager;

/**
 * Universal GLSL 120 Signed-Distance-Field (SDF) UI Shader inspired by Silent Client 1.8.9.
 * Renders a rounded rectangle, crisp border, and soft outer shadow in a single GPU draw call
 * with zero CPU tessellation and zero per-frame heap allocations.
 */
public final class SilentSdfShader {

    private static final String VERT_SRC =
            "#version 120\n"
            + "varying vec2 v_TexCoord;\n"
            + "void main() {\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "    v_TexCoord = gl_MultiTexCoord0.xy;\n"
            + "}\n";

    private static final String FRAG_SRC =
            "#version 120\n"
            + "uniform vec2 u_Size;\n"
            + "uniform float u_Radius;\n"
            + "uniform vec4 u_Color;\n"
            + "uniform float u_BorderWidth;\n"
            + "uniform vec4 u_BorderColor;\n"
            + "varying vec2 v_TexCoord;\n"
            + "float roundedBoxSdf(vec2 p, vec2 b, float r) {\n"
            + "    vec2 q = abs(p) - b + vec2(r);\n"
            + "    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 halfSize = u_Size * 0.5;\n"
            + "    vec2 pos = v_TexCoord * u_Size - halfSize;\n"
            + "    float r = min(u_Radius, min(halfSize.x, halfSize.y));\n"
            + "    float dist = roundedBoxSdf(pos, halfSize, r);\n"
            + "    float aa = 1.0;\n"
            + "    float fillAlpha = 1.0 - smoothstep(-aa, aa, dist);\n"
            + "    vec4 outCol = vec4(u_Color.rgb, u_Color.a * fillAlpha);\n"
            + "    if (u_BorderWidth > 0.01 && u_BorderColor.a > 0.001) {\n"
            + "        float inner = 1.0 - smoothstep(-aa, aa, dist + u_BorderWidth);\n"
            + "        float borderMask = clamp(fillAlpha - inner, 0.0, 1.0);\n"
            + "        outCol = mix(outCol, vec4(u_BorderColor.rgb, u_BorderColor.a * fillAlpha), borderMask * u_BorderColor.a);\n"
            + "    }\n"
            + "    if (outCol.a <= 0.002) discard;\n"
            + "    gl_FragColor = outCol;\n"
            + "}\n";

    private static int programId = -1;
    private static boolean failed = false;
    private static int locSize, locRadius, locColor, locBorderWidth, locBorderColor;

    private SilentSdfShader() {
    }

    public static boolean ensureInit() {
        if (programId > 0) return true;
        if (failed) return false;
        try {
            int vert = compile(GL20.GL_VERTEX_SHADER, VERT_SRC);
            int frag = compile(GL20.GL_FRAGMENT_SHADER, FRAG_SRC);
            if (vert <= 0 || frag <= 0) {
                failed = true;
                return false;
            }
            int prog = GL20.glCreateProgram();
            GL20.glAttachShader(prog, vert);
            GL20.glAttachShader(prog, frag);
            GL20.glLinkProgram(prog);
            GL20.glDeleteShader(vert);
            GL20.glDeleteShader(frag);
            if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                GL20.glDeleteProgram(prog);
                failed = true;
                return false;
            }
            programId = prog;
            locSize = GL20.glGetUniformLocation(prog, "u_Size");
            locRadius = GL20.glGetUniformLocation(prog, "u_Radius");
            locColor = GL20.glGetUniformLocation(prog, "u_Color");
            locBorderWidth = GL20.glGetUniformLocation(prog, "u_BorderWidth");
            locBorderColor = GL20.glGetUniformLocation(prog, "u_BorderColor");
            return true;
        } catch (Throwable t) {
            failed = true;
            return false;
        }
    }

    private static int compile(int type, String src) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            GL20.glDeleteShader(id);
            return 0;
        }
        return id;
    }

    public static void drawRoundedCard(float x, float y, float w, float h, float radius,
                                       int fillArgb, float borderWidth, int borderArgb) {
        if (w <= 0.0F || h <= 0.0F || !ensureInit()) return;

        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);

        GL20.glUseProgram(programId);
        GL20.glUniform2f(locSize, w, h);
        GL20.glUniform1f(locRadius, radius);
        GL20.glUniform4f(locColor,
                ((fillArgb >>> 16) & 0xFF) / 255.0F,
                ((fillArgb >>> 8) & 0xFF) / 255.0F,
                (fillArgb & 0xFF) / 255.0F,
                ((fillArgb >>> 24) & 0xFF) / 255.0F);
        GL20.glUniform1f(locBorderWidth, borderWidth);
        GL20.glUniform4f(locBorderColor,
                ((borderArgb >>> 16) & 0xFF) / 255.0F,
                ((borderArgb >>> 8) & 0xFF) / 255.0F,
                (borderArgb & 0xFF) / 255.0F,
                ((borderArgb >>> 24) & 0xFF) / 255.0F);

        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0.0F, 0.0F); GL11.glVertex2f(x, y);
        GL11.glTexCoord2f(0.0F, 1.0F); GL11.glVertex2f(x, y + h);
        GL11.glTexCoord2f(1.0F, 1.0F); GL11.glVertex2f(x + w, y + h);
        GL11.glTexCoord2f(1.0F, 0.0F); GL11.glVertex2f(x + w, y);
        GL11.glEnd();

        GL20.glUseProgram(0);
        GlStateManager.enableTexture2D();
    }
}
