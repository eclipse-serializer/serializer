package org.eclipse.serializer.persistence.types;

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

import static org.eclipse.serializer.math.XMath.positive;

import org.eclipse.serializer.persistence.exceptions.PersistenceExceptionTypeHandlerLimit;
import org.eclipse.serializer.persistence.exceptions.PersistenceExceptionTypeNameLimit;

import java.util.HashSet;

/**
 * Runs the import of type information received from another process. While it runs, on the running thread:
 * <ul>
 * <li>a type handler ensurer with a type filter creates handlers only for accepted types (and never instantiated
 * ones), also for the field types of an imported type. Creating a handler initializes the type and makes it
 * known, so later received type information would be accepted.</li>
 * <li>the number of type handlers created, legacy type handlers included, is bounded, as type handlers are never
 * removed. The bound spans all imports run by one instance.</li>
 * <li>the distinct type names resolved are bounded for the whole JVM, as the class loader keeps state for every
 * name it is asked for.</li>
 * </ul>
 */
public interface PersistenceForeignTypeImport
{
	/**
	 * Runs {@code importLogic} as an import of received type information.
	 *
	 * @param importLogic the logic creating type handlers for received type information.
	 *
	 * @throws PersistenceExceptionTypeHandlerLimit if the import exceeds the type handler limit.
	 */
	public void run(Runnable importLogic) throws PersistenceExceptionTypeHandlerLimit;



	/**
	 * @return whether the current thread imports received type information.
	 */
	public static boolean isActive()
	{
		return Default.CURRENT.get() != null;
	}

	/**
	 * Counts a type handler about to be created for {@code typeName} against the limit of the import running on the
	 * current thread, if any.
	 *
	 * @param typeName the name of the handled type.
	 *
	 * @throws PersistenceExceptionTypeHandlerLimit if the limit is reached.
	 */
	public static void countTypeHandler(final String typeName) throws PersistenceExceptionTypeHandlerLimit
	{
		final Default current = Default.CURRENT.get();
		if(current != null)
		{
			current.countTypeHandler(typeName);
		}
	}

	/**
	 * Counts {@code typeName}, about to be resolved, against the JVM-wide limit of type names resolved for received
	 * type information, if the current thread imports such information.
	 *
	 * @param typeName the type name to be resolved.
	 *
	 * @throws PersistenceExceptionTypeNameLimit if the limit is reached.
	 */
	public static void countTypeName(final String typeName) throws PersistenceExceptionTypeNameLimit
	{
		if(isActive())
		{
			Default.countTypeName(typeName);
		}
	}

	/**
	 * @return a new import bounded by {@link Persistence#maximumForeignTypeHandlerCount()}.
	 */
	public static PersistenceForeignTypeImport New()
	{
		return New(Persistence.maximumForeignTypeHandlerCount());
	}

	/**
	 * @param typeHandlerLimit the maximum number of type handlers created by all imports of the new instance.
	 *
	 * @return a new import.
	 */
	public static PersistenceForeignTypeImport New(final int typeHandlerLimit)
	{
		return new Default(positive(typeHandlerLimit));
	}

	public final class Default implements PersistenceForeignTypeImport
	{
		///////////////////////////////////////////////////////////////////////////
		// static fields //
		//////////////////

		static final ThreadLocal<Default> CURRENT = new ThreadLocal<>();

		// guarded by itself, compared by equality: the parser creates a new String for every name.
		// HashSet keeps names with equal hash codes in a tree, so chosen names cannot make lookups linear.
		private static final HashSet<String> TYPE_NAMES = new HashSet<>();
		private static       long            typeNameChars;



		///////////////////////////////////////////////////////////////////////
		// static methods //
		///////////////////

		static void countTypeName(final String typeName)
		{
			synchronized(TYPE_NAMES)
			{
				if(TYPE_NAMES.contains(typeName))
				{
					return;
				}
				if(TYPE_NAMES.size() >= Persistence.maximumForeignTypeNameCount()
					|| typeNameChars + typeName.length() > Persistence.maximumForeignTypeNameCharCount()
				)
				{
					throw new PersistenceExceptionTypeNameLimit(typeName);
				}
				TYPE_NAMES.add(typeName);
				typeNameChars += typeName.length();
			}
		}



		///////////////////////////////////////////////////////////////////////////
		// instance fields //
		////////////////////

		private final int typeHandlerLimit;
		private       int typeHandlerCount;



		///////////////////////////////////////////////////////////////////////////
		// constructors //
		/////////////////

		Default(final int typeHandlerLimit)
		{
			super();
			this.typeHandlerLimit = typeHandlerLimit;
		}



		///////////////////////////////////////////////////////////////////////////
		// declared methods //
		/////////////////////

		void countTypeHandler(final String typeName)
		{
			if(this.typeHandlerCount >= this.typeHandlerLimit)
			{
				throw new PersistenceExceptionTypeHandlerLimit(this.typeHandlerLimit, typeName);
			}
			this.typeHandlerCount++;
		}



		///////////////////////////////////////////////////////////////////////////
		// override methods //
		/////////////////////

		@Override
		public synchronized void run(final Runnable importLogic)
		{
			final Default outer = CURRENT.get();
			CURRENT.set(this);
			try
			{
				importLogic.run();
			}
			finally
			{
				if(outer == null)
				{
					CURRENT.remove();
				}
				else
				{
					CURRENT.set(outer);
				}
			}
		}

	}

}
