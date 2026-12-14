package org.eclipse.serializer;

/*-
 * #%L
 * Eclipse Serializer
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
import org.eclipse.serializer.persistence.binary.exceptions.BinaryPersistenceExceptionTypeImportTypeNotFound;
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

/**
 * Import {@link PersistenceTypeDefinition} into the supplied
 * {@link PersistenceTypeHandlerManager}
 *
 */
public interface TypeDefinitionImporter
{
	public void importTypeDefinition(PersistenceTypeDefinition typeDefinition);
	
	void importTypeDefinitions(XGettingSequence<PersistenceTypeDefinition> typeDefinitions);

	public static class Default implements TypeDefinitionImporter
	{
		private final static Logger logger = Logging.getLogger(TypeDefinitionImporter.class);
		
		///////////////////////////////////////////////////////////////////////////
		// instance fields //
		////////////////////
		
		private final PersistenceTypeHandlerManager<Binary> typeHandlerManager;
		private final PersistenceTypeHandlerEnsurer<Binary> typeHandlerEnsurer;
		private final PersistenceForeignTypeImport          foreignTypeImport ;
		
		
		///////////////////////////////////////////////////////////////////////////
		// constructors //
		/////////////////
		
		public Default(
			final PersistenceTypeHandlerManager<Binary> typeHandlerManager,
			final PersistenceTypeHandlerEnsurer<Binary> typeHandlerEnsurer
		)
		{
			this(typeHandlerManager, typeHandlerEnsurer, PersistenceForeignTypeImport.New());
		}
		
		/**
		 * @param typeHandlerManager the type handler manager to import into.
		 * @param typeHandlerEnsurer the type handler ensurer of the type handler manager.
		 * @param foreignTypeImport  the import to run in, also used for parsing the received type information.
		 */
		public Default(
			final PersistenceTypeHandlerManager<Binary> typeHandlerManager,
			final PersistenceTypeHandlerEnsurer<Binary> typeHandlerEnsurer,
			final PersistenceForeignTypeImport          foreignTypeImport
		)
		{
			super();
			this.typeHandlerManager = typeHandlerManager;
			this.typeHandlerEnsurer = typeHandlerEnsurer;
			this.foreignTypeImport  = foreignTypeImport ;
		}


		///////////////////////////////////////////////////////////////////////////
		// methods //
		////////////
		
		@Override
		public void importTypeDefinition(final PersistenceTypeDefinition typeDefinition)
		{
			this.foreignTypeImport.run(() -> this.internalImportTypeDefinition(typeDefinition));
		}
		
		private void internalImportTypeDefinition(final PersistenceTypeDefinition typeDefinition)
		{
			if(typeDefinition.type() != null)
			{
				final PersistenceTypeHandler<Binary, ?> handler = this.typeHandlerManager.lookupTypeHandler(typeDefinition.type());
				
				if(handler != null)
				{
					if(PersistenceTypeDescriptionMember.equalMembers(typeDefinition.allMembers(), handler.allMembers(), this.memberValidator))
					{
						logger.trace("Handler for type {}, typeId {} already registered.", typeDefinition.type(), typeDefinition.typeId());
						this.ensureTypeIdMapped(typeDefinition, handler);
					}
					else
					{
						logger.trace("Trying to create legacy type handler for type {}, typeId {}.", typeDefinition.type(), typeDefinition.typeId());
						this.ensureTypeIdMapped(typeDefinition, handler);
					}
				}
				else
				{
					final PersistenceTypeHandler<Binary, ?> th = this.typeHandlerEnsurer.ensureTypeHandler(typeDefinition.type());

					if(PersistenceTypeDescriptionMember.equalMembers(typeDefinition.allMembers(), th.allMembers(), this.memberValidator))
					{
						logger.trace("Trying to create type handler for new type {}, typeId {}.", typeDefinition.type(), typeDefinition.typeId());
						this.ensureTypeIdMapped(
							typeDefinition,
							this.typeHandlerManager.ensureTypeHandler(typeDefinition.type())
						);
					}
					else
					{
						logger.trace("Trying to create legacy type handler for new type {}, typeId {}.", typeDefinition.type(), typeDefinition.typeId());
						this.ensureTypeIdMapped(typeDefinition, th);
					}
				}
				
			}
			else
			{
				logger.error("Failed to resolve new type {}.", typeDefinition.typeName());
				throw new BinaryPersistenceExceptionTypeImportTypeNotFound(typeDefinition.typeName());
			}
			
		}
		
		private void ensureTypeIdMapped(
			final PersistenceTypeDefinition         typeDefinition,
			final PersistenceTypeHandler<Binary, ?> localHandler
		)
		{
			// the sender numbers its types independently: its type id must map to this type, or the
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
			
			// the current layout under the sender's type id is read by the current handler. The legacy mapping is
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
		public void importTypeDefinitions(final XGettingSequence<PersistenceTypeDefinition> typeDefinitions)
		{
			for (final PersistenceTypeDefinition typeDefinition : typeDefinitions)
			{
				this.importTypeDefinition(typeDefinition);
			}
		}
							
		private final Equalator<PersistenceTypeDescriptionMember> memberValidator = (m1, m2) ->
		{
			if(m1 == null || m2 == null)
			{
				return false;
			}

			return m1.equalsStructure(m2);
		};
	}
}
