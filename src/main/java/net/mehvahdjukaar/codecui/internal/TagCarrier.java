package net.mehvahdjukaar.codecui.internal;

import org.jspecify.annotations.Nullable;

public interface TagCarrier {
    int SCHEMA = 0;
    int INNER = 1;
    int FIELD = 2;
    int RECORD = 3;

    @Nullable Object codecui$getTag(int slot);

    void codecui$setTag(int slot, Object value);

    static @Nullable TagCarrier of(@Nullable Object codec) {
        return codec instanceof TagCarrier carrier ? carrier : null;
    }

    static Object[] store(Object @Nullable [] tags, int slot, Object value) {
        Object[] out = tags == null ? new Object[4] : tags;
        out[slot] = value;
        return out;
    }
}
