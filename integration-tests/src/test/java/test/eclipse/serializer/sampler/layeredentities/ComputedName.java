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

import org.eclipse.serializer.entity.Entity;

/// A default overrides the inherited stored getter; only its inputs are entity data.
public interface ComputedName extends Entity, Named
{
    String firstName();
    String lastName();

    @Override
    default String name()
    {
        return this.firstName() + " " + this.lastName();
    }

    default String greeting(final String prefix)
    {
        return prefix + this.name();
    }
}
