package test.eclipse.serializer.sampler.layeredentities;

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

import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import test.eclipse.serializer.sampler.layeredentities._ComputedName.ComputedNameCreator;
import test.eclipse.serializer.sampler.layeredentities._ComputedName.ComputedNameUpdater;
import test.eclipse.serializer.sampler.layeredentities._ConstantName.ConstantNameCreator;
import test.eclipse.serializer.sampler.layeredentities._ConstantName.ConstantNameData;
import test.eclipse.serializer.sampler.layeredentities._ConstantName.ConstantNameHashEqualator;
import test.eclipse.serializer.sampler.layeredentities._DiamondEntity.DiamondEntityCreator;
import test.eclipse.serializer.sampler.layeredentities._DiamondEntity.DiamondEntityData;
import test.eclipse.serializer.sampler.layeredentities._DiamondEntity.DiamondEntityUpdater;
import test.eclipse.serializer.sampler.layeredentities._StoredComputedName.StoredComputedNameCreator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComputedNameGeneratorTest
{
    @Test
    void defaultOverrideIsComputedAfterCreationAndUpdate()
    {
        final ComputedName value = ComputedNameCreator.New().firstName("Ada").lastName("Lovelace").create();
        assertEquals("Ada Lovelace", value.name());
        assertEquals("Hello Ada Lovelace", value.greeting("Hello "));
        ComputedNameUpdater.New(value).lastName("Byron").update();
        assertEquals("Ada Byron", value.name());
    }

    @Test
    void abstractOverrideOfDefaultRemainsStored()
    {
        final StoredComputedName value = StoredComputedNameCreator.New().firstName("Ada").lastName("Lovelace")
            .name("Stored name").create();
        assertEquals("Stored name", value.name());
    }

    @Test
    void diamondDefaultOverrideIsComputedAfterCreationAndUpdate()
    {
        final DiamondEntity value = DiamondEntityCreator.New().first("F").create();
        assertEquals("computed", value.name());
        assertEquals(List.of("first"), fieldNames(DiamondEntityData.class));
        DiamondEntityUpdater.New(value).first("G").update();
        assertEquals("computed", value.name());
    }

    @Test
    void entityWithOnlyComputedGetterIsGenerated()
    {
        final ConstantName first = ConstantNameCreator.New().create();
        final ConstantName second = ConstantNameCreator.New().create();
        assertEquals("constant", first.name());
        assertEquals(List.of(), fieldNames(ConstantNameData.class));
        assertEquals("ConstantNameEntity", first.toString());
        final ConstantNameHashEqualator equalator = ConstantNameHashEqualator.New();
        assertTrue(equalator.equal(first, second));
        assertEquals(equalator.hash(first), equalator.hash(second));
    }

    private static List<String> fieldNames(final Class<?> type)
    {
        return Arrays.stream(type.getDeclaredFields())
            .filter(field -> !Modifier.isStatic(field.getModifiers()))
            .map(field -> field.getName())
            .collect(Collectors.toList());
    }
}
