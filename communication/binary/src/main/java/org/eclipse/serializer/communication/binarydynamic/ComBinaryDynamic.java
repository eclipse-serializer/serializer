package org.eclipse.serializer.communication.binarydynamic;

/*-
 * #%L
 * Eclipse Serializer Communication Binary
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

import java.net.InetSocketAddress;

import org.eclipse.serializer.communication.types.Com;
import org.eclipse.serializer.communication.types.ComClient;
import org.eclipse.serializer.communication.types.ComClientChannel;
import org.eclipse.serializer.communication.types.ComConnection;
import org.eclipse.serializer.communication.types.ComFoundation;
import org.eclipse.serializer.communication.types.ComHost;
import org.eclipse.serializer.communication.types.ComHostChannelAcceptor;
import org.eclipse.serializer.communication.types.ComPersistenceAdaptorCreator;

/**
 * Binary communication in which the peers exchange the type information of the types they send.
 * <p>
 * <b>Peers that are not trusted:</b> a host imports the type information every connecting client sends, before
 * and during the connection. Without a type filter, a client decides which classes on the host's class path are
 * initialized and instantiated, and their {@code hashCode}, {@code equals} or {@code compareTo} methods may be
 * called with field values the client chose. A host reachable by clients that are not trusted requires a
 * {@link org.eclipse.serializer.persistence.types.PersistenceTypeFilter}, set on the persistence foundation
 * passed to the adaptor creator:
 * <pre>{@code
 * ComHost<ComConnection> host = ComBinaryDynamic.Foundation()
 *     .setPersistenceAdaptorCreator(ComPersistenceAdaptorBinaryDynamic.Creator(
 *         BinaryPersistenceFoundation.New().setTypeFilter(
 *             PersistenceTypeFilter.New(ObjectInputFilter.Config.createFilter("com.example.dto.*;!*"))
 *         )
 *     ))
 *     .setHostChannelAcceptor(acceptor)
 *     .createHost();
 * }</pre>
 * The communication protocol's own message types are always accepted. With or without a filter, received type
 * information is bounded: type id range and nesting depth, type handlers created per connection, and distinct
 * type names for the whole JVM, see {@link org.eclipse.serializer.persistence.types.PersistenceForeignTypeImport}.
 * <p>
 * A client trusts its host: the type information of the host's type dictionary is not bounded by the number of
 * type handlers it creates. A type filter set on the client still applies to it.
 */
public class ComBinaryDynamic
{

	public static ComFoundation.Default<?> Foundation()
	{
		return ComFoundation.New()
			.setPersistenceAdaptorCreator(DefaultPersistenceAdaptorCreator())
			.setHostIdStrategy(ComDynamicIdStrategy.New(1_000_000_000_000_000_000L))
			.setClientIdStrategy(ComDynamicIdStrategy.New(4_100_000_000_000_000_000L))
			.registerEntityTypes(ComMessageNewType.class, ComMessageClientTypeMismatch.class, ComMessageStatus.class, ComMessageData.class)
		;
	}

	private static ComPersistenceAdaptorCreator<ComConnection> DefaultPersistenceAdaptorCreator()
	{
		return ComPersistenceAdaptorBinaryDynamic.Creator();
	}

	///////////////////////////////////////////////////////////////////////////
	// convenience methods //
	////////////////////////
		
	
	/////
	// host convenience methods
	////
	
	public static final ComHost<ComConnection> Host()
	{
		return Host(DefaultPersistenceAdaptorCreator(), null);
	}
	
	public static final ComHost<ComConnection> Host(
		final int localHostPort
	)
	{
		return Host(localHostPort, DefaultPersistenceAdaptorCreator(), null);
	}
	
	public static final ComHost<ComConnection> Host(
		final InetSocketAddress  targetAddress
	)
	{
		return Host(targetAddress, DefaultPersistenceAdaptorCreator(), null);
	}
	
	public static final ComHost<ComConnection> Host(
		final ComHostChannelAcceptor<ComConnection> channelAcceptor
	)
	{
		return Host(
			DefaultPersistenceAdaptorCreator(),
			channelAcceptor
		);
	}
	
	public static final ComHost<ComConnection> Host(
		final int                                   localHostPort  ,
		final ComHostChannelAcceptor<ComConnection> channelAcceptor
	)
	{
		return Host(
			DefaultPersistenceAdaptorCreator(),
			channelAcceptor
		);
	}
	
	public static final ComHost<ComConnection> Host(
		final InetSocketAddress                     targetAddress  ,
		final ComHostChannelAcceptor<ComConnection> channelAcceptor
	)
	{
		return Host(targetAddress, DefaultPersistenceAdaptorCreator(), channelAcceptor);
	}
	
	public static final ComHost<ComConnection> Host(
		final ComPersistenceAdaptorCreator<ComConnection> persistenceAdaptorCreator,
		final ComHostChannelAcceptor<ComConnection>       channelAcceptor
	)
	{
		return Host(
			Com.localHostSocketAddress(),
			persistenceAdaptorCreator   ,
			channelAcceptor
		);
	}
	
	public static final ComHost<ComConnection> Host(
		final InetSocketAddress                           targetAddress            ,
		final ComPersistenceAdaptorCreator<ComConnection> persistenceAdaptorCreator,
		final ComHostChannelAcceptor<ComConnection>       channelAcceptor
	)
	{
		final ComHost<ComConnection> host =
			Foundation()
			.setHostBindingAddress       (targetAddress)
			.setPersistenceAdaptorCreator(persistenceAdaptorCreator)
			.setHostChannelAcceptor      (channelAcceptor)
			.createHost()
		;
		
		return host;
	}
	
	public static final ComHost<ComConnection> Host(
			final int                                         localHostPort            ,
			final ComPersistenceAdaptorCreator<ComConnection> persistenceAdaptorCreator,
			final ComHostChannelAcceptor<ComConnection>       channelAcceptor
		)
	{
		return Host(
			Com.localHostSocketAddress(localHostPort),
			persistenceAdaptorCreator                ,
			channelAcceptor
		);
	}
		
	public static final void runHost()
	{
		runHost(null, null);
	}
	
	public static final void runHost(
		final int localHostPort
	)
	{
		runHost(localHostPort, null);
	}
	
	public static final void runHost(
		final InetSocketAddress targetAddress
	)
	{
		runHost(targetAddress, null);
	}
	
	public static final void runHost(
		final ComHostChannelAcceptor<ComConnection> channelAcceptor
	)
	{
		runHost(
			Com.localHostSocketAddress(),
			channelAcceptor
		);
	}
	
	public static final void runHost(
		final int                                   localHostPort  ,
		final ComHostChannelAcceptor<ComConnection> channelAcceptor
	)
	{
		runHost(
			Com.localHostSocketAddress(localHostPort),
			channelAcceptor
		);
	}
	
	public static final void runHost(
		final InetSocketAddress                     targetAddress  ,
		final ComHostChannelAcceptor<ComConnection> channelAcceptor
	)
	{
		final ComHost<ComConnection> host = Host(targetAddress, channelAcceptor);
		host.run();
	}
	
	/////
	// client convenience methods
	////
	
	public static final ComClient<ComConnection> Client()
	{
		return Client(
			DefaultPersistenceAdaptorCreator()
		);
	}
	
	public static final ComClient<ComConnection> Client(final int localHostPort)
	{
		return Client(
			localHostPort                     ,
			DefaultPersistenceAdaptorCreator()
		);
	}
		
	public static final ComClient<ComConnection> Client(
		final InetSocketAddress targetAddress
	)
	{
		return Client(
			targetAddress,
			DefaultPersistenceAdaptorCreator()
		);
	}
	
	public static final ComClient<ComConnection> Client(
		final ComPersistenceAdaptorCreator<ComConnection> persistenceAdaptorCreator
	)
	{
		return Client(
			Com.localHostSocketAddress(),
			persistenceAdaptorCreator
		);
	}
	
	public static final ComClient<ComConnection> Client(
			final int                                         localHostPort     ,
			final ComPersistenceAdaptorCreator<ComConnection> persistenceAdaptorCreator
	)
	{
		return Client(
			Com.localHostSocketAddress(localHostPort),
			persistenceAdaptorCreator
		);
	}
	
	public static final ComClient<ComConnection> Client(
		final InetSocketAddress                           targetAddress     ,
		final ComPersistenceAdaptorCreator<ComConnection> persistenceAdaptorCreator
	)
	{
		final ComClient<ComConnection> client = Foundation()
			.setClientTargetAddress(targetAddress)
			.setPersistenceAdaptorCreator(persistenceAdaptorCreator)
			.createClient()
		;
		
		return client;
	}
	
	
	public static final ComClientChannel<ComConnection> connect()
	{
		return Client()
			.connect()
		;
	}
	
	public static final ComClientChannel<ComConnection> connect(
		final int localHostPort
	)
	{
		return Client(localHostPort)
			.connect()
		;
	}
		
	public static final ComClientChannel<ComConnection> connect(
		final InetSocketAddress targetAddress
	)
	{
		return Client(targetAddress)
			.connect()
		;
	}

	///////////////////////////////////////////////////////////////////////////
	// constructors //
	/////////////////

	/**
	 * Dummy constructor to prevent instantiation of this static-only utility class.
	 * 
	 * @throws UnsupportedOperationException
	 */
	private ComBinaryDynamic()
	{
		// static only
		throw new UnsupportedOperationException();
	}
}

