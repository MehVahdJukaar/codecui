package net.mehvahdjukaar.codecui;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import net.mehvahdjukaar.codecui.internal.McCompat;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;

public sealed interface Schema<A> {

    record Bool() implements Schema<Boolean> {}

    record IntRange(int min, int max) implements Schema<Integer> {}

    /** hexString: the on-disk form is a "#RRGGBB" string instead of a packed integer. */
    record Color(boolean hasAlpha, boolean hexString) implements Schema<Integer> {
        public Color(boolean hasAlpha) {
            this(hasAlpha, false);
        }
    }

    record LongRange(long min, long max) implements Schema<Long> {}

    record FloatRange(float min, float max) implements Schema<Float> {}

    record DoubleRange(double min, double max) implements Schema<Double> {}

    record Str(int minLen, int maxLen, @Nullable Pattern pattern) implements Schema<String> {}

    record ResourceId(@Nullable ResourceKey<? extends Registry<?>> registry) implements Schema<Identifier> {}

    /**
     * One tag of registry, picked from SchemaCodecs.availableTagIds (plain text when null or no tags loaded).
     * hashed selects the on-disk form: "#ns:path" (TagKey.hashedCodec) or bare "ns:path" (TagKey.codec); the game codec rejects the wrong one.
     */
    record TagId(@Nullable ResourceKey<? extends Registry<?>> registry, boolean hashed) implements Schema<Identifier> {
        public TagId(@Nullable ResourceKey<? extends Registry<?>> registry) {
            this(registry, true);
        }
    }

    record Enum<A>(List<A> options, Function<A, String> label) implements Schema<A> {}

    record Record<A>(Class<A> type, List<Field<A, ?>> fields) implements Schema<A> {}

    /**
     * inline marks a field whose MapCodec spans the parent's own keys instead of nesting under name (a dispatch, pair or map via RecordCodecBuilder.of(getter, MapCodec)).
     * Backends must merge it flat into the parent and hand it the whole parent object on load.
     */
    record Field<A, F>(String name, Schema<F> schema, boolean optional, @Nullable F defaultValue,
                       boolean inline) {
        public Field(String name, Schema<F> schema, boolean optional, @Nullable F defaultValue) {
            this(name, schema, optional, defaultValue, false);
        }
    }

    record ListOf<E>(Schema<E> element, int min, int max) implements Schema<List<E>> {}

    record MapOf<K, V>(Schema<K> key, Schema<V> value) implements Schema<Map<K, V>> {}

    /**
     * Codec.dispatchedMap: valueForKey maps the JSON key to that entry's value schema, lazily (the key space can be every block) and never null (Opaque when unresolvable).
     * Backends re-resolve a row when its key changes.
     */
    record DispatchedMapOf<K, V>(Schema<K> key,
                                 Function<String, Schema<?>> valueForKey) implements Schema<Map<K, V>> {}

    /**
     * Flat N-way choice between alternative shapes (either/withAlternative chains).
     * Build via anyOf, which splices nested AnyOfs flat and auto-labels unlabeled options.
     */
    record AnyOf<A>(List<Option> options) implements Schema<A> {
        public record Option(@Nullable String label, Schema<?> schema) {}
    }

    record PairOf<F, S>(Schema<F> first, Schema<S> second) implements Schema<Pair<F, S>> {}

    /**
     * typeField selects one of variants.
     * The variant body sits flat next to the type field when valueField is null (plain KeyDispatchCodec), else nested under valueField and omitted when empty (ExtraCodecs.dispatchOptionalValue, e.g. advancement criteria).
     */
    record OneOf<A>(String typeField, Map<String, Schema<? extends A>> variants,
                    @Nullable String valueField) implements Schema<A> {
        public OneOf(String typeField, Map<String, Schema<? extends A>> variants) {
            this(typeField, variants, null);
        }
    }

    /**
     * Back-reference to a schema still being resolved (self-recursive codecs). Bound by the resolver before the editor sees it.
     * Backends must materialize the target lazily or a cyclic schema recurses forever.
     */
    final class Ref<A> implements Schema<A> {
        private volatile @Nullable Schema<?> target;

        public @Nullable Schema<?> target() {
            return target;
        }

        /** First bind wins; self-binding is ignored. Resolver use only. */
        public void bind(Schema<?> resolved) {
            if (this.target == null && resolved != this) {
                this.target = resolved;
            }
        }
    }

    record Opaque<A>(Codec<A> codec, @Nullable A example) implements Schema<A> {}

    /** A backend-specific widget; widgetDef is opaque here and backends dispatch on its runtime type. */
    record Custom<A>(Object widgetDef) implements Schema<A> {}

    static IntRange intRange(int min, int max) { return new IntRange(min, max); }

    static LongRange longRange(long min, long max) { return new LongRange(min, max); }

    static FloatRange floatRange(float min, float max) { return new FloatRange(min, max); }

    static DoubleRange doubleRange(double min, double max) { return new DoubleRange(min, max); }

    static Str str() { return new Str(0, Integer.MAX_VALUE, null); }

    static TagId tagId(ResourceKey<? extends Registry<?>> registry) { return new TagId(registry); }

    static Bool bool() { return new Bool(); }

    static Color colorRgb()  { return new Color(false); }

    static Color colorArgb() { return new Color(true); }

    /** Unlabeled option; anyOf gives it a kind-name label. */
    static AnyOf.Option option(Schema<?> schema) {
        return new AnyOf.Option(null, schema);
    }

    static AnyOf.Option option(String label, Schema<?> schema) {
        return new AnyOf.Option(label, schema);
    }

    static <A> Schema<A> anyOf(AnyOf.Option... options) {
        return anyOf(Arrays.asList(options));
    }

    /**
     * Splices nested AnyOf options flat, collapses a single option to its own schema, and labels unlabeled options by what they hold ("item", "fluid tag") or else by kind ("object", "id"), numbered only when a label repeats.
     */
    @SuppressWarnings("unchecked")
    static <A> Schema<A> anyOf(List<AnyOf.Option> options) {
        ArrayList<AnyOf.Option> flat = new ArrayList<>(options.size());
        for (AnyOf.Option o : options) {
            if (o.schema() instanceof AnyOf<?>(List<AnyOf.Option> nestedOptions)) {
                //nested auto labels get redone below, or the numbering restarts per level
                for (AnyOf.Option n : nestedOptions) {
                    flat.add(isAutoLabel(n) ? new AnyOf.Option(null, n.schema()) : n);
                }
            } else flat.add(o);
        }
        if (flat.size() == 1) return (Schema<A>) flat.getFirst().schema();
        // "item | item tag | item list | <type switch>": the switch holds custom items, whatever its variants say.
        // the label then counts as picked, so it survives being spliced into a bigger choice
        String siblings = sharedSiblingName(flat);
        if (siblings != null) {
            for (int i = 0; i < flat.size(); i++) {
                AnyOf.Option o = flat.get(i);
                if (o.label() == null && unwrap(o.schema()) instanceof OneOf<?>) {
                    flat.set(i, new AnyOf.Option("typed " + siblings, o.schema()));
                }
            }
        }
        Map<String, Integer> totals = new HashMap<>();
        for (AnyOf.Option o : flat) {
            if (o.label() == null) totals.merge(autoLabel(o.schema()), 1, Integer::sum);
        }
        Map<String, Integer> seen = new HashMap<>();
        for (int i = 0; i < flat.size(); i++) {
            AnyOf.Option o = flat.get(i);
            if (o.label() != null) continue;
            String label = autoLabel(o.schema());
            int ordinal = seen.merge(label, 1, Integer::sum);
            boolean isUnique = totals.get(label) == 1;
            flat.set(i, new AnyOf.Option(isUnique ? label : label + " #" + ordinal, o.schema()));
        }
        return new AnyOf<>(List.copyOf(flat));
    }

    private static @Nullable String sharedSiblingName(List<AnyOf.Option> options) {
        String shared = null;
        boolean hasSwitch = false;
        for (AnyOf.Option o : options) {
            if (unwrap(o.schema()) instanceof OneOf<?>) {
                hasSwitch = true;
                continue;
            }
            String name = contentName(o.schema(), 0);
            if (name == null) return null;
            name = baseName(name);
            if (shared != null && !shared.equals(name)) return null;
            shared = name;
        }
        return hasSwitch ? shared : null;
    }

    private static Schema<?> unwrap(Schema<?> schema) {
        for (int i = 0; i < 4 && schema instanceof Ref<?> ref && ref.target() != null; i++) schema = ref.target();
        return schema;
    }

    private static boolean isAutoLabel(AnyOf.Option o) {
        String label = o.label();
        if (label == null) return true;
        String auto = autoLabel(o.schema());
        return label.equals(auto) || (label.startsWith(auto + " #") && label.substring(auto.length() + 2).chars().allMatch(Character::isDigit));
    }

    private static String autoLabel(Schema<?> schema) {
        String name = contentName(schema, 0);
        return name != null ? name : kindName(schema);
    }

    // what an option holds, read off registry ids: "item", "fluid tag". Null when nothing says
    private static @Nullable String contentName(Schema<?> schema, int depth) {
        if (depth > 3) return null;
        return switch (schema) {
            case ResourceId(var registry) when registry != null -> registryName(registry);
            case TagId(var registry, var hashed) when registry != null -> registryName(registry) + " tag";
            case Ref<?> ref when ref.target() != null -> contentName(ref.target(), depth + 1);
            // an either(item registry, any id) reads as its first, specific option
            case AnyOf<?> any -> {
                for (AnyOf.Option o : any.options()) {
                    String name = contentName(o.schema(), depth + 1);
                    if (name != null) yield name;
                }
                yield null;
            }
            case ListOf<?> list -> {
                String name = contentName(list.element(), depth + 1);
                yield name == null ? null : name + " list";
            }
            case Record<?> rec -> recordContentName(rec, depth);
            case OneOf<?> one -> typedContentName(one, depth);
            default -> null;
        };
    }

    // the name most variants agree on: fluid ingredient types mostly hold fluids, so "typed fluid"
    private static @Nullable String typedContentName(OneOf<?> one, int depth) {
        Map<String, Integer> votes = new TreeMap<>();
        for (Schema<?> variant : one.variants().values()) {
            String name = contentName(variant, depth + 1);
            if (name != null) votes.merge(baseName(name), 1, Integer::sum);
        }
        String best = null;
        int most = 0;
        for (var e : votes.entrySet()) {
            if (e.getValue() > most) {
                best = e.getKey();
                most = e.getValue();
            }
        }
        return best == null ? null : "typed " + best;
    }

    private static String baseName(String name) {
        if (name.startsWith("typed ")) name = name.substring(6);
        if (name.endsWith(" list")) name = name.substring(0, name.length() - 5);
        if (name.endsWith(" tag")) name = name.substring(0, name.length() - 4);
        return name;
    }

    // {"id": "minecraft:water", "amount": 250} is a fluid, {"item": {...}} an item, {"fluid_tag": ..., "amount": 1} a fluid tag
    private static @Nullable String recordContentName(Record<?> rec, int depth) {
        String only = null;
        int named = 0;
        for (Field<?, ?> f : rec.fields()) {
            switch (f.name()) {
                case "id", "item", "fluid", "block", "entity", "type" -> {
                    String name = contentName(f.schema(), depth + 1);
                    if (name != null) return name;
                }
                default -> {}
            }
            if (f.optional()) continue;
            String name = contentName(f.schema(), depth + 1);
            if (name != null) {
                named++;
                only = name;
            }
        }
        return named == 1 ? only : null;
    }

    private static String registryName(ResourceKey<? extends Registry<?>> registry) {
        return McCompat.keyId(registry).getPath().replace('_', ' ').replace('/', ' ');
    }

    /** Short human word for a schema's kind, used for anyOf auto-labels. */
    static String kindName(Schema<?> schema) {
        return switch (schema) {
            case Bool ignored -> "boolean";
            case IntRange ignored -> "integer";
            case LongRange ignored -> "integer";
            case FloatRange ignored -> "number";
            case DoubleRange ignored -> "number";
            case Color ignored -> "color";
            case Str ignored -> "text";
            case ResourceId ignored -> "id";
            case TagId ignored -> "tag";
            case Enum<?> ignored -> "choice";
            case Record<?> ignored -> "object";
            case ListOf<?> ignored -> "list";
            case MapOf<?, ?> ignored -> "map";
            case DispatchedMapOf<?, ?> ignored -> "map";
            case PairOf<?, ?> ignored -> "pair";
            case OneOf<?> ignored -> "typed object";
            case AnyOf<?> ignored -> "alternatives";
            case Ref<?> ref -> {
                Schema<?> target = ref.target();
                yield (target == null || target instanceof Ref<?>) ? "recursive" : kindName(target);
            }
            case Opaque<?> ignored -> "raw";
            case Custom<?> ignored -> "custom";
        };
    }
}
