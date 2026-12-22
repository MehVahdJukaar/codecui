package net.mehvahdjukaar.codecui.mixins;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.serialization.MapCodec;
import net.mehvahdjukaar.codecui.internal.XmapTags;
import net.mehvahdjukaar.codecui.internal.TagCarrier;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

// CodecXmapMixin for MapCodec: vanilla often does something.fieldOf("x").xmap(ctor, getter).
@Mixin(MapCodec.class)
public abstract class MapCodecXmapMixin implements TagCarrier {
    @Unique
    private Object @Nullable [] codecui$tags;

    @Override
    public synchronized @Nullable Object codecui$getTag(int slot) {
        Object[] tags = this.codecui$tags;
        return tags == null ? null : tags[slot];
    }

    @Override
    public synchronized void codecui$setTag(int slot, Object value) {
        this.codecui$tags = TagCarrier.store(this.codecui$tags, slot, value);
    }

    @ModifyReturnValue(method = "xmap", at = @At("RETURN"))
    private MapCodec<?> codecui$tagXmap(MapCodec<?> wrapped) {
        codecui$inheritInner(wrapped);
        return wrapped;
    }

    @ModifyReturnValue(method = "flatXmap", at = @At("RETURN"))
    private MapCodec<?> codecui$tagFlatXmap(MapCodec<?> wrapped) {
        codecui$inheritInner(wrapped);
        return wrapped;
    }

    @ModifyReturnValue(method = "validate", at = @At("RETURN"))
    private MapCodec<?> codecui$tagValidate(MapCodec<?> wrapped) {
        codecui$inheritInner(wrapped);
        return wrapped;
    }

    @Unique
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void codecui$inheritInner(MapCodec<?> wrapped) {
        if (wrapped == null || wrapped == (Object) this) return;
        try {
            XmapTags.putMap(
                    wrapped, (MapCodec<?>) (Object) this);
        } catch (Throwable ignored) {
        }
    }
}
