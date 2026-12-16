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

import org.junit.jupiter.api.Test;
import test.eclipse.serializer.sampler.layeredentities._ComputedName.ComputedNameCreator;
import test.eclipse.serializer.sampler.layeredentities._ComputedName.ComputedNameUpdater;
import test.eclipse.serializer.sampler.layeredentities._StoredComputedName.StoredComputedNameCreator;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
