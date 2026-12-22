package net.mehvahdjukaar.codecui.internal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.*;

// Ordered (fieldName, fieldCodec) pairs per RecordCodecBuilder, written by the RCB construction mixins.
public final class RecordFieldTags {

    // Exactly one is non-null: elementCodec from of(getter, name, codec), mapCodec from of(getter, MapCodec).
    public record Entry(String name,
                        @Nullable Codec<?> elementCodec,
                        @Nullable MapCodec<?> mapCodec) {}

    private record Stored(String name,
                          @Nullable WeakReference<Codec<?>> elementCodec,
                          @Nullable WeakReference<MapCodec<?>> mapCodec) {

        static Stored of(Entry entry) {
            return new Stored(entry.name(), WeakTags.weakRef(entry.elementCodec()),
                    WeakTags.weakRef(entry.mapCodec()));
        }

        @Nullable Entry toEntry() {
            Codec<?> element = WeakTags.deref(elementCodec);
            MapCodec<?> map = WeakTags.deref(mapCodec);
            if (element == null && map == null) return null;
            return new Entry(name, element, map);
        }
    }

    private static final Map<RecordCodecBuilder<?, ?>, List<Stored>> TAGS = WeakTags.identityKeyed();

    public static void single(RecordCodecBuilder<?, ?> builder, String name, Codec<?> fieldCodec) {
        if (builder == null || fieldCodec == null) return;
        setBuilderTags(builder, List.of(new Entry(name, fieldCodec, null)));
    }

    // Field name comes from the MapCodec's keys(); without one the field just resolves Opaque.
    public static void singleMap(RecordCodecBuilder<?, ?> builder, MapCodec<?> mapCodec) {
        if (builder == null || mapCodec == null) return;
        String name = extractFirstKey(mapCodec);
        if (name == null) return;
        setBuilderTags(builder, List.of(new Entry(name, null, mapCodec)));
    }

    private static @Nullable String extractFirstKey(MapCodec<?> mapCodec) {
        try {
            return mapCodec.keys(JsonOps.INSTANCE)
                    .map(CodecReflection::jsonKeyString)
                    .findFirst()
                    .orElse(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // Instance.map hook: the Applicative ap5..ap16 defaults pipe the accumulated position through map.
    public static void copy(RecordCodecBuilder<?, ?> from, RecordCodecBuilder<?, ?> to) {
        if (from == null || to == null || from == to) return;
        List<Entry> v = builderTags(from);
        if (v != null && !v.isEmpty()) setBuilderTags(to, v);
    }

    public static void concat(RecordCodecBuilder<?, ?> result, RecordCodecBuilder<?, ?>... inputs) {
        if (result == null) return;
        ArrayList<Entry> merged = new ArrayList<>();
        for (RecordCodecBuilder<?, ?> in : inputs) {
            if (in == null) continue;
            List<Entry> sub = builderTags(in);
            if (sub != null) merged.addAll(sub);
        }
        if (!merged.isEmpty()) {
            setBuilderTags(result, List.copyOf(merged));
        }
    }

    // Entries re-keyed by the built MapCodec; the resolver rebuilds the Schema.Record fresh each lookup.
    private static final Map<MapCodec<?>, List<Stored>> BUILT_TAGS = WeakTags.identityKeyed();

    public static void transferBuilt(RecordCodecBuilder<?, ?> builder, MapCodec<?> result) {
        if (builder == null || result == null) return;
        List<Entry> entries = builderTags(builder);
        if (entries == null || entries.isEmpty()) return;
        TagCarrier carrier = TagCarrier.of(result);
        if (carrier != null) {
            carrier.codecui$setTag(TagCarrier.RECORD, entries);
        } else {
            BUILT_TAGS.put(result, toStored(entries));
        }
    }

    public static @Nullable List<Entry> getBuilt(MapCodec<?> result) {
        if (result == null) return null;
        TagCarrier carrier = TagCarrier.of(result);
        if (carrier != null) return castEntries(carrier.codecui$getTag(TagCarrier.RECORD));
        return fromStored(BUILT_TAGS.get(result));
    }

    private static @Nullable List<Entry> builderTags(RecordCodecBuilder<?, ?> builder) {
        TagCarrier carrier = TagCarrier.of(builder);
        if (carrier != null) return castEntries(carrier.codecui$getTag(TagCarrier.RECORD));
        return fromStored(TAGS.get(builder));
    }

    private static void setBuilderTags(RecordCodecBuilder<?, ?> builder, List<Entry> entries) {
        TagCarrier carrier = TagCarrier.of(builder);
        if (carrier != null) {
            carrier.codecui$setTag(TagCarrier.RECORD, entries);
        } else {
            TAGS.put(builder, toStored(entries));
        }
    }

    @SuppressWarnings("unchecked")
    private static @Nullable List<Entry> castEntries(@Nullable Object tag) {
        return tag instanceof List<?> list ? (List<Entry>) list : null;
    }

    private static List<Stored> toStored(List<Entry> entries) {
        List<Stored> stored = new ArrayList<>(entries.size());
        for (Entry entry : entries) stored.add(Stored.of(entry));
        return List.copyOf(stored);
    }

    private static @Nullable List<Entry> fromStored(@Nullable List<Stored> stored) {
        if (stored == null) return null;
        List<Entry> entries = new ArrayList<>(stored.size());
        for (Stored s : stored) {
            Entry entry = s.toEntry();
            if (entry == null) return null;
            entries.add(entry);
        }
        return List.copyOf(entries);
    }
}
