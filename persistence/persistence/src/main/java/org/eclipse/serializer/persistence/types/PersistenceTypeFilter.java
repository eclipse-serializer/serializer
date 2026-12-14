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

import static org.eclipse.serializer.util.X.notNull;

import java.io.ObjectInputFilter;

/**
 * Decides which classes named in type information received from another process may be initialized and
 * instantiated: type information included in a {@code TypedSerializer} payload or sent by the peer of a dynamic
 * communication ({@code ComBinaryDynamic}).
 * <p>
 * <b>Filtering is opt-in</b>, see {@link PersistenceFoundation#setTypeFilter(PersistenceTypeFilter)}. Without a
 * filter, the sender of type information decides which classes on the receiver's class path are initialized and
 * instantiated. Instances are created without calling a constructor and get the field values the sender chose.
 * Their {@code hashCode}, {@code equals} or {@code compareTo} methods are called when hash-based or sorted
 * collections are rebuilt. Type information from a source that is not trusted therefore requires a filter.
 * <p>
 * With a filter set, a class is accepted if the receiver already knows it or the filter accepts it. Known are
 * built-in types, types with a custom type handler and types the receiver already has a type handler for, e.g.
 * registered entity types. Array types are decided by their element type. The field types of an accepted class
 * must be accepted, too, otherwise its import fails.
 * <p>
 * Known types cannot be rejected by a filter, and some of them act on the values the sender chose. For example, a
 * {@link java.net.URL} in a hash-based collection makes the receiver resolve the URL's host name when the
 * collection is rebuilt, as {@link java.net.URL#hashCode()} does. A filter does not prevent such lookups.
 * <p>
 * Named classes are loaded without being initialized, and initialized only if accepted. Type information
 * defining a class that is not accepted is rejected with
 * {@link org.eclipse.serializer.persistence.exceptions.PersistenceExceptionTypeNotAllowed}. Interfaces and abstract
 * classes other than enums are never instantiated and are not rejected, unless they declare a static method
 * providing a type handler: such a method is only called for accepted classes. Classes named only as declaring
 * classes stay uninitialized.
 * <p>
 * The JVM-wide serialization filter ({@code jdk.serialFilter}) is not applied. To use it, adapt it with
 * {@link #New(ObjectInputFilter)}.
 */
@FunctionalInterface
public interface PersistenceTypeFilter
{
	/**
	 * @param type a loaded, not yet initialized class that is neither an array nor primitive.
	 *
	 * @return whether the type may be initialized and instantiated.
	 */
	public boolean isAllowed(Class<?> type);



	/**
	 * Adapts a JEP 290 {@link ObjectInputFilter}, e.g. a pattern based filter from
	 * {@link ObjectInputFilter.Config#createFilter(String)}. Only {@link ObjectInputFilter.Status#ALLOWED}
	 * accepts a type; {@link ObjectInputFilter.Status#REJECTED} and {@link ObjectInputFilter.Status#UNDECIDED}
	 * reject it.
	 *
	 * @param filter the filter to adapt.
	 *
	 * @return a type filter deciding by the passed filter.
	 */
	public static PersistenceTypeFilter New(final ObjectInputFilter filter)
	{
		return new PersistenceTypeFilter.ObjectInputFilterAdapter(
			notNull(filter)
		);
	}

	public final class ObjectInputFilterAdapter implements PersistenceTypeFilter
	{
		///////////////////////////////////////////////////////////////////////////
		// instance fields //
		////////////////////

		private final ObjectInputFilter filter;



		///////////////////////////////////////////////////////////////////////////
		// constructors //
		/////////////////

		ObjectInputFilterAdapter(final ObjectInputFilter filter)
		{
			super();
			this.filter = filter;
		}



		///////////////////////////////////////////////////////////////////////////
		// methods //
		////////////

		@Override
		public boolean isAllowed(final Class<?> type)
		{
			return this.filter.checkInput(new ClassInfo(type)) == ObjectInputFilter.Status.ALLOWED;
		}

	}

	// only the class is known: no stream, so no array length, depth, references or bytes to limit
	final class ClassInfo implements ObjectInputFilter.FilterInfo
	{
		///////////////////////////////////////////////////////////////////////////
		// instance fields //
		////////////////////

		private final Class<?> type;



		///////////////////////////////////////////////////////////////////////////
		// constructors //
		/////////////////

		ClassInfo(final Class<?> type)
		{
			super();
			this.type = type;
		}



		///////////////////////////////////////////////////////////////////////////
		// methods //
		////////////

		@Override
		public Class<?> serialClass()
		{
			return this.type;
		}

		@Override
		public long arrayLength()
		{
			return -1;
		}

		@Override
		public long depth()
		{
			return 0;
		}

		@Override
		public long references()
		{
			return 0;
		}

		@Override
		public long streamBytes()
		{
			return 0;
		}

	}

}
