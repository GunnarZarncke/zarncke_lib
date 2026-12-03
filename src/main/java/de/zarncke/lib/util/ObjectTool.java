package de.zarncke.lib.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InvalidClassException;
import java.io.ObjectInputStream;
import java.io.ObjectStreamClass;
import java.io.ObjectOutputStream;
import java.io.Serializable;

import de.zarncke.lib.err.Warden;
import de.zarncke.lib.io.RegionInputStream;
import de.zarncke.lib.region.Region;
import de.zarncke.lib.region.RegionUtil;

/**
 * Operations on Objects by reflection and other Java magic.
 *
 * @author Gunnar Zarncke
 */
public final class ObjectTool {
	/**
	 * Upper bound for serialized data we are willing to deserialize.
	 * Hardcoded on purpose: 64 MiB is far above anything this library stores, but low enough that a corrupted or
	 * malicious length cannot make us read unbounded input. Raise it if legitimate data grows beyond this.
	 */
	public static final long MAX_DESERIALIZE_BYTES = 64L * 1024 * 1024;

	/**
	 * Package prefixes of classes that may be deserialized.
	 * Deliberately short: everything else (notably com.google.common.*, whose CompactHashMap/MapMakerInternalMap
	 * allocate attacker-controlled sizes in readObject) is rejected before its readObject can run.
	 */
	private static final String[] DESERIALIZE_ALLOWED_PREFIXES = { "de.zarncke.", "java.lang.", "java.util.",
			"java.math.", "java.time.", "org.joda.time." };

	/**
	 * Individual classes outside {@link #DESERIALIZE_ALLOWED_PREFIXES} that may be deserialized.
	 * Multimaps$CustomMultimap backs {@link de.zarncke.lib.struct.MapGraph}; its readObject only reads a supplier and a
	 * plain HashMap, so it does not share the allocation issue of the other Guava collections. Its superclasses appear
	 * in the stream too but have only transient fields.
	 */
	private static final java.util.Set<String> DESERIALIZE_ALLOWED_CLASSES = new java.util.HashSet<String>(
			java.util.Arrays.asList("com.google.common.collect.Multimaps$CustomMultimap",
					"com.google.common.collect.AbstractMapBasedMultimap", "com.google.common.collect.AbstractMultimap"));

	/**
	 * {@link ObjectInputStream} that only resolves classes from {@link #DESERIALIZE_ALLOWED_PREFIXES} (and arrays of
	 * them or of primitives) and refuses dynamic proxies.
	 */
	private static final class AllowlistObjectInputStream extends ObjectInputStream {
		AllowlistObjectInputStream(final InputStream in) throws IOException {
			super(in);
		}

		@Override
		protected Class<?> resolveClass(final ObjectStreamClass desc) throws IOException, ClassNotFoundException {
			String name = desc.getName();
			if (!isAllowed(name)) {
				throw new InvalidClassException(name, "class not allowed for deserialization");
			}
			return super.resolveClass(desc);
		}

		@Override
		protected Class<?> resolveProxyClass(final String[] interfaces) throws IOException {
			throw new InvalidClassException("proxy", "dynamic proxies not allowed for deserialization");
		}

		private static boolean isAllowed(final String className) {
			String name = className;
			// array class names: "[I", "[[Ljava.lang.String;"
			while (name.startsWith("[")) {
				name = name.substring(1);
			}
			if (name.length() == 1) {
				return true; // primitive component type
			}
			if (name.startsWith("L") && name.endsWith(";")) {
				name = name.substring(1, name.length() - 1);
			}
			if (DESERIALIZE_ALLOWED_CLASSES.contains(name)) {
				return true;
			}
			for (String prefix : DESERIALIZE_ALLOWED_PREFIXES) {
				if (name.startsWith(prefix)) {
					return true;
				}
			}
			return false;
		}
	}

	/**
	 * Creates an {@link ObjectInputStream} restricted to an allowlist of classes. Use this instead of
	 * <code>new ObjectInputStream(..)</code> whenever the data may not be fully trusted.
	 *
	 * @param in to read from, caller must ensure its size is at most {@link #MAX_DESERIALIZE_BYTES}
	 * @return restricted stream
	 * @throws IOException if the stream header cannot be read
	 */
	public static ObjectInputStream createRestrictedObjectInputStream(final InputStream in) throws IOException {
		return new AllowlistObjectInputStream(in);
	}

	/**
	 * @param size of serialized data
	 * @throws IllegalArgumentException if larger than {@link #MAX_DESERIALIZE_BYTES}
	 */
	public static void checkDeserializeSize(final long size) {
		if (size > MAX_DESERIALIZE_BYTES) {
			throw new IllegalArgumentException("Refusing to deserialize " + size + " bytes (limit "
					+ MAX_DESERIALIZE_BYTES + ")");
		}
	}

	/**
	 * {@link RuntimeException} for embedded serialization code.
	 */
	public static class NotSerializableException extends RuntimeException {
		private static final long serialVersionUID = 1L;

		public NotSerializableException(final String msg, final Throwable e) {
			super(msg, e);
		}
	}
	private ObjectTool() {
		//
	}

	public static final Object NULL = new Object();

	/**
	 * Returns {@link #NULL} instead of null.
	 * This violates the compilers generics contract! You will be caught by a {@link ClassCastException} earlier or later.
	 * You have been warned.
	 *
	 * @param <T> formal type of the
	 * @param object any object or null
	 * @return object or {@link #NULL} instead of null
	 */
	@SuppressWarnings("unchecked" /* very dangerous */)
	public static <T> T nullObjectInsteadOfNull(final T object) {
		return object == null ? (T) NULL : object;
	}

	/**
	 * Returns null instead of {@link #NULL}.
	 * This undoes {@link #nullObjectInsteadOfNull(Object)}.
	 *
	 * @param <T> formal type of the
	 * @param object any object or null or specifically {@link #NULL}
	 * @return object or null instead of {@link #NULL}
	 */
	public static <T> T nullInsteadOfNullObject(final T object) {
		return object == NULL ? null : object; // NOPMD intended
	}

	/**
	 * @param object to serialize, may be null
	 * @return bytes != null
	 */
	public static byte[] getSerializedBytes(final Serializable object) {
		// TODO COnsider serializing on demand (possibly optional) to save space.
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		try {
			ObjectOutputStream oos = new ObjectOutputStream(baos);
			oos.writeObject(object);
			oos.flush();
			oos.close();
		} catch (IOException e) {
			throw Warden.spot(new NotSerializableException("Serialization failed on " + object.getClass() + ":" + object, e));
		}
		return baos.toByteArray();
	}

	public static Region serialize(final Serializable object) {
		// TODO COnsider serializing on demand (possibly optional) to save space.
		return RegionUtil.asRegion(getSerializedBytes(object));
	}

	/**
	 * @param <T> type
	 * @param container yielding bytes
	 * @param expectedClass != null
	 * @return deserialized bytes of given type, may be null
	 * @throws ClassCastException if type not matching
	 */
	public static <T> T deserialize(final Region container, final Class<T> expectedClass) {
		Serializable res = deserialize(container);
		if (res == null || expectedClass.isInstance(res)) {
			@SuppressWarnings("unchecked")
			T t = (T) res;
			return t;
		}
		throw Warden.spot(new ClassCastException("Deserialized object " + res + " is not of expected type " + expectedClass));
	}

	public static Serializable deserialize(final Region container) {
		// TODO Consider adding a variant which checks that the object fully fills the region.
		checkDeserializeSize(container.length());
		final InputStream ris = new RegionInputStream(container);
		try {
			ObjectInputStream ois = createRestrictedObjectInputStream(ris);
			Object res = ois.readObject();
			ois.close();
			return (Serializable) res;
		} catch (IOException e) {
			throw Warden.spot(new RuntimeException("Deserialization (IO) failed on " + container, e));
		} catch (ClassNotFoundException e) {
			throw Warden.spot(new RuntimeException("Deserialization (class) failed on " + container, e));
		}
	}

	public static int estimateSize(final Serializable object) {
		try {
			return getSerializedBytes(object).length;
		} catch (Exception e) {
			Warden.disregard(e);
			return 64;
		}
	}

}
