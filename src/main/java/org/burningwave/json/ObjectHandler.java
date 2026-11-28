/*
 * This file is part of Burningwave JSON.
 *
 * Author: Roberto Gentili
 *
 * Hosted at: https://github.com/burningwave/json
 *
 * --
 *
 * The MIT License (MIT)
 *
 * Copyright (c) 2023 Roberto Gentili
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
 * documentation files (the "Software"), to deal in the Software without restriction, including without
 * limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of
 * the Software, and to permit persons to whom the Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or substantial
 * portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT
 * LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO
 * EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN
 * AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE
 * OR OTHER DEALINGS IN THE SOFTWARE.
 */
package org.burningwave.json;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.burningwave.Classes;
import org.burningwave.TerminateIterationException;
import org.burningwave.Throwables;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * A node of a JSON object, with its path, and the starting point of the searches of the nodes within it:
 * {@link #newFinder()} finds their handlers, {@link #newValueFinder()} their values and
 * {@link #newValueFinderAndConverter(Class)} their values converted into a class. The searches visit the raw values
 * ({@link #getRawValue()}): an object of a class given to {@link #create(ObjectMapper, Object)} is converted by the
 * object mapper into a tree of maps, lists and values, while the value of a node ({@link #getValue()}) is the
 * corresponding object in the original object:
 * <pre>{@code
 * ObjectHandler objectHandler = Facade.create().newObjectHandler(inputStream, Root.class);
 * ObjectHandler sportHandler = objectHandler.newFinder().findFirstForPathEndsWith("sport");
 * String path = sportHandler.getPath();
 * Sport sport = sportHandler.getValue();
 * }</pre>
 */
@SuppressWarnings("unchecked")
public class ObjectHandler  {

	private final static Pattern INDEXES_SEARCHER_FOR_INDEXED_FIELD;

	private static Function<ObjectHandler, Object> valueRetriever;
	static {
		try {
			if ((boolean)Configuration.freezeAndGet().get(Configuration.Key.REFLECTION_ENABLED)) {
				valueRetriever = buildValueRetriever(org.burningwave.reflection.FieldAccessor.INSTANCE);
			}
		} catch (Throwable exc) {

		} finally {
			if (valueRetriever == null) {
				valueRetriever = buildAlwaysNullVaueIfNotValorizedRetriever();
			}
		}
		INDEXES_SEARCHER_FOR_INDEXED_FIELD = Pattern.compile("\\[(.*?)\\]");
	}

	static Function<ObjectHandler, Object> buildValueRetriever(
		org.burningwave.reflection.FieldAccessor fieldAccessor
	) {
		return objectHandler -> {
			Object value = objectHandler.rootHandler.getValue();
			for (String pathSegment : objectHandler.removeRootPrefix(objectHandler.path).split("\\.")) {
				if (value == null) {
					break;
				}
				if (value instanceof Map) {
					Matcher matcher = INDEXES_SEARCHER_FOR_INDEXED_FIELD.matcher(pathSegment);
					String index = "";
					if (matcher.find()) {
						index = matcher.group(0);
					}
					if (!index.isEmpty()) {
						pathSegment = pathSegment.replace(index, "");
					}
					pathSegment = "[" + pathSegment + "]" + index;
				}
				try {
					value = fieldAccessor.get(value, pathSegment);
				} catch (IndexOutOfBoundsException exc) {
					value = null;
					break;
				}
			}
			return value;
		};
	}

	static Function<ObjectHandler, Object> buildAlwaysNullVaueIfNotValorizedRetriever() {
		return objectHandler ->
			objectHandler.rootHandler.rawValue == objectHandler.rootHandler.getValue() ?
				objectHandler.rawValue : null;
	}

	final ObjectMapper objectMapper;
	final ObjectHandler rootHandler;
	final String path;
	Supplier<Object> valueSupplier;
	final Object rawValue;

	ObjectHandler (
		ObjectMapper objectMapper,
		String path,
		ObjectHandler masterObjectHandler,
		Object convertedValue,
		Object originalValue
	) {
		this.objectMapper = objectMapper;
		this.path = path;
		if (masterObjectHandler == null && Path.Segment.root.equals(path)) {
			this.rootHandler = this;
		} else {
			this.rootHandler = masterObjectHandler;
		}
		this.rawValue = convertedValue;
		if (originalValue != null) {
			this.valueSupplier = () -> originalValue;
		} else {
			this.valueSupplier = () -> valueRetriever.apply(this);
		}
	}

	/**
	 * Creates the handler of the root of a JSON object. An object of a class, or a collection whose first element is
	 * not a map, is converted by the object mapper into a map, or a list, which is the raw value of the root; a map, a
	 * collection whose first element is a map, and a simple value such as a string or a number are the raw value as
	 * they are.
	 *
	 * @param objectMapper the object mapper
	 * @param jsonObject the JSON object
	 * @return the handler of the root
	 */
	public static ObjectHandler create(
		ObjectMapper objectMapper,
		Object jsonObject
	) {
		if (isConvertible(jsonObject)) {
			if (jsonObject instanceof Collection) {
				return new ObjectHandler(
					objectMapper,
					Path.Segment.root,
					null,
					objectMapper.convertValue(jsonObject, new TypeReference<List<Object>>(){}),
					jsonObject
				);
			} else {
				return new ObjectHandler(
					objectMapper,
					Path.Segment.root,
					null,
					objectMapper.convertValue(jsonObject, new TypeReference<Map<String, Object>>(){}),
					jsonObject
				);
			}
		}
		return new ObjectHandler(objectMapper, Path.Segment.root, null, jsonObject, jsonObject);
	}

	static boolean isConvertible(Object jsonObject) {
		return !(
			Classes.INSTANCE.isPrimitive(jsonObject) ||
			jsonObject instanceof Map ||
			(jsonObject instanceof Collection && ((Collection<?>)jsonObject).stream().findFirst().map(Map.class::isInstance).orElseGet(() -> false))
		);
	}

	/**
	 * Creates a finder of the handlers of the nodes within this node, this node included.
	 *
	 * @return the finder
	 */
	public Finder newFinder() {
		return new Finder(this);
	}

	/**
	 * Creates a finder of the values of the nodes within this node, this node included: the value of a node is the one
	 * returned by {@link #getValueOrRawValue()}.
	 *
	 * @return the finder
	 */
	public ValueFinder newValueFinder() {
		return new ValueFinder(this);
	}

	/**
	 * Creates a finder of the values of the nodes within this node, this node included, converted into a class by the
	 * object mapper ({@link #convert(Class)}).
	 *
	 * @param outputClass the class
	 * @return the finder
	 */
	public ValueFinderAndConverter newValueFinderAndConverter(Class<?> outputClass) {
		return new ValueFinderAndConverter(this, outputClass);
	}

	/**
	 * Visits a tree of maps, lists and values from this node, depth first, and returns the conversion of the first node
	 * that has a raw value that is not {@code null} and whose handler satisfies a filter.
	 *
	 * @param <O> the type of the result
	 * @param jSonObject the raw value of this node
	 * @param filter the filter of the handlers
	 * @param converter the conversion of the handler found
	 * @return the result, or {@code null} if no node is found
	 */
	protected <O> O findFirst(
		Object jSonObject,
		Predicate<ObjectHandler> filter,
		Function<ObjectHandler, O> converter
	) {
		List<O> collector = new ArrayList<>();
		try {
			findValues(
				isRoot() ?
					Path.Segment.root : "",
				jSonObject,
				objectHandler -> {
					boolean testResult = objectHandler.rawValue != null && filter.test(objectHandler);
					return new AbstractMap.SimpleEntry<>(testResult, testResult ? TerminateIterationException.INSTANCE : null);
				},
				converter,
				collector
			);
		} catch (TerminateIterationException exc) {

		}
		return collector.stream().findFirst().orElseGet(() -> null);
	}

	/**
	 * Visits a tree of maps, lists and values from this node, depth first, and returns the conversions of all the nodes
	 * whose handlers satisfy a filter, in the order of the visit.
	 *
	 * @param <O> the type of the results
	 * @param jSonObject the raw value of this node
	 * @param filter the filter of the handlers
	 * @param converter the conversion of the handlers found
	 * @return the results
	 */
	protected <O> List<O> find(
		Object jSonObject,
		Predicate<ObjectHandler> filter,
		Function<ObjectHandler, O> converter
	) {
		List<O> collector = new ArrayList<>();
		findValues(
			isRoot() ?
				Path.Segment.root : "",
			jSonObject,
			objectHandler ->
				new AbstractMap.SimpleEntry<>(filter.test(objectHandler), null),
			converter,
			collector
		);
		return collector;
	}

	/**
	 * Visits a node and its descendants: a map visits its entries, a collection its elements, and any other value only
	 * itself. For each node, the filter tells whether to collect the conversion of its handler and returns the
	 * exception, if any, that ends the visit.
	 *
	 * @param <I> the type of the elements of the collections
	 * @param <O> the type of the results
	 * @param path the path of the node, relative to this handler
	 * @param jSonObject the raw value of the node
	 * @param filter the filter, which returns whether to collect the node and the exception that ends the visit, or
	 * {@code null}
	 * @param converter the conversion of the handlers collected
	 * @param collector the collection of the results
	 */
	protected <I, O> void findValues(
		String path,
		Object jSonObject,
		Function<ObjectHandler, Map.Entry<Boolean, TerminateIterationException>> filter,
		Function<ObjectHandler, O> converter,
		Collection<O> collector
	) {
		if (jSonObject instanceof Map) {
			findValues(
				path,
				(Map<String, Object>)jSonObject,
				filter,
				converter,
				collector
			);
		} else if (jSonObject instanceof Collection) {
			findValues(
				path,
				(Collection<I>)jSonObject,
				filter,
				converter,
				collector
			);
		} else {
			checkAndCollectValue(
				path,
				jSonObject,
				filter,
				converter,
				collector
			);
		}
	}

	/**
	 * Visits a map and its descendants: the map itself, then the value of each entry, whose path is the path of the map
	 * followed by the key.
	 *
	 * @param <O> the type of the results
	 * @param path the path of the map, relative to this handler
	 * @param jSonObject the map
	 * @param filter the filter, which returns whether to collect the node and the exception that ends the visit, or
	 * {@code null}
	 * @param converter the conversion of the handlers collected
	 * @param collector the collection of the results
	 */
	protected <O> void findValues(
		String path,
		Map<String, Object> jSonObject,
		Function<ObjectHandler, Map.Entry<Boolean, TerminateIterationException>> filter,
		Function<ObjectHandler, O> converter,
		Collection<O> collector
	) {
		checkAndCollectValue(path, jSonObject, filter, converter, collector);
		for (Map.Entry<String, Object> nameAndValue : jSonObject.entrySet()) {
			String iteratedPath = (!path.isEmpty() ?
				path + "." :
				path
			) + nameAndValue.getKey();
			findValues(
				iteratedPath,
				nameAndValue.getValue(),
				filter,
				converter,
				collector
			);
		}
	}

	/**
	 * Visits a collection and its descendants: the collection itself, then each element, whose path is the path of the
	 * collection followed by the index of the element in square brackets.
	 *
	 * @param <I> the type of the elements
	 * @param <O> the type of the results
	 * @param path the path of the collection, relative to this handler
	 * @param jSonObject the collection
	 * @param filter the filter, which returns whether to collect the node and the exception that ends the visit, or
	 * {@code null}
	 * @param converter the conversion of the handlers collected
	 * @param collector the collection of the results
	 */
	protected <I, O> void findValues(
		String path,
		Collection<I> jSonObject,
		Function<ObjectHandler, Map.Entry<Boolean, TerminateIterationException>> filter,
		Function<ObjectHandler, O> converter,
		Collection<O> collector
	) {
		checkAndCollectValue(path, jSonObject, filter, converter, collector);
		Stream<I> indexedObjectStream = jSonObject != null?
			(jSonObject).stream():
			Stream.of();
		AtomicInteger index = new AtomicInteger(0);
		indexedObjectStream.forEach(vl -> findValues(
			path + "[" + index.getAndIncrement() + "]",
			vl,
			filter,
			converter,
			collector
		));
	}

	<O> void checkAndCollectValue(
		String path,
		Object value,
		Function<ObjectHandler, Map.Entry<Boolean, TerminateIterationException>> filter,
		Function<ObjectHandler, O> converter,
		Collection<O> collector
	) {
		path = removeRootPrefix(path);
		String finalPath = this.path.isEmpty() ? path :
			path.isEmpty() ?
				this.path :
				this.path + "." + path;
		ObjectHandler objectHandler = !Path.INSTANCE.isRoot(finalPath) ?
			new ObjectHandler(
				objectMapper,
				finalPath,
				rootHandler,
				value,
				null
			) :
			rootHandler;
		Map.Entry<Boolean, TerminateIterationException> testResult = filter.apply(objectHandler);
		if (testResult.getKey().booleanValue()) {
			collector.add(converter.apply(objectHandler));
		}
		TerminateIterationException terminateIterationException = testResult.getValue();
		if (terminateIterationException != null) {
			throw terminateIterationException;
		}
	}

	/**
	 * Returns the raw value of the node, that is its value in the tree of maps, lists and values that the searches
	 * visit.
	 *
	 * @param <T> the type of the value
	 * @return the raw value
	 */
	public <T> T getRawValue() {
		return (T)rawValue;
	}

	/**
	 * Returns the value of the node in the original JSON object: for the root, the object itself; for the other nodes,
	 * the object reached along the path with the reflection of Burningwave Reflection, when it is in the class path and
	 * enabled ({@link Configuration#disableReflection()}); otherwise the raw value if the root was not converted, else
	 * {@code null}.
	 *
	 * @param <T> the type of the value
	 * @return the value, or {@code null}
	 */
	public <T> T getValue() {
		return (T)valueSupplier.get();
	}

	/**
	 * Returns the value of the node or, if it is {@code null}, its raw value.
	 *
	 * @param <T> the type of the value
	 * @return the value or the raw value
	 */
	public <T> T getValueOrRawValue() {
		T value = getValue();
		return value != null ? value : getRawValue();
	}

	/**
	 * Removes the path of the root from the start of a path: since the path of the root is empty, the path is returned
	 * as it is.
	 *
	 * @param path the path
	 * @return the path
	 */
	protected String removeRootPrefix(String path) {
		if (!Path.Segment.root.isEmpty() && path.startsWith(Path.Segment.root)) {
			path = path.replaceFirst(Path.Segment.root, "");
			if (path.startsWith(".")) {
				path = path.substring(1);
			}
		}
		return path;
	}

	/**
	 * Returns the path of the node.
	 *
	 * @return the path, empty for the root
	 */
	public String getPath() {
		return this.path;
	}

	/**
	 * Returns the handler of the parent node, found from the root among the nodes with a raw value that is not
	 * {@code null}.
	 *
	 * @return the handler, or {@code null} for the root
	 */
	public ObjectHandler getParent() {
		try {
			return rootHandler.newFinder().findForPathEquals(Path.INSTANCE.normalize(this.path, Path.Segment.parent));
		} catch (IllegalArgumentException exc) {
			return null;
		}
	}

	/**
	 * Returns whether the node is the root.
	 *
	 * @return {@code true} for the root
	 */
	public boolean isRoot() {
		return Path.INSTANCE.isRoot(path);
	}

	/**
	 * Converts the value of the node or, if it is {@code null}, its raw value into a class with the object mapper.
	 *
	 * @param <I> the type of the value
	 * @param <T> the type of the result
	 * @param targetClass the class
	 * @return the converted value, or {@code null} if both values are {@code null}
	 */
	public <I, T> T convert(Class<T> targetClass) {
		I originalValue = getValueOrRawValue();
		if (originalValue == null) {
			return null;
		}
		return objectMapper.convertValue(originalValue, targetClass);
	}

	@Override
	public String toString() {
		return
			path + " - " +
			Optional.ofNullable(rawValue).map(this::valueToString).orElseGet(() -> "null");
	}

	/**
	 * Writes a value as JSON with the object mapper. The exceptions of the writing are thrown even though they are not
	 * declared.
	 *
	 * @param value the value
	 * @return the JSON
	 */
	protected String valueToString(Object value) {
		try {
			return objectMapper.writeValueAsString(value);
		} catch (JsonProcessingException exc) {
			return Throwables.INSTANCE.throwException(exc);
		}
	}

	/**
	 * The configuration of the handlers, read when the class {@link ObjectHandler} is initialized: it must be set
	 * before, and it cannot be changed after.
	 */
	public static final class Configuration {

		private Configuration() {}

		private static Map<String, Object> values;
		private static boolean freezed;

		/**
		 * The keys of the values of the configuration.
		 */
		public static final class Key {

			private Key() {}

			private static final String REFLECTION_ENABLED = "reflection.enabled";
		}

		static {
			values = new LinkedHashMap<>();
			putConfigurationValue(Configuration.Key.REFLECTION_ENABLED, true);
		}

		/**
		 * Disables the reading of the values of the nodes with the reflection of Burningwave Reflection
		 * ({@link ObjectHandler#getValue()}).
		 *
		 * @throws UnsupportedOperationException if the class {@link ObjectHandler} is already initialized
		 */
		public static void disableReflection() {
			putConfigurationValue(Configuration.Key.REFLECTION_ENABLED, false);
		}

		private static void putConfigurationValue(String key, Object value) {
			try {
				values.put(key, value);
			} catch (UnsupportedOperationException exc) {
				throw new UnsupportedOperationException("Cannot add configuration value after that the " + ObjectHandler.class.getSimpleName() + " has been initialized");
			}
		}

		private static Map<String, Object> freezeAndGet() {
			if (!freezed) {
				values = Collections.unmodifiableMap(Configuration.values);
			}
			return values;
		}

	}

	abstract static class AbstFinder {
		private ObjectHandler objectHandler;

		AbstFinder(ObjectHandler objectHandler) {
			this.objectHandler = objectHandler;
		}

		/**
		 * Finds all the nodes, within the node of this finder, whose handlers satisfy a filter, in the order of a
		 * depth-first visit.
		 *
		 * @param <V> the type of the results: handlers, values or converted values, depending on the finder
		 * @param filter the filter of the handlers
		 * @return the results
		 */
		public <V> List<V> find(Predicate<ObjectHandler> filter) {
			return objectHandler.find(objectHandler.rawValue, filter, this::convert);
		}

		/**
		 * Finds the first node, in the order of a depth-first visit within the node of this finder, that has a raw
		 * value that is not {@code null} and whose handler satisfies a filter.
		 *
		 * @param <V> the type of the result: a handler, a value or a converted value, depending on the finder
		 * @param filter the filter of the handlers
		 * @return the result, or {@code null} if no node is found
		 */
		public <V> V findFirst(Predicate<ObjectHandler> filter) {
			return objectHandler.findFirst(objectHandler.rawValue, filter, this::convert);
		}

		/**
		 * Finds the first node whose path is the one formed by the given segments ({@link Path#of(String...)}), among
		 * the nodes with a raw value that is not {@code null}.
		 *
		 * @param <V> the type of the result: a handler, a value or a converted value, depending on the finder
		 * @param pathSegments the segments of the path
		 * @return the result, or {@code null} if no node is found
		 */
		public <V> V findForPathEquals(String... pathSegments) {
			return findFirst(oW -> oW.path.equals(Path.of(pathSegments)));
		}

		/**
		 * Finds the first node whose path satisfies a predicate, among the nodes with a raw value that is not
		 * {@code null}.
		 *
		 * @param <V> the type of the result: a handler, a value or a converted value, depending on the finder
		 * @param pathPredicate the predicate of the paths
		 * @return the result, or {@code null} if no node is found
		 */
		public <V> V findFirstForPath(Predicate<String> pathPredicate) {
			return findFirst(oW -> pathPredicate.test(oW.path));
		}

		/**
		 * Finds the first node whose path starts with the path formed by the given segments, among the nodes with a raw
		 * value that is not {@code null}: the indexes in square brackets can list more elements or, if empty, select
		 * any element ({@link Path#toRegEx(String)}).
		 *
		 * @param <V> the type of the result: a handler, a value or a converted value, depending on the finder
		 * @param pathSegments the segments of the path
		 * @return the result, or {@code null} if no node is found
		 */
		public <V> V findFirstForPathStartsWith(String... pathSegments) {
			return findFirstForPathMatches(Path.INSTANCE.toStartsWithRegEx(Path.of(pathSegments)));
		}

		/**
		 * Finds the first node whose path ends with the path formed by the given segments, among the nodes with a raw
		 * value that is not {@code null}: the indexes in square brackets can list more elements or, if empty, select
		 * any element ({@link Path#toRegEx(String)}).
		 *
		 * @param <V> the type of the result: a handler, a value or a converted value, depending on the finder
		 * @param pathSegments the segments of the path
		 * @return the result, or {@code null} if no node is found
		 */
		public <V> V findFirstForPathEndsWith(String... pathSegments) {
			return findFirstForPathMatches(Path.INSTANCE.toEndsWithRegEx(Path.of(pathSegments)));
		}

		/**
		 * Finds the first node whose path contains the path formed by the given segments, among the nodes with a raw
		 * value that is not {@code null}: the indexes in square brackets can list more elements or, if empty, select
		 * any element ({@link Path#toRegEx(String)}).
		 *
		 * @param <V> the type of the result: a handler, a value or a converted value, depending on the finder
		 * @param pathSegments the segments of the path
		 * @return the result, or {@code null} if no node is found
		 */
		public <V> V findFirstForPathContains(String... pathSegments) {
			return findFirstForPathMatches(Path.INSTANCE.toContainsRegEx(Path.of(pathSegments)));
		}

		/**
		 * Finds the first node whose path matches a regular expression, among the nodes with a raw value that is not
		 * {@code null}.
		 *
		 * @param <V> the type of the result: a handler, a value or a converted value, depending on the finder
		 * @param regEx the regular expression
		 * @return the result, or {@code null} if no node is found
		 */
		public <V> V findFirstForPathMatches(String regEx) {
			return findFirst(oW -> oW.path.matches(regEx));
		}

		/**
		 * Finds the first node whose value or, if it is {@code null}, raw value satisfies a predicate, among the nodes
		 * with a raw value that is not {@code null}.
		 *
		 * @param <I> the type of the values
		 * @param <V> the type of the result: a handler, a value or a converted value, depending on the finder
		 * @param valuePredicate the predicate of the values
		 * @return the result, or {@code null} if no node is found
		 */
		public <I, V> V findFirstForValue(Predicate<I> valuePredicate) {
			return findFirst(oW -> valuePredicate.test(oW.getValueOrRawValue()));
		}

		/**
		 * Finds all the nodes whose path starts with the path formed by the given segments: the indexes in square
		 * brackets can list more elements or, if empty, select any element ({@link Path#toRegEx(String)}).
		 *
		 * @param <V> the type of the results: handlers, values or converted values, depending on the finder
		 * @param pathSegments the segments of the path
		 * @return the results
		 */
		public <V> List<V> findForPathStartsWith(String... pathSegments) {
			return findForPathMatches(Path.INSTANCE.toStartsWithRegEx(Path.of(pathSegments)));
		}

		/**
		 * Finds all the nodes whose path ends with the path formed by the given segments: the indexes in square
		 * brackets can list more elements or, if empty, select any element ({@link Path#toRegEx(String)}).
		 *
		 * @param <V> the type of the results: handlers, values or converted values, depending on the finder
		 * @param pathSegments the segments of the path
		 * @return the results
		 */
		public <V> List<V> findForPathEndsWith(String... pathSegments) {
			return findForPathMatches(Path.INSTANCE.toEndsWithRegEx(Path.of(pathSegments)));
		}

		/**
		 * Finds all the nodes whose path contains the path formed by the given segments: the indexes in square brackets
		 * can list more elements or, if empty, select any element ({@link Path#toRegEx(String)}).
		 *
		 * @param <V> the type of the results: handlers, values or converted values, depending on the finder
		 * @param pathSegments the segments of the path
		 * @return the results
		 */
		public <V> List<V> findForPathContains(String... pathSegments) {
			return findForPathMatches(Path.INSTANCE.toContainsRegEx(Path.of(pathSegments)));
		}

		/**
		 * Finds all the nodes whose path matches a regular expression.
		 *
		 * @param <V> the type of the results: handlers, values or converted values, depending on the finder
		 * @param regEx the regular expression
		 * @return the results
		 */
		public <V> List<V> findForPathMatches(String regEx) {
			return find(oW -> oW.path.matches(regEx));
		}

		/**
		 * Finds all the nodes whose path satisfies a predicate.
		 *
		 * @param <V> the type of the results: handlers, values or converted values, depending on the finder
		 * @param pathPredicate the predicate of the paths
		 * @return the results
		 */
		public <V> List<V> findForPath(Predicate<String> pathPredicate) {
			return find(oW -> pathPredicate.test(oW.path));
		}

		/**
		 * Finds all the nodes whose value or, if it is {@code null}, raw value satisfies a predicate.
		 *
		 * @param <I> the type of the values
		 * @param <V> the type of the results: handlers, values or converted values, depending on the finder
		 * @param valuePredicate the predicate of the values
		 * @return the results
		 */
		public <I, V> List<V> findForValue(Predicate<I> valuePredicate) {
			return find(oW -> valuePredicate.test(oW.getValueOrRawValue()));
		}

		<V> List<V> convert(List<ObjectHandler> founds) {
			return (List<V>)founds.stream().map(this::convert).collect(Collectors.toList());
		}

		abstract <V> V convert(ObjectHandler found);

	}

	/**
	 * A finder of the handlers of the nodes within a node.
	 */
	public static class Finder extends AbstFinder {

		Finder(ObjectHandler objectHandler) {
			super(objectHandler);
		}

		@Override
		ObjectHandler convert(ObjectHandler found) {
			return found;
		}

	}

	/**
	 * A finder of the values of the nodes within a node: for each node, the value returned by
	 * {@link ObjectHandler#getValueOrRawValue()}.
	 */
	public static class ValueFinder extends AbstFinder {

		ValueFinder(ObjectHandler objectHandler) {
			super(objectHandler);
		}

		@Override
		<V> V convert(ObjectHandler found) {
			return found.getValueOrRawValue();
		}

	}

	/**
	 * A finder of the values of the nodes within a node, converted into a class by the object mapper
	 * ({@link ObjectHandler#convert(Class)}).
	 */
	public static class ValueFinderAndConverter extends AbstFinder {

		private Class<?> outputClass;

		ValueFinderAndConverter(ObjectHandler objectHandler, Class<?> outputClass) {
			super(objectHandler);
			this.outputClass = outputClass;
		}

		@Override
		<V> V convert(ObjectHandler found) {
			return (V)found.convert(outputClass);
		}

		/**
		 * Changes the class into which the values are converted.
		 *
		 * @param outputClass the class
		 * @return this finder
		 */
		public ValueFinderAndConverter changeOutputClass(Class<?> outputClass) {
			this.outputClass = outputClass;
			return this;
		}

	}

}