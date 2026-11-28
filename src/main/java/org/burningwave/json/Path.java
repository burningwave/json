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
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.burningwave.Classes;
import org.burningwave.Strings;

import com.fasterxml.jackson.module.jsonSchema.JsonSchema;

/**
 * The paths of the nodes of a JSON object: the names of the properties joined by dots, with the index of an element of
 * an array in square brackets, such as {@code quiz.sport.q1.options[1]}; the path of the root is the empty string. A
 * relative path refers to the parent node with {@link Path.Segment#parent} and to the current node with
 * {@link Path.Segment#current}: for example, from {@code quiz.sport.q1}, {@code ../q2} is {@code quiz.sport.q2}.
 */
@SuppressWarnings("unchecked")
public class Path {
	/**
	 * The instance of this class.
	 */
	public static final Path INSTANCE;

	/**
	 * The segments of the paths with a special meaning, and the building of indexed segments.
	 */
	public static class Segment {

		/**
		 * Constructor for the subclasses: this class has only static members.
		 */
		protected Segment() {}

		/**
		 * The path of the root, which is the empty string.
		 */
		public static final String root = "";
		/**
		 * The segment that refers to the parent node, {@code ../}.
		 */
		public static final String parent = "../";
		/**
		 * The segment that refers to the current node, {@code ./}.
		 */
		public static final String current = "./";

		/**
		 * Appends indexes to a segment, in square brackets and separated by commas: {@code toIndexed("options", 1, 2)}
		 * returns {@code options[1,2]}, which selects the elements 1 and 2 in the paths of the checks and of the
		 * searches by regular expression ({@link Path#toRegEx(String)}); without indexes it returns {@code options[]},
		 * which selects any element.
		 *
		 * @param pathSegment the segment
		 * @param indexes the indexes
		 * @return the indexed segment
		 */
		public static final String toIndexed(String pathSegment, int... indexes) {
			StringBuilder indexedNameBuilder = new StringBuilder(pathSegment);
			indexedNameBuilder.append("[");
			for (int i = 0; i < indexes.length; i++) {
				indexedNameBuilder.append(indexes[i]);
				indexedNameBuilder.append(",");
			}
			String indexedName = indexedNameBuilder.toString();
			if (indexedName.endsWith(",")) {
				indexedName = indexedName.substring(0, indexedName.length()-1);
			}
			return indexedName + "]";
		}
	}

	private final Pattern multipleIndexesSearcher;
	private final Pattern singleIndexSearcher;
	private final Pattern pathSeparatorSearcher;
	private final Pattern unvalidCurrentOrParentDirectoryPlaceHolderSearcher;

	static {
		INSTANCE = new Path();
	}

	private Path(){
		multipleIndexesSearcher = Pattern.compile("\\[([\\d*\\s*,*]+)\\]");
		singleIndexSearcher = Pattern.compile("\\[([\\d*]+)\\]");
		pathSeparatorSearcher = Pattern.compile("\\.(?![\\/\\.])");
		unvalidCurrentOrParentDirectoryPlaceHolderSearcher = Pattern.compile("(?<![\\.\\/])\\.\\/|(?<!\\/)\\.\\.\\/");
	}

	/**
	 * Joins segments into a path with dots, skipping the empty segments: a segment can itself be a path, and the
	 * segments {@code ../} and {@code ./} are joined to the next segment without a dot. For example
	 * {@code of("quiz", "sport", "q1")} returns {@code quiz.sport.q1}, and {@code of("../", "q2")} returns
	 * {@code ../q2}.
	 *
	 * @param pathSegments the segments
	 * @return the path
	 */
	public static final String of(String... pathSegments) {
		return String.join(
			".",
			Arrays.asList(pathSegments).stream().filter(value -> !value.isEmpty()).collect(Collectors.toList())
		).replace(Segment.parent + ".", Segment.parent)
		.replace(Segment.current + ".", Segment.current);
	}

	/**
	 * Returns the last segment of a path, with its index: for {@code quiz.sport.q1.options[1]}, {@code options[1]}.
	 *
	 * @param path the path
	 * @return the last segment
	 */
	public String getName(String path) {
		String[] splittedPath = path.split("\\.");
		return splittedPath[splittedPath.length -1];
	}

	/**
	 * Resolves a path against a base path and normalizes the result ({@link #normalize(String)}): a relative path,
	 * which starts with a dot such as {@code ../q2}, is resolved from the base path; any other path is appended to the
	 * base path.
	 *
	 * @param basePath the base path, or {@code null} for the root
	 * @param pathOrRelativePath the path, or {@code null} for the base path itself
	 * @return the normalized path
	 * @throws IllegalArgumentException if the path is relative and the base path is the root, or if the result is not a
	 * valid path, for example because it goes above the root
	 */
	public String normalize(String basePath, String pathOrRelativePath) {
		String joinCharacter = "";
		if (basePath == null) {
			basePath = "";
		}
		if (pathOrRelativePath == null) {
			pathOrRelativePath = "";
		}
		if (basePath.isEmpty()) {
			if (pathOrRelativePath.startsWith(".")) {
				throw new IllegalArgumentException("Base path cannot be null if the path or relative parameter is a relative path");
			}
		} else {
			if (pathOrRelativePath.startsWith(".") || basePath.endsWith(".")) {
				joinCharacter = "/";
			} else if (!pathOrRelativePath.isEmpty()) {
				joinCharacter = ".";
			}
		}
		return normalize(String.join(joinCharacter, Arrays.asList(basePath, pathOrRelativePath)));
	}

	/**
	 * Normalizes a path: it resolves the references to the current node and to the parent node, which must follow a
	 * slash, as in the paths joined by {@link #normalize(String, String)}, and removes the separators at the start and
	 * at the end.
	 *
	 * @param path the path
	 * @return the normalized path
	 * @throws IllegalArgumentException if the path is {@code null}, if it contains a reference that does not follow a
	 * slash, or if it goes above the root
	 */
	public String normalize(String path) {
		if (path == null) {
			throw new IllegalArgumentException("path is null");
		}
		String originalPath = path;
		if (unvalidCurrentOrParentDirectoryPlaceHolderSearcher.matcher(path).find()) {
			throw new IllegalArgumentException(path + " contains not valid " + Segment.current + " or " + Segment.parent + " references");
		}
		Matcher matcher = singleIndexSearcher.matcher(path);
		int placeHolderIndex = 1;
		Map<String, String> indexesHolder = new LinkedHashMap<>();
		while (matcher.find()) {
			String placeHolder = "${" + placeHolderIndex++ + "}";
			indexesHolder.put("/" + placeHolder, matcher.group(1));
			path = path.replaceFirst(singleIndexSearcher.pattern(), "/\\" + placeHolder);
		}
		path = Strings.INSTANCE.normalizePath(
			pathSeparatorSearcher.matcher(path).replaceAll("/")// Sostituiamo }. con /
		);
		if (path == null) {
			throw new IllegalArgumentException(originalPath + " is not a valid path");
		}
		while (path.startsWith("/")) {
			path = path.substring(1);
		}
		while(path.endsWith("/")) {
			path = path.substring(0, path.lastIndexOf("/"));
		}
		for (Map.Entry<String, String> replacement : indexesHolder.entrySet()) {
			path = path.replace(replacement.getKey(), "[" + replacement.getValue() + "]") ;
		}
		return path.replace("/", ".");
	}

	/**
	 * Returns the indexes of a path, in order: for {@code a[1].b[2]}, 1 and 2.
	 *
	 * @param path the path
	 * @return the indexes
	 */
	public List<Integer> getIndexes(String path) {
		Matcher matcher = singleIndexSearcher.matcher(path);
		List<Integer> indexes = new ArrayList<>();
		while (matcher.find()) {
			indexes.add(Integer.parseInt(matcher.group(1)));
		}
		return indexes;
	}

	/**
	 * Converts a path into a regular expression that matches the paths that end with it, see {@link #toRegEx(String)}.
	 *
	 * @param value the path
	 * @return the regular expression
	 */
	public String toEndsWithRegEx(String value) {
		return ".*?" + toRegEx(value);
	}

	/**
	 * Converts a path into a regular expression that matches the paths that start with it, see
	 * {@link #toRegEx(String)}.
	 *
	 * @param value the path
	 * @return the regular expression
	 */
	public String toStartsWithRegEx(String value) {
		return toRegEx(value) + ".*?";
	}

	/**
	 * Converts a path into a regular expression that matches the paths that contain it, see {@link #toRegEx(String)}.
	 *
	 * @param value the path
	 * @return the regular expression
	 */
	public String toContainsRegEx(String value) {
		return ".*?" + toRegEx(value) + ".*?";
	}

	/**
	 * Converts a path into a regular expression that matches it: the dots are escaped, indexes separated by commas in
	 * square brackets, such as {@code [1,2]}, match any of those indexes, and empty square brackets match any index.
	 * For example {@code a.b[1,2].c[]} becomes {@code a\.b\[(1|2)\]\.c\[.+?\]}.
	 *
	 * @param value the path
	 * @return the regular expression
	 */
	public String toRegEx(String value) {
		Matcher matcher = multipleIndexesSearcher.matcher(value);
		return multipleIndexesSearcher.splitAsStream(value)
			.map(piece ->
				piece + (matcher.find() ?
					"\\[(" +  String.join("|",  matcher.group(1).split(",")) + ")\\]":
					"")
			).collect(Collectors.joining())
			.replace(".", "\\.").replace("[]", "\\[.+?\\]");
	}

	/**
	 * Returns whether a path is the path of the root, the empty string.
	 *
	 * @param path the path
	 * @return {@code true} for the path of the root
	 */
	public boolean isRoot(String path) {
		return Path.Segment.root.equals(path);
	}
	/**
	 * The types of the validation of the nodes of a JSON object.
	 */
	public interface Validation {
		/**
		 * The context of the validation of a node of a JSON object, which the validator ({@link Validator}) passes to
		 * the predicates and to the actions of the checks ({@link Check}): it gives the path, the JSON schema and the
		 * value of the node, it finds the other nodes of the object, and it rejects the value of the node with
		 * {@link #rejectValue(String, String, Object...)}.
		 *
		 * @param <S> the type of the JSON schema of the node
		 * @param <T> the type of the value of the node
		 */
		public static class Context<S extends JsonSchema, T> {

			final org.burningwave.json.Validation.Context validationContext;
			final String path;
			final String name;
			final List<Integer> indexes;
			final S jsonSchema;
			final T rawValue;

			Context(org.burningwave.json.Validation.Context validationContext, String path, S jsonSchema, Object value) {
				this.validationContext = validationContext;
				this.path = path;
				this.jsonSchema = jsonSchema;
				this.name = Path.INSTANCE.getName(path);
				List<Integer> indexes = Path.INSTANCE.getIndexes(name);
				if (!indexes.isEmpty()) {
					this.indexes = Collections.unmodifiableList(indexes);
				} else {
					this.indexes = null;
				}
				String schemaDescription = jsonSchema.getDescription();
				if (org.burningwave.json.Validation.Context.MOCK_SCHEMA_LABEL.equals(schemaDescription) &&
					!validationContext.checkValue(jsonSchema, value)
				) {
					rejectValue("UNEXPECTED_TYPE", "unexpected type");
				}
				this.rawValue = (T)value;
			}

			/**
			 * Returns the handler of the root of the validated object.
			 *
			 * @return the handler of the root
			 */
			public ObjectHandler getRootHandler() {
				return validationContext.getInputHandler();
			}

			/**
			 * Returns the handler of the node, found from the root by its path.
			 *
			 * @return the handler, or {@code null} if the raw value of the node is {@code null}
			 */
			public ObjectHandler getObjectHandler() {
				return getRootHandler().newFinder().findForPathEquals(this.path);
			}

			/**
			 * Rejects the value of the node: the builder of the exceptions of the validator
			 * ({@link Validator#setExceptionBuilder(java.util.function.Function)}) builds an exception from this
			 * context, the type of the check, the message and its arguments, and the validation collects it if it is
			 * complete ({@link org.burningwave.json.Validation.Config#withCompleteValidation()}), otherwise throws it
			 * even though it is not declared.
			 *
			 * @param checkType the type of the check that rejects the value, such as {@code IS_NULL}
			 * @param message the message, with a {@code {}} placeholder for each argument
			 * @param messageArgs the arguments of the message
			 */
			public void rejectValue(
				String checkType,
				String message,
				Object... messageArgs
			) {
				validationContext.rejectValue(this, checkType, message, messageArgs);
			}

			/**
			 * Returns a predicate that is satisfied when the value of the node is an instance of a type and the given
			 * predicate is satisfied.
			 *
			 * @param <S> the type of the JSON schema of the node
			 * @param <T> the type of the value
			 * @param valueType the type of the value, or {@code null} for any type
			 * @param predicate the predicate
			 * @return the combined predicate
			 */
			public static <S extends JsonSchema, T> java.util.function.Predicate<Path.Validation.Context<S, T>> predicateFor(
				Class<T> valueType,
				java.util.function.Predicate<Path.Validation.Context<S, T>> predicate
			) {
				return pathValidationContext ->
					(valueType == null || valueType.isInstance(pathValidationContext.rawValue)) &&
					predicate.test(pathValidationContext);
			}

			/**
			 * Returns whether the JSON schema marks the node as required, as the {@code required} attribute of the
			 * {@code JsonProperty} annotation of Jackson does.
			 *
			 * @return {@code true} if the node is required
			 */
			public boolean isFieldRequired() {
				return Optional.ofNullable(jsonSchema.getRequired()).orElseGet(() -> false);
			}

			/**
			 * Returns the context of the whole validation.
			 *
			 * @return the context of the validation
			 */
			public org.burningwave.json.Validation.Context getValidationContext() {
				return validationContext;
			}

			/**
			 * Returns the JSON schema of the node: in the validation of an object of a class, the schema of the node
			 * within the schema of the class; in the validation of a map, a collection of maps or a value, an empty
			 * schema of the type of the check.
			 *
			 * @return the schema
			 */
			public S getJsonSchema() {
				return jsonSchema;
			}

			/**
			 * Returns the path of the node.
			 *
			 * @return the path, empty for the root
			 */
			public String getPath() {
				return path;
			}

			/**
			 * Returns the last segment of the path of the node ({@link Path#getName(String)}).
			 *
			 * @return the last segment
			 */
			public String getName() {
				return this.name;
			}

			/**
			 * Returns the raw value of the node, that is its value in the tree of maps, lists and values of the
			 * validated object ({@link ObjectHandler#getRawValue()}).
			 *
			 * @return the raw value
			 */
			public T getRawValue() {
				return rawValue;
			}

			/**
			 * Returns the value of the node, which is the value returned by {@link #getRawValue()}.
			 *
			 * @return the value
			 */
			public T getValue() {
				if (rawValue != null && !Classes.INSTANCE.isPrimitive(rawValue)) {
					getRootHandler().newValueFinder().findForPathEquals(this.path);
				}
				return rawValue;
			}

			/**
			 * Returns the index of the node, if it is an element of an array, that is the last index of its name.
			 *
			 * @return the index, or {@code null}
			 */
			public Integer getIndex() {
				return indexes != null ?
					indexes.get(indexes.size() - 1) : null;
			}

			/**
			 * Returns the value of the parent node, as {@link #findValue(String...)} does with the path {@code ../}.
			 *
			 * @param <V> the type of the value
			 * @return the value, or {@code null}
			 * @throws IllegalArgumentException if this node is the root
			 */
			public <V> V getParent() {
				return findValue(Path.Segment.parent);
			}

			/**
			 * Returns the handler of the parent node, as {@link #findObjectHandler(String...)} does with the path
			 * {@code ../}.
			 *
			 * @return the handler, or {@code null}
			 * @throws IllegalArgumentException if this node is the root
			 */
			public ObjectHandler getParentObjectHandler() {
				return findObjectHandler(Path.Segment.parent);
			}

			/**
			 * Finds the value of a node of the validated object by its path ({@link #resolvePath(String...)}): the
			 * value is the one returned by {@link ObjectHandler#getValueOrRawValue()} for the first node, with a raw
			 * value that is not {@code null}, that has that path.
			 *
			 * @param <V> the type of the value
			 * @param pathSegmentsOrRelativePathSegments the segments of the path
			 * @return the value, or {@code null} if it is not found
			 */
			public <V> V findValue(String... pathSegmentsOrRelativePathSegments) {
				return getRootHandler().newValueFinder().findForPathEquals(
					resolvePath(pathSegmentsOrRelativePathSegments)
				);
			}

			/**
			 * Finds the handler of a node of the validated object by its path ({@link #resolvePath(String...)}), among
			 * the nodes with a raw value that is not {@code null}.
			 *
			 * @param pathSegmentsOrRelativePathSegments the segments of the path
			 * @return the handler, or {@code null} if it is not found
			 */
			public ObjectHandler findObjectHandler(String... pathSegmentsOrRelativePathSegments) {
				return getRootHandler().newFinder().findForPathEquals(
					resolvePath(pathSegmentsOrRelativePathSegments)
				);
			}

			/**
			 * Finds the value of a node of the validated object by its path ({@link #resolvePath(String...)}) and
			 * converts it into a class with the object mapper ({@link ObjectHandler#convert(Class)}).
			 *
			 * @param <V> the type of the result
			 * @param targetClass the class
			 * @param pathSegmentsOrRelativePathSegments the segments of the path
			 * @return the converted value, or {@code null} if it is not found
			 */
			public <V> V findValueAndConvert(Class<V> targetClass, String... pathSegmentsOrRelativePathSegments) {
				return getRootHandler().newValueFinderAndConverter(targetClass).findForPathEquals(
					resolvePath(pathSegmentsOrRelativePathSegments)
				);
			}

			/**
			 * Resolves a path given as segments ({@link Path#of(String...)}): a path that starts with {@code ../} or
			 * {@code ./} is resolved from this node, a path that starts with {@code /} from the root, and any other
			 * path is appended to the path of this node, so it refers to a descendant.
			 *
			 * @param pathSegmentsOrRelativePathSegments the segments of the path
			 * @return the normalized path from the root
			 */
			protected String resolvePath(String... pathSegmentsOrRelativePathSegments) {
				String pathToFind = Path.of(pathSegmentsOrRelativePathSegments);
				if (!pathToFind.startsWith("/")) {
					return Path.INSTANCE.normalize(this.path, pathToFind);
				} else {
					return Path.INSTANCE.normalize(pathToFind);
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

			@Override
			public String toString() {
				return
					path + " - " +
					jsonSchema.getClass().getSimpleName().replace("Schema", "") + ": " +
					Optional.ofNullable(rawValue).map(Object::toString).orElseGet(() -> "null");
			}

		}

	}

	abstract static class Predicate<P> implements java.util.function.Predicate<P> {
		Collection<Map.Entry<String, String>> pathForRegEx;

		private Predicate() {
			pathForRegEx = new ArrayList<>();
		}

		Predicate(String path, String pathRegEx) {
			this();
			pathForRegEx.add(new AbstractMap.SimpleEntry<>(path, pathRegEx));
		}

		@Override
		public Path.Predicate<P> and(java.util.function.Predicate<? super P> other) {
			return concat(other,
				input->
					test(input) && other.test(input)
			);
	    }

		@Override
		public Path.Predicate<P> or(java.util.function.Predicate<? super P> other) {
			return concat(other,
				input->
					test(input) || other.test(input)
			);
	    }

		@Override
		public Path.Predicate<P> negate() {
			return concat(null, input->
				!test(input)
			);
		}

		Path.Predicate<P> concat(java.util.function.Predicate<? super P> other, java.util.function.Predicate<? super P> finalPredicate) {
			Collection<Map.Entry<String, String>> otherPathForRegEx =
				(other instanceof  Path.Predicate)?
					((Path.Predicate<P>)other).pathForRegEx : null;

			Path.Predicate<P> pathPredicate = new Path.Predicate<P>() {
				@Override
				public boolean test(P input) {
					return finalPredicate.test(input);
				}
			};
			pathPredicate.pathForRegEx.addAll(this.pathForRegEx);
			if (otherPathForRegEx != null) {
				pathPredicate.pathForRegEx.addAll(otherPathForRegEx);
			}
			return pathPredicate;
		}
	}

}
