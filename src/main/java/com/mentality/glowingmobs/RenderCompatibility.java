package com.mentality.glowingmobs;

import com.mojang.blaze3d.systems.RenderSystem;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gl.Framebuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

/** Optional public Iris API and a scoped repair for native outline viewport scaling. */
public final class RenderCompatibility {
    enum ShaderState { OFF, ACTIVE, UNKNOWN }
    private static final class IrisSupport {
        private static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("iris");
        private static final IrisAccess ACCESS = INSTALLED ? IrisAccess.discover() : null;
    }
    private static boolean outlinePhase;
    private RenderCompatibility() {}

    public static void setOutlinePhase(boolean active) {
        outlinePhase = active;
    }

    public static boolean inOutlinePhase() {
        return outlinePhase && MarkerOverlay.mayCorrectOutlineViewport();
    }

    static ShaderState shaderState() {
        if (!IrisSupport.INSTALLED) return ShaderState.OFF;
        IrisAccess iris = IrisSupport.ACCESS;
        if (iris == null) return ShaderState.UNKNOWN;
        try {
            return Boolean.TRUE.equals(iris.inUse().invoke(iris.instance())) ? ShaderState.ACTIVE : ShaderState.OFF;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // Fail to the framebuffer-independent marker if Iris is present but its API is different.
            return ShaderState.UNKNOWN;
        }
    }

    private record IrisAccess(Object instance, Method inUse) {
        private static IrisAccess discover() {
            try {
                for (String name : new String[]{"net.irisshaders.iris.api.v0.IrisApi", "net.coderbot.iris.api.v0.IrisApi"}) {
                    try {
                        Class<?> api = Class.forName(name, false, RenderCompatibility.class.getClassLoader());
                        Object instance = api.getMethod("getInstance").invoke(null);
                        return new IrisAccess(instance, api.getMethod("isShaderPackInUse"));
                    } catch (ClassNotFoundException ignored) {
                        // Older Iris 1.20.1 uses the previous API package.
                    }
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
                // No compile dependency, no loading or changing shader settings.
            }
            return null;
        }
    }

    static boolean useMarker(Settings.DisplayMode mode, ShaderState shaders) {
        return mode == Settings.DisplayMode.MARKER || (mode == Settings.DisplayMode.AUTO && shaders == ShaderState.UNKNOWN);
    }

    static boolean needsOutlineViewport(int x, int y, int width, int height, int targetWidth, int targetHeight) {
        if (x != 0 || y != 0 || width <= 0 || height <= 0 || targetWidth <= width || targetHeight <= height) return false;
        // Uniform downscaling, allowing up to 3px rounding. Preserve custom/letterboxed viewports.
        return Math.abs((long) width * targetHeight - (long) height * targetWidth) <= 3L * Math.max(targetWidth, targetHeight);
    }

    /** Enclose just outline buffer drawing; neither the world nor a shader-owned FBO is resized. */
    public static void drawNativeOutline(Framebuffer target, Runnable draw) {
        if (target == null || target.fbo <= 0 || !MarkerOverlay.mayCorrectOutlineViewport()
                || GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) != target.fbo) {
            draw.run();
            return;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var viewport = stack.mallocInt(4);
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
            int x = viewport.get(0), y = viewport.get(1), width = viewport.get(2), height = viewport.get(3);
            if (!needsOutlineViewport(x, y, width, height, target.viewportWidth, target.viewportHeight)) {
                draw.run();
                return;
            }
            RenderSystem.viewport(0, 0, target.viewportWidth, target.viewportHeight);
            try {
                draw.run();
            } finally {
                RenderSystem.viewport(x, y, width, height);
            }
        }
    }

    /** Use pixels of the actual vanilla destination only, not a foreign shader or window target. */
    public static boolean matchesReducedMainTarget(Framebuffer source, Framebuffer main, int outputWidth, int outputHeight) {
        return source != null && main != null && source != main && main.fbo > 0 && MarkerOverlay.mayCorrectOutlineViewport()
                && needsOutlineViewport(0, 0, main.viewportWidth, main.viewportHeight, outputWidth, outputHeight)
                && GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) == main.fbo;
    }

}
