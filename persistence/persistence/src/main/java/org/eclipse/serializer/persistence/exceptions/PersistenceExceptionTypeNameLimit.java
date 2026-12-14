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

public class PersistenceExceptionTypeNameLimit extends PersistenceException
{
	///////////////////////////////////////////////////////////////////////////
	// constants //
	//////////////

	// a received name can be as long as its message
	private static final int MAX_REPORTED_NAME_LENGTH = 200;



	///////////////////////////////////////////////////////////////////////////
	// instance fields //
	////////////////////

	private final String typeName;



	///////////////////////////////////////////////////////////////////////////
	// constructors //
	/////////////////

	public PersistenceExceptionTypeNameLimit(final String typeName)
	{
		super();
		this.typeName = typeName;
	}



	///////////////////////////////////////////////////////////////////////////
	// getters //
	////////////

	public String typeName()
	{
		return this.typeName;
	}

	@Override
	public String getMessage()
	{
		final String name = this.typeName.length() > MAX_REPORTED_NAME_LENGTH
			? this.typeName.substring(0, MAX_REPORTED_NAME_LENGTH) + "..."
			: this.typeName
		;
		return "Limit of type names resolved for received type information reached, rejecting type name " + name + ".";
	}

}
