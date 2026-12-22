package com.mentality.glowingmobs;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.WeakHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.render.*;
import net.minecraft.util.Identifier;

/** Only vanilla-contract model layers; custom geometry is never replaced with an invented proxy. */
final class LayerTexture {
    private static final WeakHashMap<RenderLayer,Optional<Identifier>> cache=new WeakHashMap<>();
    static Identifier of(RenderLayer layer) {
        if (layer.getDrawMode()!=VertexFormat.DrawMode.QUADS || layer.getAffectedOutline().isEmpty()) return null;
        if(cache.size()>=256) cache.clear();
        // Inspect the contracted outline layer (also works when the original is wrapped by a renderer).
        return cache.computeIfAbsent(layer, k -> TextureAccess.INSTANCE==null ? Optional.empty()
            : TextureAccess.INSTANCE.texture(k.getAffectedOutline().get())).orElse(null);
    }
    static Identifier outlineSkin(RenderLayer layer){
        if(!layer.isOutline() || layer.getDrawMode()!=VertexFormat.DrawMode.QUADS)return null;
        if(cache.size()>=256)cache.clear();
        return cache.computeIfAbsent(layer,k->TextureAccess.INSTANCE==null?Optional.empty():TextureAccess.INSTANCE.texture(k)).orElse(null);
    }
    private record TextureAccess(Class<?> multiPhase, Field phases, Field texture, Method textureId) {
        private static final TextureAccess INSTANCE = discover();

        /** 1.20.1 Yarn intermediary symbols, resolved at runtime so both named and production work. */
        private static TextureAccess discover() {
            String layer = "net.minecraft.class_1921$class_4687", parameters = "net.minecraft.class_1921$class_4688";
            String base = "net.minecraft.class_4668$class_5939";
            try {
                var m = FabricLoader.getInstance().getMappingResolver();
                var loader = RenderLayer.class.getClassLoader();
                var layerClass = Class.forName(m.mapClassName("intermediary", layer), false, loader);
                var parametersClass = Class.forName(m.mapClassName("intermediary", parameters), false, loader);
                var textureBase = Class.forName(m.mapClassName("intermediary", base), false, loader);
                var phases = layerClass.getDeclaredField(m.mapFieldName("intermediary",layer,"field_21403","L"+parameters.replace('.','/')+";"));
                var texture = parametersClass.getDeclaredField(m.mapFieldName("intermediary",parameters,"field_21406","L"+base.replace('.','/')+";"));
                var textureId = textureBase.getDeclaredMethod(m.mapMethodName("intermediary",base,"method_23564","()Ljava/util/Optional;"));
                return phases.trySetAccessible() && texture.trySetAccessible() && textureId.trySetAccessible()
                        ? new TextureAccess(layerClass,phases,texture,textureId) : null;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                // Custom/unknown layers without the vanilla contract remain untouched.
                return null;
            }
        }

        private Optional<Identifier> texture(RenderLayer layer) {
            if (!multiPhase.isInstance(layer)) return Optional.empty();
            try {
                Object result = textureId.invoke(texture.get(phases.get(layer)));
                if (result instanceof Optional<?> optional && optional.orElse(null) instanceof Identifier id) {
                    return Optional.of(id);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                // Missing optional texture is not a reason to interrupt rendering.
            }
            return Optional.empty();
        }
    }
}
