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

import org.eclipse.serializer.collections.types.XGettingSequence;
import org.eclipse.serializer.equality.Equalator;
import org.eclipse.serializer.persistence.binary.types.Binary;
import org.eclipse.serializer.persistence.types.PersistenceForeignTypeImport;
import org.eclipse.serializer.persistence.types.PersistenceLegacyTypeHandlerWrapper;
import org.eclipse.serializer.persistence.types.PersistenceTypeDefinition;
import org.eclipse.serializer.persistence.types.PersistenceTypeDescriptionMember;
import org.eclipse.serializer.persistence.types.PersistenceTypeHandler;
import org.eclipse.serializer.persistence.types.PersistenceTypeHandlerEnsurer;
import org.eclipse.serializer.persistence.types.PersistenceTypeHandlerManager;
import org.eclipse.serializer.util.logging.Logging;
import org.slf4j.Logger;

public class ComHandlerReceiveMessageNewType implements ComHandlerReceive<ComMessageNewType>
{
	///////////////////////////////////////////////////////////////////////////
	// constants //
	//////////////
	
	private final static Logger logger = Logging.getLogger(ComHandlerReceiveMessageNewType.class);
	
	///////////////////////////////////////////////////////////////////////////
	// instance fields //
	////////////////////
	
	private final PersistenceTypeHandlerManager<Binary> typeHandlerManager  ;
	private final ComTypeDefinitionBuilder              typeDefintionBuilder;
	private final PersistenceTypeHandlerEnsurer<Binary> typeHandlerEnsurer  ;
	private final PersistenceForeignTypeImport          foreignTypeImport   ;
	
	
	///////////////////////////////////////////////////////////////////////////
	// constructors //
	/////////////////
	
	public ComHandlerReceiveMessageNewType(
		final PersistenceTypeHandlerManager<Binary> typeHandlerManager  ,
		final ComTypeDefinitionBuilder              typeDefintionBuilder,
		final PersistenceTypeHandlerEnsurer<Binary> typeHandlerEnsurer
	)
	{
		super();
		this.typeHandlerManager         = typeHandlerManager  ;
		this.typeDefintionBuilder       = typeDefintionBuilder;
		this.typeHandlerEnsurer         = typeHandlerEnsurer  ;
		this.foreignTypeImport          = typeDefintionBuilder.foreignTypeImport();
	}
	
	///////////////////////////////////////////////////////////////////////////
	// methods //
	////////////
	
	final Equalator<PersistenceTypeDescriptionMember> memberValidator = (m1, m2) ->
	{
		if(m1 == null || m2 == null)
		{
			return false;
		}

		if(m1.equalsStructure(m2))
		{
			return true;
		}

		return false;
	};
	
	@Override
	public Void processMessage(final ComMessageNewType message)
	{
		final String typeEntry = message.typeEntry();
		logger.debug("received new type entry: \n {}", typeEntry);
		
		// parsing resolves the received type names
		this.foreignTypeImport.run(() -> this.importTypeDefinitions(this.typeDefintionBuilder.buildTypeDefinitions(typeEntry)));
	
		return null;
	}
	
	private void importTypeDefinitions(final XGettingSequence<PersistenceTypeDefinition> defs)
	{
		for (final PersistenceTypeDefinition ptd : defs)
		{
			if(ptd.type() != null)
			{
				final PersistenceTypeHandler<Binary, ?> handler = this.typeHandlerManager.lookupTypeHandler(ptd.type());
				
				if(handler != null)
				{
					if(PersistenceTypeDescriptionMember.equalMembers(ptd.allMembers(), handler.allMembers(), this.memberValidator))
					{
						logger.trace("handler for type {}, typeId {} already registered",ptd.type(), ptd.typeId());
						this.ensureTypeIdMapped(ptd, handler);
					}
					else
					{
						logger.trace("trying to create legacy type handler for type {}, typeId {}",ptd.type(), ptd.typeId());
						this.ensureTypeIdMapped(ptd, handler);
					}
				}
				else
				{
					final PersistenceTypeHandler<Binary, ?> th = this.typeHandlerEnsurer.ensureTypeHandler(ptd.type());
									
					if(PersistenceTypeDescriptionMember.equalMembers(ptd.allMembers(), th.allMembers(), this.memberValidator))
					{
						logger.trace("trying to create type handler for new type {}, typeId {}",ptd.type(), ptd.typeId());
						this.ensureTypeIdMapped(ptd, this.typeHandlerManager.ensureTypeHandler(ptd.type()));
					}
					else
					{
						logger.trace("trying to create legacy type handler for new type {}, typeId {}",ptd.type(), ptd.typeId());
						this.ensureTypeIdMapped(ptd, th);
					}
				}
			}
			else
			{
				logger.error("Failed to resolve new type {}", ptd.typeName());
				throw new ComExceptionRemoteClassNotFound(ptd.typeName());
			}
		}
	}
	
	private void ensureTypeIdMapped(
		final PersistenceTypeDefinition         typeDefinition,
		final PersistenceTypeHandler<Binary, ?> localHandler
	)
	{
		// the peer numbers its types independently: its type id must map to this type, or the
		// registration fails if the id belongs to another type. Unmapped, data would be read with that other type.
		final PersistenceTypeHandler<Binary, ?> mapped = this.typeHandlerManager.lookupTypeHandler(typeDefinition.typeId());
		if(mapped != null
			&& mapped.type() == localHandler.type()
			&& PersistenceTypeDescriptionMember.equalMembers(typeDefinition.allMembers(), mapped.allMembers(), this.memberValidator)
		)
		{
			return;
		}
		this.ensureLegacyTypeHandler(typeDefinition, localHandler);
	}
	
	private void ensureLegacyTypeHandler(
		final PersistenceTypeDefinition         typeDefinition,
		final PersistenceTypeHandler<Binary, ?> currentHandler
	)
	{
		// counted before the type id update, so a definition over the limit does not raise it
		if(this.typeHandlerManager.lookupTypeHandler(typeDefinition.typeId()) == null)
		{
			PersistenceForeignTypeImport.countTypeHandler(typeDefinition.typeName());
		}
		
		// ids below the current one are never assigned to local types again, only higher ones must be reserved
		if(typeDefinition.typeId() > this.typeHandlerManager.currentTypeId())
		{
			this.typeHandlerManager.updateCurrentHighestTypeId(typeDefinition.typeId());
		}
		
		// the current layout under the peer's type id is read by the current handler. The legacy mapping is
		// for changed layouts: a handler supplying legacy handlers supplies none for its current layout.
		if(PersistenceTypeDescriptionMember.equalMembers(typeDefinition.allMembers(), currentHandler.allMembers(), this.memberValidator))
		{
			this.typeHandlerManager.registerLegacyTypeHandler(
				PersistenceLegacyTypeHandlerWrapper.New(typeDefinition, currentHandler)
			);
		}
		else
		{
			this.typeHandlerManager.ensureLegacyTypeHandler(typeDefinition, currentHandler);
		}
	}
	
	@Override
	public Object processMessage(final Object messageObject)
	{
		final ComMessageNewType message = (ComMessageNewType)messageObject;
		return this.processMessage(message);
	}

	@Override
	public boolean continueReceiving()
	{
		return true;
	}
}
