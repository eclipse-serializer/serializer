package test.eclipse.serializer.serializer;

/*-
 * #%L
 * Eclipse Serializer Integration Tests
 * %%
 * Copyright (C) 2023 - 2026 MicroStream Software
 * %%
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 * 
 * SPDX-License-Identifier: EPL-2.0
 * #L%
 */

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.Stack;
import java.util.TreeSet;
import java.util.Vector;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;
import java.util.stream.Stream;

import org.eclipse.serializer.ObjectCopier;
import org.eclipse.serializer.Serializer;
import org.eclipse.serializer.SerializerFoundation;
import org.eclipse.serializer.TypedSerializer;
import org.eclipse.serializer.collections.BulkList;
import org.eclipse.serializer.collections.EqBulkList;
import org.eclipse.serializer.collections.EqHashEnum;
import org.eclipse.serializer.collections.EqHashTable;
import org.eclipse.serializer.collections.HashEnum;
import org.eclipse.serializer.collections.HashTable;
import org.eclipse.serializer.collections.LimitList;
import org.eclipse.serializer.equality.Equalator;
import org.eclipse.serializer.persistence.binary.exceptions.BinaryPersistenceException;
import org.eclipse.serializer.persistence.binary.exceptions.BinaryPersistenceExceptionInvalidList;
import org.eclipse.serializer.persistence.binary.exceptions.BinaryPersistenceExceptionInvalidListElements;
import org.eclipse.serializer.persistence.binary.jdk8.types.BinaryHandlersJDK8;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Loading sizes collections from their actual element count, not from the persisted capacity, load factor or
 * hash density, and rejects invalid list headers.
 * <p>
 * Each case serializes an instance, changes one field in the produced bytes and deserializes them with a fresh
 * receiver, with {@link TypedSerializer} and with the plain {@link Serializer} (see {@link Format}).
 * A changed size hint must load with the original contents and a footprint (array length, increment) that fits
 * the element count; an invalid value must be rejected with the expected exception.
 * <p>
 * The changed values are only moderately too large, so that loading them unbounded costs at most a few hundred
 * KiB: a regression fails as an assertion, without exhausting the heap of the shared test JVM.
 */
public class PersistedCapacityTest
{
    /** A capacity far above the element count, but cheap to allocate. */
    private static final int   OVERSIZED_CAPACITY = 100_000;
    /** A load factor or hash density below the lower bound: about 4096 slots for {@link #ELEMENT_COUNT} elements. */
    private static final float SMALL_DENSITY      = 0.01f;
    private static final int   ELEMENT_COUNT      = 40;
    /** Above what {@link #ELEMENT_COUNT} elements need at the lower bound, below what they need at {@link #SMALL_DENSITY}. */
    private static final long  FOOTPRINT_LIMIT    = 1024;

    private static final long ENTITY_HEADER_LENGTH = 24;
    private static final long OID_LENGTH           = 8;


    ///////////////////////////////////////////////////////////////////////////
    // size hints: loaded with the original contents, sized by the element count //
    //////////////////////////////////////////////////////////////////////////////

    static Stream<Arguments> sizeHintCases()
    {
        return withFormats(
            // capacity, granted by the Serializer's default length controller (Fitting)
            sizeHint("StringBuilder capacity", defaults(), () -> new StringBuilder("x"),
                e -> e.patchLong(0, 17, OVERSIZED_CAPACITY), o -> ((StringBuilder)o).capacity()),
            sizeHint("StringBuffer capacity", defaults(), () -> new StringBuffer("x"),
                e -> e.patchLong(0, 17, OVERSIZED_CAPACITY), o -> ((StringBuffer)o).capacity()),
            sizeHint("BulkList capacity", defaults(), () -> BulkList.New("a"),
                e -> e.patchSizedArrayCapacity(0), o -> ((BulkList<?>)o).currentCapacity()),
            sizeHint("EqBulkList capacity", defaults(), PersistedCapacityTest::eqBulkList,
                e -> e.patchSizedArrayCapacity(OID_LENGTH), o -> ((EqBulkList<?>)o).currentCapacity()),
            sizeHint("JDK 8 ArrayList capacity", jdk8(), () -> new ArrayList<>(List.of("a")),
                e -> e.patchSizedArrayCapacity(0), o -> arrayLength(o, "elementData")),
            sizeHint("JDK 8 Vector capacity", jdk8(), () -> new Vector<>(List.of("a")),
                e -> e.patchSizedArrayCapacity(Integer.BYTES), o -> ((Vector<?>)o).capacity()),
            sizeHint("JDK 8 Stack capacity", jdk8(), PersistedCapacityTest::stack,
                e -> e.patchSizedArrayCapacity(Integer.BYTES), o -> ((Vector<?>)o).capacity()),
            sizeHint("JDK 8 Vector capacityIncrement", jdk8(), () -> new Vector<>(1, 1),
                e -> e.patchInt(0, 1, OVERSIZED_CAPACITY), o -> ((Number)fieldValue(o, "capacityIncrement")).longValue()),

            // JDK 8 load factor
            sizeHint("JDK 8 HashMap load factor", jdk8(), () -> filled(new HashMap<>()),
                e -> e.patchFloat(0, 0.75f, SMALL_DENSITY), o -> arrayLength(o, "table")),
            sizeHint("JDK 8 LinkedHashMap load factor", jdk8(), () -> filled(new LinkedHashMap<>()),
                e -> e.patchFloat(0, 0.75f, SMALL_DENSITY), o -> arrayLength(o, "table")),
            sizeHint("JDK 8 Hashtable load factor", jdk8(), () -> filled(new Hashtable<>()),
                e -> e.patchFloat(0, 0.75f, SMALL_DENSITY), o -> arrayLength(o, "table")),
            sizeHint("JDK 8 HashSet load factor", jdk8(), () -> filled(new HashSet<>()),
                e -> e.patchFloat(0, 0.75f, SMALL_DENSITY), o -> arrayLength(fieldValue(o, "map"), "table")),
            sizeHint("JDK 8 LinkedHashSet load factor", jdk8(), () -> filled(new LinkedHashSet<>()),
                e -> e.patchFloat(0, 0.75f, SMALL_DENSITY), o -> arrayLength(fieldValue(o, "map"), "table")),

            // hash density of the own hash collections
            sizeHint("HashTable density", defaults(), PersistedCapacityTest::hashTable,
                e -> e.patchDensity(2 * OID_LENGTH), o -> arrayLength(o, "slots")),
            sizeHint("ConstHashTable density", defaults(), () -> hashTable().immure(),
                e -> e.patchDensity(2 * OID_LENGTH), o -> arrayLength(o, "slots")),
            sizeHint("EqHashTable density", defaults(), PersistedCapacityTest::eqHashTable,
                e -> e.patchDensity(3 * OID_LENGTH), o -> arrayLength(o, "slots")),
            sizeHint("EqConstHashTable density", defaults(), () -> eqHashTable().immure(),
                e -> e.patchDensity(3 * OID_LENGTH), o -> arrayLength(o, "slots")),
            sizeHint("HashEnum density", defaults(), PersistedCapacityTest::hashEnum,
                e -> e.patchDensity(0), o -> arrayLength(o, "slots")),
            sizeHint("ConstHashEnum density", defaults(), () -> hashEnum().immure(),
                e -> e.patchDensity(0), o -> arrayLength(o, "slots")),
            sizeHint("EqHashEnum density", defaults(), PersistedCapacityTest::eqHashEnum,
                e -> e.patchDensity(OID_LENGTH), o -> arrayLength(o, "slots")),
            sizeHint("EqConstHashEnum density", defaults(), () -> eqHashEnum().immure(),
                e -> e.patchDensity(OID_LENGTH), o -> arrayLength(o, "slots"))
        );
    }

    @ParameterizedTest(name = "{0} ({1})")
    @MethodSource("sizeHintCases")
    void sizeHintIsBoundedByElementCount(final Case testCase, final Format format)
    {
        final Object                            instance = testCase.instance.get();
        final Supplier<SerializerFoundation<?>> prepared = format.prepare(testCase.foundation, instance);
        final byte[]                            payload  = patched(format, prepared, instance, testCase.patch);

        final Object loaded = format.serializer(prepared.get()).deserialize(payload);

        assertEquals(instance.getClass(), loaded.getClass());
        if(instance instanceof CharSequence)
        {
            assertEquals(instance.toString(), loaded.toString());
        }
        else if(instance instanceof Collection || instance instanceof Map)
        {
            assertEquals(instance, loaded);
        }
        else
        {
            // the own collections compare by identity
            assertEquals(sizeOf(instance), sizeOf(loaded), "element count after loading");
        }
        final long footprint = testCase.footprint.applyAsLong(loaded);
        assertTrue(footprint > 0 && footprint <= FOOTPRINT_LIMIT, "footprint after loading: " + footprint);
    }

    /**
     * A positive capacityIncrement means growth in fixed steps. It must stay positive when bounded: an increment
     * of 0 means doubling.
     */
    @ParameterizedTest
    @EnumSource(Format.class)
    void jdk8VectorKeepsFixedStepGrowth(final Format format)
    {
        final Vector<String>                    vector     = new Vector<>(10, 100);
        final Supplier<SerializerFoundation<?>> foundation = format.prepare(jdk8(), vector);
        final byte[]                            payload    = format.serializer(foundation.get()).serialize(vector);

        final Vector<String> loaded          = format.serializer(foundation.get()).deserialize(payload);
        final int            initialCapacity = loaded.capacity();
        for(int i = 0; i < initialCapacity + 2; i++)
        {
            loaded.add("a");
        }
        // from capacity 1: fixed steps of 1 end at 3, doubling ends at 4
        assertTrue(loaded.capacity() < 2 * (initialCapacity + 1),
            "capacity " + loaded.capacity() + " after growing from " + initialCapacity + ": doubled instead of fixed steps"
        );
    }


    ///////////////////////////////////////////////////////////////////////////
    // invalid values: rejected //
    /////////////////////////////

    static Stream<Arguments> invalidCases()
    {
        return withFormats(
            // a LimitList's capacity is its limit, not a size hint: a limit the controller does not grant is rejected
            invalid("LimitList limit", defaults(), () -> limitList(1, 1),
                e -> e.patchSizedArrayCapacity(0), BinaryPersistenceException.class),
            // a load factor of 0 is invalid for the JDK, it must not be raised to the lower bound
            invalid("JDK 8 HashMap load factor 0", jdk8(), () -> filled(new HashMap<>()),
                e -> e.patchFloat(0, 0.75f, 0f), IllegalArgumentException.class),
            invalid("HashTable negative density", defaults(), PersistedCapacityTest::hashTable,
                e -> e.patchFloat(2 * OID_LENGTH, 1.0f, -1f), IllegalArgumentException.class),
            /* The list checks use an Object[]: without them, it reads at most one reference and its creation
             * rejects the count (ArrayCapacityException), instead of a collection allocating for it.
             */
            // (2^61 + 1) * 8 overflows to 8, the byte length of a one-element list
            invalid("element count overflow", defaults(), () -> new String[]{"a"}, e ->
            {
                e.patchLong(0, 16 + OID_LENGTH, 16 + OID_LENGTH);
                e.patchLong(8, 1, (1L << 61) + 1);
            }, BinaryPersistenceExceptionInvalidListElements.class),
            // (MIN_VALUE - 16) / 8 == 2^60 - 2, and (2^60 - 2) * 8 + 16 overflows to MIN_VALUE
            invalid("negative list byte length", defaults(), () -> new String[]{"a"}, e ->
            {
                e.patchLong(0, 16 + OID_LENGTH, Long.MIN_VALUE);
                e.patchLong(8, 1, (1L << 60) - 2);
            }, BinaryPersistenceExceptionInvalidList.class)
        );
    }

    @ParameterizedTest(name = "{0} ({1})")
    @MethodSource("invalidCases")
    void invalidValueIsRejected(final Case testCase, final Format format)
    {
        final Object                            instance = testCase.instance.get();
        final Supplier<SerializerFoundation<?>> prepared = format.prepare(testCase.foundation, instance);
        final byte[]                            payload  = patched(format, prepared, instance, testCase.patch);

        final Throwable thrown = assertThrows(Throwable.class, () -> format.serializer(prepared.get()).deserialize(payload));
        for(Throwable t = thrown; t != null; t = t.getCause())
        {
            if(testCase.expected.isInstance(t))
            {
                return;
            }
        }
        fail("expected " + testCase.expected.getSimpleName() + ", got " + thrown, thrown);
    }


    ///////////////////////////////////////////////////////////////////////////
    // LimitList //
    //////////////

    /**
     * Fitting (the Serializer's default) does not grant unused capacity. For a LimitList that would lower the
     * limit and make {@code add} fail after loading, so loading fails instead.
     */
    @ParameterizedTest
    @EnumSource(Format.class)
    void limitListWithUnusedCapacityIsRejected(final Format format)
    {
        final LimitList<String>                 list       = limitList(5, 1);
        final Supplier<SerializerFoundation<?>> foundation = format.prepare(defaults(), list);
        final byte[]                            payload    = format.serializer(foundation.get()).serialize(list);

        assertThrows(BinaryPersistenceException.class, () -> format.serializer(foundation.get()).deserialize(payload));
    }

    @ParameterizedTest
    @EnumSource(Format.class)
    void fullLimitListKeepsLimit(final Format format)
    {
        final LimitList<String>                 list       = limitList(2, 2);
        final Supplier<SerializerFoundation<?>> foundation = format.prepare(defaults(), list);
        final byte[]                            payload    = format.serializer(foundation.get()).serialize(list);

        final LimitList<String> loaded = format.serializer(foundation.get()).deserialize(payload);
        assertEquals(2, loaded.size());
        assertThrows(IndexOutOfBoundsException.class, () -> loaded.add("c"));
    }

    /** ObjectCopier copies in-process objects: unlike the Serializer, it keeps capacities. */
    @Test
    void objectCopierCopiesLimitListWithUnusedCapacity()
    {
        final LimitList<String> list = limitList(5, 1);
        try(final ObjectCopier copier = ObjectCopier.New())
        {
            final LimitList<String> copy = assertDoesNotThrow(() -> copier.copy(list));
            assertDoesNotThrow(() -> copy.add("b"), "add within the original limit of 5");
        }
    }


    ///////////////////////////////////////////////////////////////////////////
    // helpers //
    ////////////

    private static Supplier<SerializerFoundation<?>> defaults()
    {
        return SerializerFoundation::New;
    }

    private static Supplier<SerializerFoundation<?>> jdk8()
    {
        return () -> BinaryHandlersJDK8.registerJDK8TypeHandlers(SerializerFoundation.New());
    }

    private static Stream<Arguments> withFormats(final Case... cases)
    {
        return Stream.of(cases).flatMap(c -> Stream.of(Format.values())
            .map(f -> Arguments.of(Named.of(c.name, c), f))
        );
    }

    private static Case sizeHint(
        final String                            name      ,
        final Supplier<SerializerFoundation<?>> foundation,
        final Supplier<Object>                  instance  ,
        final Consumer<Entity>                  patch     ,
        final ToLongFunction<Object>            footprint
    )
    {
        return new Case(name, foundation, instance, patch, footprint, null);
    }

    private static Case invalid(
        final String                            name      ,
        final Supplier<SerializerFoundation<?>> foundation,
        final Supplier<Object>                  instance  ,
        final Consumer<Entity>                  patch     ,
        final Class<? extends Throwable>        expected
    )
    {
        return new Case(name, foundation, instance, patch, null, expected);
    }

    private static <C extends Map<String, String>> C filled(final C map)
    {
        for(int i = 0; i < ELEMENT_COUNT; i++)
        {
            map.put("k" + i, "v" + i);
        }
        return map;
    }

    private static <C extends Collection<String>> C filled(final C collection)
    {
        for(int i = 0; i < ELEMENT_COUNT; i++)
        {
            collection.add("k" + i);
        }
        return collection;
    }

    private static EqBulkList<String> eqBulkList()
    {
        final EqBulkList<String> list = new EqBulkList<>(Equalator.identity());
        list.add("a");
        return list;
    }

    private static Stack<String> stack()
    {
        final Stack<String> stack = new Stack<>();
        stack.add("a");
        return stack;
    }

    private static LimitList<String> limitList(final int limit, final int size)
    {
        final LimitList<String> list = LimitList.New(limit);
        for(int i = 0; i < size; i++)
        {
            list.add("e" + i);
        }
        return list;
    }

    private static HashTable<String, String> hashTable()
    {
        final HashTable<String, String> table = HashTable.New();
        for(int i = 0; i < ELEMENT_COUNT; i++)
        {
            table.add("k" + i, "v" + i);
        }
        return table;
    }

    private static EqHashTable<String, String> eqHashTable()
    {
        final EqHashTable<String, String> table = EqHashTable.New();
        for(int i = 0; i < ELEMENT_COUNT; i++)
        {
            table.add("k" + i, "v" + i);
        }
        return table;
    }

    private static HashEnum<String> hashEnum()
    {
        final HashEnum<String> set = HashEnum.New();
        for(int i = 0; i < ELEMENT_COUNT; i++)
        {
            set.add("k" + i);
        }
        return set;
    }

    private static EqHashEnum<String> eqHashEnum()
    {
        final EqHashEnum<String> set = EqHashEnum.New();
        for(int i = 0; i < ELEMENT_COUNT; i++)
        {
            set.add("k" + i);
        }
        return set;
    }

    private static long sizeOf(final Object instance)
    {
        try
        {
            return ((Number)instance.getClass().getMethod("size").invoke(instance)).longValue();
        }
        catch(final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static Object fieldValue(final Object instance, final String fieldName)
    {
        for(Class<?> c = instance.getClass(); c != null; c = c.getSuperclass())
        {
            try
            {
                final Field field = c.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field.get(instance);
            }
            catch(final NoSuchFieldException e)
            {
                // declared in a super class
            }
            catch(final IllegalAccessException e)
            {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("No field " + fieldName + " in " + instance.getClass());
    }

    private static long arrayLength(final Object instance, final String fieldName)
    {
        return Array.getLength(fieldValue(instance, fieldName));
    }

    private static byte[] patched(
        final Format                            format    ,
        final Supplier<SerializerFoundation<?>> foundation,
        final Object                            instance  ,
        final Consumer<Entity>                  patch
    )
    {
        final SerializerFoundation<?> senderFoundation = foundation.get();
        final byte[] payload = format.serializer(senderFoundation).serialize(instance);
        final long   typeId  = senderFoundation.getTypeHandlerManager().lookupTypeId(instance.getClass());
        patch.accept(Entity.find(payload, typeId, format));
        return payload;
    }

    static final class Case
    {
        final String                            name      ;
        final Supplier<SerializerFoundation<?>> foundation;
        final Supplier<Object>                  instance  ;
        final Consumer<Entity>                  patch     ;
        final ToLongFunction<Object>            footprint ;
        final Class<? extends Throwable>        expected  ;

        Case(
            final String                            name      ,
            final Supplier<SerializerFoundation<?>> foundation,
            final Supplier<Object>                  instance  ,
            final Consumer<Entity>                  patch     ,
            final ToLongFunction<Object>            footprint ,
            final Class<? extends Throwable>        expected
        )
        {
            this.name       = name      ;
            this.foundation = foundation;
            this.instance   = instance  ;
            this.patch      = patch     ;
            this.footprint  = footprint ;
            this.expected   = expected  ;
        }
    }

    /** The two byte[] serializers; both build on {@link SerializerFoundation}. */
    enum Format
    {
        /**
         * {@link TypedSerializer}: {@code [int length][chunk]...}, first chunk = header
         * {@code [byte order][int typeInfoCount][long timestamp]}, then the type info chunks, then the data chunks.
         */
        TYPED
        {
            @Override
            Serializer<byte[]> serializer(final SerializerFoundation<?> foundation)
            {
                return TypedSerializer.Bytes(foundation);
            }
        },

        /**
         * {@link Serializer}: the data only, no type info, no chunk framing. Sender and receiver must agree on the
         * type ids, so both register the payload's types in the same order.
         */
        PLAIN
        {
            @Override
            Serializer<byte[]> serializer(final SerializerFoundation<?> foundation)
            {
                return Serializer.Bytes(foundation);
            }

            @Override
            Supplier<SerializerFoundation<?>> prepare(
                final Supplier<SerializerFoundation<?>> foundation,
                final Object                            instance
            )
            {
                final SerializerFoundation<?> probe = foundation.get();
                final byte[]                  bytes = Serializer.Bytes(probe).serialize(instance);
                final List<Class<?>>          types = new ArrayList<>();
                for(final long typeId : Entity.typeIds(bytes))
                {
                    types.add(probe.getTypeHandlerManager().lookupType(typeId));
                }
                return () -> foundation.get().registerEntityTypes(types);
            }
        };

        abstract Serializer<byte[]> serializer(SerializerFoundation<?> foundation);

        /** The foundations for sender and receiver of the instance's payload. */
        Supplier<SerializerFoundation<?>> prepare(
            final Supplier<SerializerFoundation<?>> foundation,
            final Object                            instance
        )
        {
            return foundation;
        }
    }

    /**
     * The single entity of a type id in the data of a payload, a sequence of entities
     * {@code [long length][long typeId][long objectId][content]}.
     */
    static final class Entity
    {
        private final ByteBuffer buffer       ;
        private final int        contentStart ;
        private final long       contentLength;

        private Entity(final ByteBuffer buffer, final int contentStart, final long contentLength)
        {
            this.buffer        = buffer       ;
            this.contentStart  = contentStart ;
            this.contentLength = contentLength;
        }

        /** The distinct type ids of a {@link Format#PLAIN} payload, ascending (the order they were assigned in). */
        static SortedSet<Long> typeIds(final byte[] payload)
        {
            final ByteBuffer      bb      = ByteBuffer.wrap(payload).order(ByteOrder.nativeOrder());
            final SortedSet<Long> typeIds = new TreeSet<>();
            for(int pos = 0; pos < payload.length;)
            {
                final long length = bb.getLong(pos);
                if(length < ENTITY_HEADER_LENGTH || pos + length > payload.length)
                {
                    throw new IllegalStateException("Unexpected payload layout at " + pos);
                }
                typeIds.add(bb.getLong(pos + 8));
                pos += (int)length;
            }
            return typeIds;
        }

        static Entity find(final byte[] payload, final long typeId, final Format format)
        {
            final ByteBuffer  bb         = ByteBuffer.wrap(payload).order(ByteOrder.nativeOrder());
            final List<int[]> dataRanges = new ArrayList<>(); // {start, length}
            if(format == Format.PLAIN)
            {
                dataRanges.add(new int[]{0, payload.length});
            }
            else
            {
                final List<int[]> chunks = new ArrayList<>();
                for(int pos = 0; pos < payload.length;)
                {
                    final int length = bb.getInt(pos);
                    chunks.add(new int[]{pos + Integer.BYTES, length});
                    pos += Integer.BYTES + length;
                }
                final int typeInfoCount = bb.getInt(chunks.get(0)[0] + 1);
                dataRanges.addAll(chunks.subList(1 + typeInfoCount, chunks.size()));
            }

            Entity found = null;
            for(final int[] range : dataRanges)
            {
                final int start = range[0];
                final int bound = start + range[1];
                for(int pos = start; pos < bound;)
                {
                    final long length = bb.getLong(pos);
                    if(length < ENTITY_HEADER_LENGTH || pos + length > bound)
                    {
                        throw new IllegalStateException("Unexpected payload layout at " + pos);
                    }
                    if(bb.getLong(pos + 8) == typeId)
                    {
                        if(found != null)
                        {
                            throw new IllegalStateException("More than one entity of type id " + typeId);
                        }
                        found = new Entity(bb, pos + (int)ENTITY_HEADER_LENGTH, length - ENTITY_HEADER_LENGTH);
                    }
                    pos += (int)length;
                }
            }
            if(found == null)
            {
                throw new IllegalStateException("No entity of type id " + typeId);
            }
            return found;
        }

        private int at(final long offset, final int width)
        {
            if(offset < 0 || offset + width > this.contentLength)
            {
                throw new IllegalStateException("Offset " + offset + " outside of entity content " + this.contentLength);
            }
            return this.contentStart + (int)offset;
        }

        void patchLong(final long offset, final long expected, final long value)
        {
            final int at = this.at(offset, Long.BYTES);
            if(this.buffer.getLong(at) != expected)
            {
                throw new IllegalStateException("Expected " + expected + " at " + offset + ", found " + this.buffer.getLong(at));
            }
            this.buffer.putLong(at, value);
        }

        void patchInt(final long offset, final int expected, final int value)
        {
            final int at = this.at(offset, Integer.BYTES);
            if(this.buffer.getInt(at) != expected)
            {
                throw new IllegalStateException("Expected " + expected + " at " + offset + ", found " + this.buffer.getInt(at));
            }
            this.buffer.putInt(at, value);
        }

        void patchFloat(final long offset, final float expected, final float value)
        {
            final int at = this.at(offset, Float.BYTES);
            if(this.buffer.getFloat(at) != expected)
            {
                throw new IllegalStateException("Expected " + expected + " at " + offset + ", found " + this.buffer.getFloat(at));
            }
            this.buffer.putFloat(at, value);
        }

        /** Hash density of the own hash collections: a positive float, 1.0 by default. */
        void patchDensity(final long offset)
        {
            this.patchFloat(offset, 1.0f, SMALL_DENSITY);
        }

        /** Sized array {@code [long capacity][list: long byteLength, long count, oids]}: capacity to oversized. */
        void patchSizedArrayCapacity(final long offset)
        {
            final int  at       = this.at(offset, 3 * Long.BYTES);
            final long capacity = this.buffer.getLong(at);
            final long count    = this.buffer.getLong(at + 2 * Long.BYTES);
            if(capacity < count || capacity > 1000)
            {
                throw new IllegalStateException("Not a small sized array at " + offset + ": capacity " + capacity + ", count " + count);
            }
            this.buffer.putLong(at, OVERSIZED_CAPACITY);
        }
    }

}
