package dev.swiftboot.game.menu;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Remembers what is bound and enabled, for a frame in the middle of other work with the graphics card. */
final class DrawingState {
    private static final int TEXTURE_UNITS = 12;
    private static final int[] SWITCHES = {GL11.GL_BLEND, GL11.GL_DEPTH_TEST, GL11.GL_CULL_FACE, GL11.GL_SCISSOR_TEST};

    private final int drawTarget = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
    private final int readTarget = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
    private final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    private final int vertexArray = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
    private final int vertexBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
    private final int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    private final int[] viewport = new int[4];
    private final int[] scissor = new int[4];
    private final float[] clearColor = new float[4];
    private final ByteBuffer colorMask = BufferUtils.createByteBuffer(4);
    private final int[] textures = new int[TEXTURE_UNITS];
    private final boolean[] enabled = new boolean[SWITCHES.length];
    private final int[] blend = {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
        GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)};
    private final int depthFunction = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
    private final boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

    private final ShaderInstance shader = RenderSystem.getShader();
    private final int[] shaderTextures = new int[TEXTURE_UNITS];
    private final float[] shaderColor = RenderSystem.getShaderColor().clone();
    private final Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
    private final VertexSorting sorting = RenderSystem.getVertexSorting();
    // resizing the window replaces it
    private final int mainTarget = Minecraft.getInstance().getMainRenderTarget().frameBufferId;

    DrawingState() {
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissor);
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);
        GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, colorMask);
        for (int i = 0; i < SWITCHES.length; i++) {
            enabled[i] = GL11.glIsEnabled(SWITCHES[i]);
        }
        for (int i = 0; i < TEXTURE_UNITS; i++) {
            shaderTextures[i] = RenderSystem.getShaderTexture(i);
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
            textures[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        }
        GL13.glActiveTexture(activeTexture);
    }

    void restore() {
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(shaderColor[0], shaderColor[1], shaderColor[2], shaderColor[3]);
        RenderSystem.setProjectionMatrix(projection, sorting);
        for (int i = 0; i < TEXTURE_UNITS; i++) {
            RenderSystem.setShaderTexture(i, shaderTextures[i]);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            GlStateManager._bindTexture(textures[i]);
        }
        GlStateManager._activeTexture(activeTexture);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, currentTarget(drawTarget));
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, currentTarget(readTarget));
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        GlStateManager._scissorBox(scissor[0], scissor[1], scissor[2], scissor[3]);
        GlStateManager._clearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
        GlStateManager._colorMask(colorMask.get(0) != 0, colorMask.get(1) != 0, colorMask.get(2) != 0, colorMask.get(3) != 0);
        // otherwise the game thinks its own vertex array is still bound
        BufferUploader.invalidate();
        GlStateManager._glBindVertexArray(vertexArray);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBuffer);
        GlStateManager._glUseProgram(program);
        GlStateManager._blendFuncSeparate(blend[0], blend[1], blend[2], blend[3]);
        GlStateManager._depthFunc(depthFunction);
        GlStateManager._depthMask(depthMask);
        set(enabled[0], GlStateManager::_enableBlend, GlStateManager::_disableBlend);
        set(enabled[1], GlStateManager::_enableDepthTest, GlStateManager::_disableDepthTest);
        set(enabled[2], GlStateManager::_enableCull, GlStateManager::_disableCull);
        set(enabled[3], GlStateManager::_enableScissorTest, GlStateManager::_disableScissorTest);
    }

    private int currentTarget(int target) {
        return target == mainTarget ? Minecraft.getInstance().getMainRenderTarget().frameBufferId : target;
    }

    private static void set(boolean enabled, Runnable enable, Runnable disable) {
        (enabled ? enable : disable).run();
    }
}
