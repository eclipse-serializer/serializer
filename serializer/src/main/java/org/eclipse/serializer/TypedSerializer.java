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

import static org.eclipse.serializer.util.X.notNull;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

import org.eclipse.serializer.Serializer.Default.SerializerStorer;
import org.eclipse.serializer.collections.types.XGettingSequence;
import org.eclipse.serializer.memory.XMemory;
import org.eclipse.serializer.persistence.binary.exceptions.BinaryPersistenceException;
import org.eclipse.serializer.persistence.binary.types.Binary;
import org.eclipse.serializer.persistence.binary.types.ChunksWrapper;
import org.eclipse.serializer.persistence.types.PersistenceForeignTypeImport;
import org.eclipse.serializer.persistence.types.PersistenceManager;
import org.eclipse.serializer.persistence.types.PersistenceTypeDefinition;
import org.eclipse.serializer.persistence.types.Storer;
import org.eclipse.serializer.util.X;
import org.eclipse.serializer.util.logging.Logging;
import org.slf4j.Logger;

/**
 * Convenient API layer to use the binary persistence functionality for a serializer
 * that includes type informations in the serialized data.
 * <p>
 * It is based on a {@link SerializerFoundation}, which can be configured to various needs.
 * <p>
 * Per default {@link Binary} and <code>byte[]</code> are supported as medium types.
 * <p>
 * The included type information can be configured by suppling a {@link SerializerTypeInfoStrategy}
 * using a {@link SerializerTypeInfoStrategyCreator} to the {@link SerializerFoundation}.
 * <p>
 * <b>Data from untrusted sources:</b> deserializing imports the type information the sender included. Without a
 * type filter, the sender decides which classes on the receiver's class path are initialized and instantiated,
 * and their {@code hashCode}, {@code equals} or {@code compareTo} methods may be called with field values the
 * sender chose. Data from a source that is not trusted requires a
 * {@link org.eclipse.serializer.persistence.types.PersistenceTypeFilter}, set on the foundation before the
 * serializer is created:
 * <pre>{@code
 * Serializer<byte[]> serializer = TypedSerializer.Bytes(
 *     SerializerFoundation.New().setTypeFilter(
 *         PersistenceTypeFilter.New(ObjectInputFilter.Config.createFilter("com.example.dto.*;!*"))
 *     )
 * );
 * }</pre>
 * With or without a filter, received type information is bounded:
 * <ul>
 * <li>type ids must lie in a range far below the type id bound, see
 * {@link org.eclipse.serializer.persistence.types.Persistence#validateForeignTypeId(long)},</li>
 * <li>the nesting depth of type definitions is bounded,</li>
 * <li>the type handlers one serializer instance creates for received type information are bounded, see
 * {@link org.eclipse.serializer.persistence.types.Persistence#maximumForeignTypeHandlerCount()},</li>
 * <li>the distinct received type names are bounded for the whole JVM, see
 * {@link org.eclipse.serializer.persistence.types.Persistence#maximumForeignTypeNameCount()}.</li>
 * </ul>
 * Every sender assigns its type ids independently. Type information using a type id that the receiver already
 * uses for another type is rejected, so an instance receiving from several senders fails rather than reading data
 * with the wrong type. One instance should receive from one sender, or from senders that share their type ids.
 * Importing type information raises the receiver's type id counter to the highest received type id, so type ids the
 * receiver assigns to its own new types afterwards may lie outside the range other peers accept.
 *
 * @param <M> the medium type
 */
public interface TypedSerializer<M> extends Serializer<M>
{
	/**
	 * Create a new TypedSerializer instance using the default configuration.
	 * The serialized data is supplied as microstream {@link Binary}.
	 * The serializer will include the whole set of current type information
	 * in every serialized Binary.
	 * 
	 * @return A new TypedSerializer instance.
	 */
	public static Serializer<Binary> Binary()
	{
		return Binary(SerializerFoundation.New());
	}
	
	/**
	 * Create a new TypedSerializer instance based upon the supplied
	 * {@link SerializerFoundation}.
	 * The serialized data is supplied as byte array.
	 * The serializer will include the whole set of current type information
	 * in every serialized Binary.
	 * 
	 * @param foundation the foundation to base the serializer on
	 * @return A new TypedSerializer instance.
	 */
	public static Serializer<Binary> Binary(final SerializerFoundation<?> foundation)
	{
		return New(
			foundation         ,
			Function.identity(),
			Function.identity()
		);
	}
	
	/**
	 * Create a new TypedSerializer instance using the default configuration.
	 * The serialized data is supplied as byte array.
	 * The serializer will include the whole set of current type information
	 * in every serialized byte array.
	 * 
	 * @return A new TypedSerializer instance.
	 */
	public static Serializer<byte[]> Bytes()
	{
		return Bytes(SerializerFoundation.New());
	}
	
	/**
	 * Create a new TypedSerializer instance based upon the supplied
	 * {@link SerializerFoundation}.
	 * The serialized data is supplied as byte array.
	 * The serializer will include the whole set of current type information
	 * in every serialized byte array.
	 * 
	 * @param foundation {@link SerializerFoundation} used to configure the serializer instance.
	 * @return A new TypedSerializer instance.
	 */
	public static Serializer<byte[]> Bytes(final SerializerFoundation<?> foundation)
	{
		return New(
			foundation      ,
			Static::toBytes ,
			Static::toBinary
		);
	}
	
	public static <M> Serializer<M> New(
		final Function<Binary, M> toMedium,
		final Function<M, Binary> toBinary
	)
	{
		return New(
			SerializerFoundation.New(),
			toMedium                  ,
			toBinary
		);
	}
		
	public static <M> Serializer<M> New(
		final SerializerFoundation<?> foundation,
		final Function<Binary, M>     toMedium  ,
		final Function<M, Binary>     toBinary
	)
	{
		return new TypedSerializer.Default<>(
			notNull(foundation),
			notNull(toMedium  ),
			notNull(toBinary  )
		);
	}
	
	
	public final static class Static
	{
		public static byte[] toBytes(final Binary binary)
		{
			int overallLength = 0;
			for(final ByteBuffer source : binary.buffers())
			{
				overallLength += source.remaining() + XMemory.byteSize_int();
			}
			
			final byte[] bytes = new byte[overallLength];
			int pos = 0;
			for(final ByteBuffer source : binary.buffers())
			{
				final int length                = source.remaining();
				final int currentSourcePosition = source.position();
				
				XMemory.set_intInBytes(bytes, pos, length);
				pos += XMemory.byteSize_int();
				source.get(bytes, pos, length);
				pos += length;
							
				source.position(currentSourcePosition);
			}
			return bytes;
		}
				
		public static Binary toBinary(final byte[] bytes)
		{
			//first byte has the source byte order coded: 0 = LITTLE_ENDIAN, otherwise BIG_ENDIAN
			final byte b = bytes[XMemory.byteSize_int()];
			final ByteOrder byteOrder = b == 0x0 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN;
			
			final ByteBuffer bb = ByteBuffer.wrap(bytes).order(byteOrder);
			final List<ByteBuffer> buffers = new ArrayList<>();
						
			while(bb.hasRemaining()) {
				final int contentSize = bb.getInt();
				// checked before allocating: the size comes from the payload
				if(contentSize < 0 || contentSize > bb.remaining())
				{
					throw new BinaryPersistenceException(
						"Invalid chunk size " + contentSize + ", remaining bytes: " + bb.remaining()
					);
				}
				final ByteBuffer contentBuffer = XMemory.allocateDirectNative(contentSize);
				contentBuffer.put(bytes, bb.position(), contentSize);
				bb.position(bb.position() + contentSize);
				buffers.add(contentBuffer);
			}

			return ChunksWrapper.New(buffers.toArray(new ByteBuffer[0]));
		}
		
		/**
		 * Dummy constructor to prevent instantiation of this static-only utility class.
		 *
		 * @throws UnsupportedOperationException when called
		 */
		private Static()
		{
			// static only
			throw new UnsupportedOperationException();
		}
	}

		
	public static class Default<M> implements TypedSerializer<M>
	{
		private static class TypeInfoCache
		{
			private final ByteBuffer[] cachedTypeInfoBuffers;
			private final long lastTypeInfoTimeStamp;
			
			public TypeInfoCache(final ByteBuffer[] cachedTypeInfoBuffers, final long lastTypeInfoTimeStamp)
			{
				super();
				this.cachedTypeInfoBuffers = cachedTypeInfoBuffers;
				this.lastTypeInfoTimeStamp = lastTypeInfoTimeStamp;
			}

			public ByteBuffer[] getCachedTypeInfoBuffers()
			{
				return this.cachedTypeInfoBuffers;
			}

			public long getLastTypeInfoTimeStamp()
			{
				return this.lastTypeInfoTimeStamp;
			}
		}
		
		
		private final static Logger logger = Logging.getLogger(TypedSerializer.class);
		
		private final SerializerFoundation<?>         foundation                 ;
		private final Function<Binary, M>             toMedium                   ;
		private final Function<M, Binary>             toBinary                   ;
		private PersistenceManager<Binary>            persistenceManager         ;
		private Storer                                storer                     ;
		private Binary                                input                      ;
		private Binary                                output                     ;
		private TypeDefinitionBuilder                 typeDefintionBuilder       ;
		private TypeDefinitionImporter                typeDefinitionImporter     ;
		private PersistenceForeignTypeImport          foreignTypeImport          ;
		private SerializerTypeInfoStrategy			  typeInfoStrategy           ;
		private TypeInfoCache                         typeInfoCache              ;
		private byte[]                                lastImportedTypeInfo       ;
				
				
		Default(
			final SerializerFoundation<?> foundation,
			final Function<Binary, M>     toMedium  ,
			final Function<M, Binary>     toBinary
		)
		{
			super();
			this.foundation = foundation;
			this.toMedium   = toMedium  ;
			this.toBinary   = toBinary  ;
			this.initialize();
		}
		
		@Override
		public synchronized M serialize(final Object object)
		{
			//serialize data
			this.storeAndCommit(object);
			final ByteBuffer[] dataBuffers = this.output.buffers();
			
			final ByteBuffer[] typeInfoBuffers = this.updateTypeInfo();
						
			final ByteBuffer headerBuffer = XMemory.allocateDirectNative(
				XMemory.byteSize_byte() +
				XMemory.byteSize_int() +
				XMemory.byteSize_long());
			
			//set byteOrder as first byte in the output
			headerBuffer.put((byte)(XMemory.nativeByteOrder() == ByteOrder.LITTLE_ENDIAN ? 0 : 1));
			headerBuffer.putInt(typeInfoBuffers.length);
			headerBuffer.putLong(this.typeInfoCache.getLastTypeInfoTimeStamp());
			headerBuffer.rewind();
			
			//preparer output buffers
			final ByteBuffer[] buffers = new ByteBuffer[1 + dataBuffers.length + typeInfoBuffers.length];
		
			buffers[0] = headerBuffer;
			System.arraycopy(typeInfoBuffers, 0, buffers, 1                        , typeInfoBuffers.length);
			System.arraycopy(dataBuffers,     0, buffers, 1+ typeInfoBuffers.length, dataBuffers.length);
						
			if(this.typeInfoStrategy.includeOnce())
			{
				this.typeInfoCache = new TypeInfoCache(new ByteBuffer[0], 0);
			}
			
			return this.toMedium.apply(ChunksWrapper.New(buffers));
		}
		
		private void storeAndCommit(final Object object)
		{
			try
			{
				this.storer.store(object);
				this.storer.commit();
			}
			catch(final Throwable t)
			{
				// the internal storer would carry the partial graph into the next serialize() call
				this.storer.clear();
				throw t;
			}
		}

		private ByteBuffer[] updateTypeInfo()
		{
			if(this.typeInfoStrategy.hasUpdate() || this.typeInfoCache == null)
			{
				this.storeAndCommit(this.typeInfoStrategy.get());
				this.typeInfoCache = new TypeInfoCache(
					this.output.buffers(),
					System.nanoTime());
			}
			
			return this.typeInfoCache.getCachedTypeInfoBuffers();
		}

		@SuppressWarnings("unchecked")
		@Override
		public synchronized <T> T deserialize(final M data)
		{
			final Binary in = this.toBinary.apply(data);
			
			//skip byteOder byte, not needed here
			in.buffers()[0].position(XMemory.byteSize_byte());
			final int typeInfoCount = in.buffers()[0].getInt();
			
			// The time stamp in the header does not identify type information: senders choose it independently,
			// so another sender may use the same one. Only identical type information is skipped.
			if(typeInfoCount > 0 && !this.isLastImportedTypeInfo(in.buffers(), 1, typeInfoCount + 1))
			{
				logger.debug("importing type information from input");
				
				final byte[] typeInfoBytes = copyContent(in.buffers(), 1, typeInfoCount + 1);
				this.input = ChunksWrapper.New(Arrays.copyOfRange(in.buffers(), 1, typeInfoCount + 1));
				final SerializerTypeInfo typeInfo = (SerializerTypeInfo)this.persistenceManager.get();
							
				// parsing resolves the received type names
				this.foreignTypeImport.run(() ->
				{
					for(final String type : typeInfo.getSerializedTypes())
					{
						final XGettingSequence<PersistenceTypeDefinition> typeDefs = this.typeDefintionBuilder.buildTypeDefinitions(type);
						this.typeDefinitionImporter.importTypeDefinitions(typeDefs);
					}
				});
				
				this.lastImportedTypeInfo = typeInfoBytes;
			}
			
			this.input = ChunksWrapper.New(Arrays.copyOfRange(in.buffers(), typeInfoCount + 1, in.buffers().length));
			final T content = (T)this.persistenceManager.get();
			
			return content;
		}
		
		// a chunk's content is the range before its limit, as the loader reads it
		private boolean isLastImportedTypeInfo(final ByteBuffer[] buffers, final int from, final int bound)
		{
			final byte[] last = this.lastImportedTypeInfo;
			if(last == null)
			{
				return false;
			}
			
			long length = 0;
			for(int i = from; i < bound; i++)
			{
				length += buffers[i].limit();
			}
			if(length != last.length)
			{
				return false;
			}
			
			int offset = 0;
			for(int i = from; i < bound; i++)
			{
				final int count = buffers[i].limit();
				if(!buffers[i].duplicate().position(0).equals(ByteBuffer.wrap(last, offset, count)))
				{
					return false;
				}
				offset += count;
			}
			
			return true;
		}
		
		private static byte[] copyContent(final ByteBuffer[] buffers, final int from, final int bound)
		{
			int length = 0;
			for(int i = from; i < bound; i++)
			{
				length = Math.addExact(length, buffers[i].limit());
			}
			
			final byte[] bytes = new byte[length];
			int offset = 0;
			for(int i = from; i < bound; i++)
			{
				final ByteBuffer source = buffers[i].duplicate().position(0);
				final int        count  = source.remaining();
				source.get(bytes, offset, count);
				offset += count;
			}
			
			return bytes;
		}
		
		@Override
		public synchronized void close()
		{
			if(this.persistenceManager != null)
			{
				this.persistenceManager.objectRegistry().truncateAll();
				this.persistenceManager.close();
				this.persistenceManager = null;
				this.input              = null;
				this.output             = null;
			}
		}
		
		@Override
		public String exportTypeDictionary()
		{
			return this.foundation.getTypeDictionaryAssembler()
				.assemble(this.persistenceManager.typeDictionary());
		}
		
		private void initialize()
		{
			if(this.persistenceManager == null)
			{
				final Source source = ()   -> X.Constant(this.input);
				final Target target = data -> this.output = data    ;
								
				this.foundation.registerEntityType(SerializerTypeInfo.class);
				this.persistenceManager = this.foundation
					.setPersistenceSource(source)
					.setPersistenceTarget(target)
					.createPersistenceManager()
				;
				this.storer             = this.persistenceManager.createStorer(
					new SerializerStorer.Creator(this.foundation.isByteOrderMismatch())
				);
				
				this.typeDefintionBuilder = new TypeDefinitionBuilder.Default(
					this.foundation.getTypeDictionaryParser(),
					this.foundation.getTypeDefinitionCreator(),
					this.foundation.getTypeDescriptionResolverProvider()
				);
				
				this.foreignTypeImport      = PersistenceForeignTypeImport.New();
				this.typeDefinitionImporter = new TypeDefinitionImporter.Default(
					this.foundation.getTypeHandlerManager(),
					this.foundation.getTypeHandlerEnsurer(),
					this.foreignTypeImport
				);
			}
			else
			{
				this.persistenceManager.objectRegistry().truncateAll();
			}
					
			this.typeInfoStrategy = this.foundation.getSerializerTypeInfoStrategyCreator().create(this.persistenceManager);
		}
				
	}
	
}
