package net.mehvahdjukaar.codecui.internal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.mehvahdjukaar.codecui.Schema;

import java.util.Map;

// Schemas attached to codecs at construction. Best-effort: a missing tag falls back to the resolver tiers.
// The fallback maps hold the Schema value strongly, so a Schema that embeds its own key codec pins the entry forever: fine for static bootstrap codecs, not for codecs built per instance.
public final class SchemaTags {
    private static final Map<Codec<?>, Schema<?>> CODEC_SCHEMAS = WeakTags.identityKeyed();
    private static final Map<MapCodec<?>, Schema<?>> MAP_CODEC_SCHEMAS = WeakTags.identityKeyed();

    public static <A> void tag(Codec<A> codec, Schema<A> schema) {
        if (codec == null || schema == null) return;
        TagCarrier carrier = TagCarrier.of(codec);
        if (carrier != null) {
            carrier.codecui$setTag(TagCarrier.SCHEMA, schema);
            return;
        }
        CODEC_SCHEMAS.put(codec, schema);
    }

    public static <A> void tag(MapCodec<A> codec, Schema<A> schema) {
        if (codec == null || schema == null) return;
        TagCarrier carrier = TagCarrier.of(codec);
        if (carrier != null) {
            carrier.codecui$setTag(TagCarrier.SCHEMA, schema);
            return;
        }
        MAP_CODEC_SCHEMAS.put(codec, schema);
    }

    @SuppressWarnings("unchecked")
    public static <A> Schema<A> lookup(Codec<A> codec) {
        if (codec == null) return null;
        TagCarrier carrier = TagCarrier.of(codec);
        if (carrier != null) return (Schema<A>) carrier.codecui$getTag(TagCarrier.SCHEMA);
        return (Schema<A>) CODEC_SCHEMAS.get(codec);
    }

    @SuppressWarnings("unchecked")
    public static <A> Schema<A> lookupMap(MapCodec<A> codec) {
        if (codec == null) return null;
        TagCarrier carrier = TagCarrier.of(codec);
        if (carrier != null) return (Schema<A>) carrier.codecui$getTag(TagCarrier.SCHEMA);
        return (Schema<A>) MAP_CODEC_SCHEMAS.get(codec);
    }
}
