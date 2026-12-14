package org.eclipse.serializer.persistence.binary.java.net;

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

import java.net.InetAddress;
import java.net.InetSocketAddress;

import org.eclipse.serializer.persistence.binary.types.Binary;
import org.eclipse.serializer.persistence.binary.types.BinaryField;
import org.eclipse.serializer.persistence.binary.types.CustomBinaryHandler;
import org.eclipse.serializer.persistence.types.PersistenceLoadHandler;
import org.eclipse.serializer.reflect.XReflect;

public final class BinaryHandlerInetSocketAddress extends CustomBinaryHandler<InetSocketAddress>
{
	///////////////////////////////////////////////////////////////////////////
	// static methods //
	///////////////////
	
	public static BinaryHandlerInetSocketAddress New()
	{
		return new BinaryHandlerInetSocketAddress();
	}
	
	public static String uninitializedHostName()
	{
		return "[uninitialized]";
	}
	
	
	
	///////////////////////////////////////////////////////////////////////////
	// instance fields //
	////////////////////

	final BinaryField<InetSocketAddress>
		hostname = Field(String.class, InetSocketAddress::getHostName),
		address  = Field(InetAddress.class, InetSocketAddress::getAddress),
		port     = Field_int(InetSocketAddress::getPort)
	;
	
	
	
	///////////////////////////////////////////////////////////////////////////
	// constructors //
	/////////////////
	
	BinaryHandlerInetSocketAddress()
	{
		super(InetSocketAddress.class);
	}
	


	///////////////////////////////////////////////////////////////////////////
	// methods //
	////////////
	
	@Override
	public InetSocketAddress create(final Binary data, final PersistenceLoadHandler handler)
	{
		/*
		 * Blank instance with dummy values that gets updated later.
		 * Because the way the class is written, there is no other way of handling it.
		 */
		return InetSocketAddress.createUnresolved(uninitializedHostName(), 0);
	}
	
	@Override
	public void initializeState(
		final Binary                 data    ,
		final InetSocketAddress      instance,
		final PersistenceLoadHandler handler
	)
	{
		final String      hostname = (String)this.hostname.readReference(data, handler);
		final InetAddress address  = (InetAddress)this.address.readReference(data, handler);
		final int         port     = this.port.read_int(data);
		
		// sadly, there is no way of directly copying the weirdly written class.
		// No stored address means it was unresolved: resolving the stored host name would look up a name chosen by
		// whoever wrote the data, and would load another instance than the stored one.
		final InetSocketAddress copyDummy = address == null
			? InetSocketAddress.createUnresolved(hostname, port)
			: new InetSocketAddress(address, port)
		;
		XReflect.copyFields(copyDummy, instance);
	}
	
	@Override
	public void updateState(
		final Binary                 data    ,
		final InetSocketAddress      instance,
		final PersistenceLoadHandler handler
	)
	{
		// super class does validation generically
		super.updateState(data, instance, handler);
	}
		
}
