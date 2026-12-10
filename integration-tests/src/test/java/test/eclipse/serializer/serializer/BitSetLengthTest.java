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

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.eclipse.serializer.Serializer;
import org.eclipse.serializer.SerializerFoundation;
import org.eclipse.serializer.persistence.binary.types.Binary;
import org.junit.jupiter.api.Test;

import java.util.BitSet;

class BitSetLengthTest
{
	@Test
	void reportedMinimumIsTheStoredLengthOfABitSetWithoutWords()
	{
		final SerializerFoundation<?> foundation = SerializerFoundation.New();
		final byte[] bytes = Serializer.Bytes(foundation).serialize(new BitSet(0));

		// the lone BitSet is the only entity: its header and content
		final long minimum = foundation.getTypeHandlerManager().ensureTypeHandler(BitSet.class).membersPersistedLengthMinimum();
		assertEquals(bytes.length, Binary.entityHeaderLength() + minimum);
	}
}
