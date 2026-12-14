package org.eclipse.serializer.persistence.exceptions;

/*-
 * #%L
 * Eclipse Serializer Persistence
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

public class PersistenceExceptionParserComplexNestingTooDeep extends PersistenceExceptionParser
{
	///////////////////////////////////////////////////////////////////////////
	// instance fields //
	////////////////////

	private final int maximumDepth;



	///////////////////////////////////////////////////////////////////////////
	// constructors //
	/////////////////

	public PersistenceExceptionParserComplexNestingTooDeep(
		final int index       ,
		final int maximumDepth
	)
	{
		super(index);
		this.maximumDepth = maximumDepth;
	}



	///////////////////////////////////////////////////////////////////////////
	// getters //
	////////////

	public int maximumDepth()
	{
		return this.maximumDepth;
	}

	@Override
	public String getMessage()
	{
		return "Complex member nesting deeper than " + this.maximumDepth + " at index " + this.getIndex() + "."
			+ (super.getMessage() != null ? " Details: " + super.getMessage() : "")
		;
	}

}
