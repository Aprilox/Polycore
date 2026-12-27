package com.polycore.locate;

import it.unimi.dsi.fastutil.longs.Long2BooleanFunction;
import it.unimi.dsi.fastutil.longs.Long2BooleanMap;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.LongPredicate;

/**
 * Thread-safe tables for vanilla's StructureCheck. A background search reads and fills them while the server thread
 * stores the structures of each chunk it loads: vanilla's plain tables get corrupted, up to an endless loop on the
 * server thread. Loading a chunk never waits for a search: the lock held while a structure is computed is for searches only.
 */
public final class StructureCheckTables {
    private StructureCheckTables() {}

    /** Structures known in each chunk, with their reference counts. */
    public static <S> Long2ObjectMap<Object2IntMap<S>> starts() {
        return new Starts<>();
    }

    /** Whether each structure can start in each chunk. */
    public static <S> Map<S, Long2BooleanMap> featureChecks() {
        return new FeatureChecks<>();
    }

    private static final class Starts<S> extends Long2ObjectOpenHashMap<Object2IntMap<S>> {
        @Override
        public synchronized Object2IntMap<S> get(long chunk) {
            return super.get(chunk);
        }

        @Override
        public synchronized Object2IntMap<S> put(long chunk, Object2IntMap<S> counts) {
            return super.put(chunk, counts);
        }

        /** Vanilla changes the counts in place: hand it a copy, another thread may be reading them. */
        @Override
        public synchronized Object2IntMap<S> compute(long chunk,
                BiFunction<? super Long, ? super Object2IntMap<S>, ? extends Object2IntMap<S>> change) {
            return super.compute(chunk, (k, counts) -> change.apply(k, counts == null ? null : new Object2IntOpenHashMap<>(counts)));
        }
    }

    private static final class FeatureChecks<S> extends ConcurrentHashMap<S, Long2BooleanMap> {
        /** Only searches take it: the climate sampler they share has caches made for one thread (26.3+). */
        private final Object searching = new Object();

        @Override
        public Long2BooleanMap computeIfAbsent(S structure, Function<? super S, ? extends Long2BooleanMap> plainMap) {
            return super.computeIfAbsent(structure, s -> new Checks(searching));
        }
    }

    private static final class Checks extends Long2BooleanOpenHashMap {
        private final Object searching;

        Checks(Object searching) {
            this.searching = searching;
        }

        @Override
        public boolean computeIfAbsent(long chunk, LongPredicate canStart) {
            synchronized (this) {
                if (containsKey(chunk)) return get(chunk);
            }
            boolean result;
            synchronized (searching) {
                result = canStart.test(chunk);
            }
            synchronized (this) {
                put(chunk, result);
            }
            return result;
        }

        @Override
        public boolean computeIfAbsent(long chunk, Long2BooleanFunction canStart) {
            return computeIfAbsent(chunk, (LongPredicate) canStart);
        }

        @Override
        public synchronized boolean remove(long chunk) {
            return super.remove(chunk);
        }
    }
}
