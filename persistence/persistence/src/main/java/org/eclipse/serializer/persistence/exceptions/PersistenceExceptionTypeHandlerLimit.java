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

public class PersistenceExceptionTypeHandlerLimit extends PersistenceException
{
	///////////////////////////////////////////////////////////////////////////
	// instance fields //
	////////////////////

	private final int    limit   ;
	private final String typeName;



	///////////////////////////////////////////////////////////////////////////
	// constructors //
	/////////////////

	public PersistenceExceptionTypeHandlerLimit(
		final int    limit   ,
		final String typeName
	)
	{
		super();
		this.limit    = limit   ;
		this.typeName = typeName;
	}



	///////////////////////////////////////////////////////////////////////////
	// getters //
	////////////

	public int limit()
	{
		return this.limit;
	}

	public String typeName()
	{
		return this.typeName;
	}

	@Override
	public String getMessage()
	{
		return "Limit of " + this.limit + " type handlers for received type information reached,"
			+ " rejecting type " + this.typeName + "."
		;
	}

}
