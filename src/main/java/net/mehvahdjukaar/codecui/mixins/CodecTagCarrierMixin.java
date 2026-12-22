package net.mehvahdjukaar.codecui.mixins;

import net.mehvahdjukaar.codecui.internal.TagCarrier;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = {
        "com.mojang.serialization.Codec$1",
        "com.mojang.serialization.Codec$2",
        "com.mojang.serialization.Codec$4"
})
public abstract class CodecTagCarrierMixin implements TagCarrier {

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
}
