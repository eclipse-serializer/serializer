package org.eclipse.serializer.persistence.binary.java.lang;

/*-
 * #%L
 * Eclipse Serializer Persistence Binary
 * %%
 * Copyright (C) 2023 MicroStream Software
 * %%
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 * 
 * SPDX-License-Identifier: EPL-2.0
 * #L%
 */

import static org.eclipse.serializer.util.X.notNull;

import org.eclipse.serializer.util.X;
import org.eclipse.serializer.persistence.binary.types.AbstractBinaryHandlerCustom;
import org.eclipse.serializer.persistence.binary.types.Binary;
import org.eclipse.serializer.persistence.types.PersistenceReferenceLoader;
import org.eclipse.serializer.persistence.types.PersistenceSizedArrayLengthController;
import org.eclipse.serializer.persistence.types.PersistenceStoreHandler;

public abstract class AbstractBinaryHandlerAbstractStringBuilder<B/*extends AbstractStringBuilder*/>
extends AbstractBinaryHandlerCustom<B>
{
	///////////////////////////////////////////////////////////////////////////
	// constants //
	//////////////
	
	protected static final long LENGTH_CAPACITY = Long.BYTES;
	
	protected static final long
		OFFSET_CAPACITY = 0                                ,
		OFFSET_CHARS    = OFFSET_CAPACITY + LENGTH_CAPACITY
	;



	///////////////////////////////////////////////////////////////////////////
	// instance fields //
	////////////////////
	
	private final PersistenceSizedArrayLengthController controller;
	
	
	
	///////////////////////////////////////////////////////////////////////////
	// constructors //
	/////////////////

	public AbstractBinaryHandlerAbstractStringBuilder(final Class<B> type)
	{
		this(type, PersistenceSizedArrayLengthController.Unrestricted());
	}

	public AbstractBinaryHandlerAbstractStringBuilder(
		final Class<B>                              type      ,
		final PersistenceSizedArrayLengthController controller
	)
	{
		super(
			type,
			CustomFields(
				CustomField(long.class, "capacity"),
				chars("value")
			)
		);
		this.controller = notNull(controller);
	}



	///////////////////////////////////////////////////////////////////////////
	// override methods //
	/////////////////////
	
	protected final void storeData(
		final Binary                          data    ,
		final char[]                          chars   ,
		final int                             capacity,
		final long                            objectId,
		final PersistenceStoreHandler<Binary> handler
	)
	{
		// capacity + list header + list data
		final long contentLength = Binary.toBinaryListTotalByteLength(
			LENGTH_CAPACITY + (long)chars.length * Character.BYTES
		);
		
		data.storeEntityHeader(contentLength, this.typeId(), objectId);
		data.store_long(OFFSET_CAPACITY, capacity);
		data.storeCharsAsList(OFFSET_CHARS, chars, 0, chars.length);
	}
	
	protected final int readCapacity(final Binary data)
	{
		/* The persisted capacity is a plain value that cannot be validated against the entity's byte length
		 * (see Binary#getSizedArrayLength) and can be up to Integer.MAX_VALUE chars, regardless of the content.
		 * Like for the sized-array handlers, the effective capacity is decided by the configured controller,
		 * given the actual (byte-length-validated) char count.
		 */
		final int specifiedCapacity = X.checkArrayRange(data.read_long(OFFSET_CAPACITY));
		final int actualCharCount   = X.checkArrayRange(data.getListElementCount(OFFSET_CHARS, Character.BYTES));
		
		return this.controller.controlArrayLength(specifiedCapacity, actualCharCount);
	}
	
	protected final char[] readChars(final Binary data)
	{
		return data.build_chars(OFFSET_CHARS);
	}
	
	@Override
	public final boolean hasPersistedReferences()
	{
		return false;
	}
	
	@Override
	public final boolean hasPersistedVariableLength()
	{
		return true;
	}

	@Override
	public final boolean hasVaryingPersistedLengthInstances()
	{
		return false;
	}
	
	@Override
	public final void iterateLoadableReferences(
		final Binary                     data    ,
		final PersistenceReferenceLoader iterator
	)
	{
		// references to be loaded
	}

}
