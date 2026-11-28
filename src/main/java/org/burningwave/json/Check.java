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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import com.fasterxml.jackson.module.jsonSchema.JsonSchema;
import com.fasterxml.jackson.module.jsonSchema.types.ArraySchema;
import com.fasterxml.jackson.module.jsonSchema.types.BooleanSchema;
import com.fasterxml.jackson.module.jsonSchema.types.IntegerSchema;
import com.fasterxml.jackson.module.jsonSchema.types.NumberSchema;
import com.fasterxml.jackson.module.jsonSchema.types.ObjectSchema;
import com.fasterxml.jackson.module.jsonSchema.types.StringSchema;

/**
 * A check of the nodes of a JSON object, executed by a {@link Validator}: it selects the nodes of a kind (objects,
 * arrays or values) by a predicate or by their paths, and executes its actions on each one
 * ({@link #execute(Consumer)}), which can reject the value. The static methods create the checks:
 * <ul>
 * <li>{@code forAll...()} selects all the nodes of a kind;</li>
 * <li>{@code when...(predicate)} selects the nodes of a kind that satisfy a predicate;</li>
 * <li>{@code when...PathStartsWith}, {@code when...PathEndsWith}, {@code when...PathContains} and
 * {@code when...PathEquals} select the nodes of a kind by their paths, compared with the path formed by the given
 * segments ({@link Path#of(String...)}), whose indexes in square brackets can list more elements or, if empty, select
 * any element ({@link Path#toRegEx(String)}).</li>
 * </ul>
 * The kinds are the values ({@code Value} of any type, {@code StringValue}, {@code IntegerValue}, {@code NumberValue}
 * and {@code BooleanValue}), the objects ({@code Object}) and the arrays ({@code IndexedObject} with any element,
 * {@code IndexedStrings}, {@code IndexedIntegers}, {@code IndexedNumbers} and {@code IndexedBooleans}); the methods
 * without a kind, such as {@link #forAll()}, return a {@link Check.Group} with a check for each of the three kinds. For
 * example:
 * <pre>{@code
 * validator.registerCheck(
 *     Check.whenStringValuePathEndsWith("answer").execute(pathValidationContext -> {
 *         if (pathValidationContext.getRawValue() == null) {
 *             pathValidationContext.rejectValue("IS_NULL", "is null");
 *         }
 *     })
 * );
 * }</pre>
 *
 * @param <S> the type of the JSON schema of the nodes
 * @param <T> the type of the values of the nodes
 * @param <O> the type of the check itself
 */
@SuppressWarnings("unchecked")
public interface Check<S extends JsonSchema, T, O extends Check<S, T, O>> {

	/**
	 * Adds an action that the check executes on each node that it selects, after the actions added before. A
	 * {@link Check.Group} instead sets the action on each of its checks, replacing their actions.
	 *
	 * @param action the action, which can reject the value through
	 * {@link Path.Validation.Context#rejectValue(String, String, Object...)}
	 * @return this check
	 */
	public O execute(Consumer<Path.Validation.Context<S, T>> action);

	/**
	 * Adds an action that rejects, with the check type {@code IS_NULL} and the message {@code is null}, the
	 * {@code null} value of a node that the JSON schema marks as required, as the {@code required} attribute of the
	 * {@code JsonProperty} annotation of Jackson does. Only the schemas of the classes mark nodes as required: in the
	 * validation of maps, collections and values, this action rejects nothing.
	 *
	 * @return this check
	 */
	public default O checkMandatory() {
		return execute(pathValidationContext -> {
			if (pathValidationContext.isFieldRequired() && pathValidationContext.getRawValue() == null) {
				pathValidationContext.rejectValue("IS_NULL", "is null");
			}
		});
	}

// All
	/**
	 * Creates a group of checks of all the objects, the arrays and the values.
	 *
	 * @return the group
	 */
	public static Group forAll() {
		return Group.of(
			whenObject(null),
			whenIndexedObject(null),
			whenValue(null)
		);
	}

	/**
	 * Creates a group of checks of the objects, the arrays and the values that satisfy a predicate.
	 *
	 * @param <O> the type of the values
	 * @param predicate the predicate
	 * @return the group
	 */
	public static <O> Group when(Predicate<Path.Validation.Context<JsonSchema, O>> predicate) {
		return Group.of(
			whenObject((Predicate)predicate),
			whenIndexedObject((Predicate)predicate),
			whenValue((Predicate)predicate)
		);
	}

	/**
	 * Creates a group of checks of the objects, the arrays and the values whose path starts with the path formed by the
	 * given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the group
	 */
	public static Group whenPathStartsWith(String... pathSegments) {
		return Group.of(
			whenObjectPathStartsWith(pathSegments),
			whenIndexedObjectPathStartsWith(pathSegments),
			whenValuePathStartsWith(pathSegments)
		);
	}

	/**
	 * Creates a group of checks of the objects, the arrays and the values whose path ends with the path formed by the
	 * given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the group
	 */
	public static Group whenPathEndsWith(String... pathSegments) {
		return Group.of(
			whenObjectPathEndsWith(pathSegments),
			whenIndexedObjectPathEndsWith(pathSegments),
			whenValuePathEndsWith(pathSegments)
		);
	}

	/**
	 * Creates a group of checks of the objects, the arrays and the values whose path contains the path formed by the
	 * given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the group
	 */
	public static Group whenPathContains(String... pathSegments) {
		return Group.of(
			whenObjectPathContains(pathSegments),
			whenIndexedObjectPathContains(pathSegments),
			whenValuePathContains(pathSegments)
		);
	}

	/**
	 * Creates a group of checks of the objects, the arrays and the values whose path is the path formed by the given
	 * segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the group
	 */
	public static Group whenPathEquals(String... pathSegments) {
		return Group.of(
			whenObjectPathEquals(pathSegments),
			whenIndexedObjectPathEquals(pathSegments),
			whenValuePathEquals(pathSegments)
		);
	}

// Value
	/**
	 * Creates a check of all the values.
	 *
	 * @return the check
	 */
	public static LeafCheck<JsonSchema, Object> forAllValues() {
		return whenValue(null);
	}

	/**
	 * Creates a check of the values that satisfy a predicate.
	 *
	 * @param predicate the predicate
	 * @return the check
	 */
	public static LeafCheck<JsonSchema, Object> whenValue(Predicate<Path.Validation.Context<JsonSchema, Object>> predicate) {
		return new LeafCheck<>(JsonSchema.class, predicate);
	}

	/**
	 * Creates a check of the values whose path starts with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<JsonSchema, Object> whenValuePathStartsWith(String... pathSegments) {
		return new LeafCheck<>(
			JsonSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toStartsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the values whose path ends with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<JsonSchema, Object> whenValuePathEndsWith(String... pathSegments) {
		return new LeafCheck<>(
			JsonSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toEndsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the values whose path contains the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<JsonSchema, Object> whenValuePathContains(String... pathSegments) {
		return new LeafCheck<>(
			JsonSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toContainsRegEx)
 		);
	}

	/**
	 * Creates a check of the values whose path is the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<JsonSchema, Object> whenValuePathEquals(String... pathSegments) {
		return new LeafCheck<>(
			JsonSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toRegEx)
 		);
	}

	// String
	/**
	 * Creates a check of all the string values.
	 *
	 * @return the check
	 */
	public static LeafCheck<StringSchema, String> forAllStringValues() {
		return whenStringValue(null);
	}

	/**
	 * Creates a check of the string values that satisfy a predicate.
	 *
	 * @param predicate the predicate
	 * @return the check
	 */
	public static LeafCheck.OfString whenStringValue(Predicate<Path.Validation.Context<StringSchema,String>> predicate) {
		return new LeafCheck.OfString(predicate);
	}

	/**
	 * Creates a check of the string values whose path starts with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<StringSchema, String> whenStringValuePathStartsWith(String... pathSegments) {
		return new LeafCheck.OfString(
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toStartsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the string values whose path ends with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<StringSchema, String> whenStringValuePathEndsWith(String... pathSegments) {
		return new LeafCheck.OfString(
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toEndsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the string values whose path contains the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<StringSchema, String> whenStringValuePathContains(String... pathSegments) {
		return new LeafCheck.OfString(
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toContainsRegEx)
 		);
	}

	/**
	 * Creates a check of the string values whose path is the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<StringSchema, String> whenStringValuePathEquals(String... pathSegments) {
		return new LeafCheck.OfString(
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toRegEx)
 		);
	}

	// Integer
	/**
	 * Creates a check of all the integer values.
	 *
	 * @return the check
	 */
	public static LeafCheck<IntegerSchema, Integer> forAllIntegerValues() {
		return whenIntegerValue(null);
	}

	/**
	 * Creates a check of the integer values that satisfy a predicate.
	 *
	 * @param predicate the predicate
	 * @return the check
	 */
	public static LeafCheck<IntegerSchema, Integer> whenIntegerValue(Predicate<Path.Validation.Context<IntegerSchema,Integer>> predicate) {
		return new LeafCheck<>(IntegerSchema.class, predicate);
	}

	/**
	 * Creates a check of the integer values whose path starts with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<IntegerSchema, String> whenIntegerValuePathStartsWith(String... pathSegments) {
		return new LeafCheck<>(
			IntegerSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toStartsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the integer values whose path ends with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<IntegerSchema, String> whenIntegerValuePathEndsWith(String... pathSegments) {
		return new LeafCheck<>(
			IntegerSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toEndsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the integer values whose path contains the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<IntegerSchema, String> whenIntegerValuePathContains(String... pathSegments) {
		return new LeafCheck<>(
			IntegerSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toContainsRegEx)
 		);
	}

	/**
	 * Creates a check of the integer values whose path is the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<IntegerSchema, String> whenIntegerValuePathEquals(String... pathSegments) {
		return new LeafCheck<>(
			IntegerSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toRegEx)
 		);
	}

	// Number
	/**
	 * Creates a check of all the numeric values, integers included.
	 *
	 * @return the check
	 */
	public static LeafCheck<NumberSchema, Number> forAllNumberValues() {
		return whenNumberValue(null);
	}

	/**
	 * Creates a check of the numeric values, integers included that satisfy a predicate.
	 *
	 * @param predicate the predicate
	 * @return the check
	 */
	public static LeafCheck<NumberSchema, Number> whenNumberValue(Predicate<Path.Validation.Context<NumberSchema,Number>> predicate) {
		return new LeafCheck<>(NumberSchema.class, predicate);
	}

	/**
	 * Creates a check of the numeric values, integers included whose path starts with the path formed by the given
	 * segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<NumberSchema, String> whenNumberValuePathStartsWith(String... pathSegments) {
		return new LeafCheck<>(
			NumberSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toStartsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the numeric values, integers included whose path ends with the path formed by the given
	 * segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<NumberSchema, String> whenNumberValuePathEndsWith(String... pathSegments) {
		return new LeafCheck<>(
			NumberSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toEndsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the numeric values, integers included whose path contains the path formed by the given
	 * segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<NumberSchema, String> whenNumberValuePathContains(String... pathSegments) {
		return new LeafCheck<>(
			NumberSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toContainsRegEx)
 		);
	}

	/**
	 * Creates a check of the numeric values, integers included whose path is the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<NumberSchema, String> whenNumberValuePathEquals(String... pathSegments) {
		return new LeafCheck<>(
			NumberSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toRegEx)
 		);
	}

	//Boolean
	/**
	 * Creates a check of all the boolean values.
	 *
	 * @return the check
	 */
	public static LeafCheck<BooleanSchema, Boolean> forAllBooleanValues() {
		return whenBooleanValue(null);
	}

	/**
	 * Creates a check of the boolean values that satisfy a predicate.
	 *
	 * @param predicate the predicate
	 * @return the check
	 */
	public static LeafCheck<BooleanSchema, Boolean> whenBooleanValue(Predicate<Path.Validation.Context<BooleanSchema,Boolean>> predicate) {
		return new LeafCheck<>(BooleanSchema.class, predicate);
	}

	/**
	 * Creates a check of the boolean values whose path starts with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<BooleanSchema, String> whenBooleanValuePathStartsWith(String... pathSegments) {
		return new LeafCheck<>(
			BooleanSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toStartsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the boolean values whose path ends with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<BooleanSchema, String> whenBooleanValuePathEndsWith(String... pathSegments) {
		return new LeafCheck<>(
			BooleanSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toEndsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the boolean values whose path contains the path formed by the given segments: unlike the other
	 * {@code ...PathEquals} methods, it does not require the whole path to match.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<BooleanSchema, String> whenBooleanValuePathEquals(String... pathSegments) {
		return new LeafCheck<>(
			BooleanSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toContainsRegEx)
 		);
	}

	/**
	 * Creates a check of the boolean values whose path is the path formed by the given segments: unlike the other
	 * {@code ...PathContains} methods, it requires the whole path to match.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static LeafCheck<BooleanSchema, String> whenBooleanValuePathContains(String... pathSegments) {
		return new LeafCheck<>(
			BooleanSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toRegEx)
 		);
	}

// Object
	/**
	 * Creates a check of all the objects.
	 *
	 * @return the check
	 */
	public static ObjectCheck forAllObjects() {
		return whenObject(null);
	}

	/**
	 * Creates a check of the objects that satisfy a predicate.
	 *
	 * @param predicate the predicate
	 * @return the check
	 */
	public static ObjectCheck whenObject(Predicate<Path.Validation.Context<ObjectSchema, Map<String, Object>>> predicate) {
		return new ObjectCheck(predicate);
	}

	/**
	 * Creates a check of the objects whose path starts with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static ObjectCheck whenObjectPathStartsWith(String... pathSegments) {
		return new ObjectCheck(
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toStartsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the objects whose path ends with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static ObjectCheck whenObjectPathEndsWith(String... pathSegments) {
		return new ObjectCheck(
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toEndsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the objects whose path contains the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static ObjectCheck whenObjectPathContains(String... pathSegments) {
		return new ObjectCheck(
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toContainsRegEx)
 		);
	}

	/**
	 * Creates a check of the objects whose path is the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static ObjectCheck whenObjectPathEquals(String... pathSegments) {
		return new ObjectCheck(
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toRegEx)
 		);
	}

// Indexed objects
	/**
	 * Creates a check of all the arrays.
	 *
	 * @param <I> the type of the elements of the arrays
	 * @return the check
	 */
	public static <I> IndexedObjectCheck<I> forAllIndexedObjects() {
		return whenIndexedObject(null);
	}

	/**
	 * Creates a check of the arrays that satisfy a predicate.
	 *
	 * @param <I> the type of the elements of the arrays
	 * @param predicate the predicate
	 * @return the check
	 */
	public static <I> IndexedObjectCheck<I> whenIndexedObject(Predicate<Path.Validation.Context<ArraySchema, List<I>>> predicate) {
		return new IndexedObjectCheck<>(null, predicate);
	}

	/**
	 * Creates a check of the arrays whose path starts with the path formed by the given segments.
	 *
	 * @param <I> the type of the elements of the arrays
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static <I> IndexedObjectCheck<I> whenIndexedObjectPathStartsWith(String... pathSegments) {
		return new IndexedObjectCheck<>(
			null,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toStartsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays whose path ends with the path formed by the given segments.
	 *
	 * @param <I> the type of the elements of the arrays
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static <I> IndexedObjectCheck<I> whenIndexedObjectPathEndsWith(String... pathSegments) {
		return new IndexedObjectCheck<>(
			null,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toEndsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays whose path contains the path formed by the given segments.
	 *
	 * @param <I> the type of the elements of the arrays
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static <I> IndexedObjectCheck<I> whenIndexedObjectPathContains(String... pathSegments) {
		return new IndexedObjectCheck<>(
			null,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toContainsRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays whose path is the path formed by the given segments.
	 *
	 * @param <I> the type of the elements of the arrays
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static <I> IndexedObjectCheck<I> whenIndexedObjectPathEquals(String... pathSegments) {
		return new IndexedObjectCheck<>(
			null,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toRegEx)
 		);
	}

	// Indexed strings
	/**
	 * Creates a check of all the arrays of strings.
	 *
	 * @return the check
	 */
	public static IndexedObjectCheck<String> forAllIndexedStrings() {
		return whenIndexedStrings(null);
	}

	/**
	 * Creates a check of the arrays of strings that satisfy a predicate.
	 *
	 * @param predicate the predicate
	 * @return the check
	 */
	public static IndexedObjectCheck<String> whenIndexedStrings(Predicate<Path.Validation.Context<ArraySchema, List<String>>> predicate) {
		return new IndexedObjectCheck<>(StringSchema.class, predicate);
	}

	/**
	 * Creates a check of the arrays of strings whose path starts with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static IndexedObjectCheck<String> whenIndexedStringsPathStartsWith(String... pathSegments) {
		return new IndexedObjectCheck<>(
			StringSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toStartsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays of strings whose path ends with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static IndexedObjectCheck<String> whenIndexedStringsPathEndsWith(String... pathSegments) {
		return new IndexedObjectCheck<>(
			StringSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toEndsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays of strings whose path contains the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static IndexedObjectCheck<String> whenIndexedStringsPathContains(String... pathSegments) {
		return new IndexedObjectCheck<>(
			StringSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toContainsRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays of strings whose path is the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static IndexedObjectCheck<String> whenIndexedStringsPathEquals(String... pathSegments) {
		return new IndexedObjectCheck<>(
			StringSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toRegEx)
 		);
	}

	// Indexed integers
	/**
	 * Creates a check of all the arrays of integers.
	 *
	 * @return the check
	 */
	public static IndexedObjectCheck<Integer> forAllIndexedIntegers() {
		return whenIndexedIntegers(null);
	}

	/**
	 * Creates a check of the arrays of integers that satisfy a predicate.
	 *
	 * @param predicate the predicate
	 * @return the check
	 */
	public static IndexedObjectCheck<Integer> whenIndexedIntegers(Predicate<Path.Validation.Context<ArraySchema, List<Integer>>> predicate) {
		return new IndexedObjectCheck<>(IntegerSchema.class, predicate);
	}

	/**
	 * Creates a check of the arrays of integers whose path starts with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static IndexedObjectCheck<Integer> whenIndexedIntegersPathStartsWith(String... pathSegments) {
		return new IndexedObjectCheck<>(
			IntegerSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toStartsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays of integers whose path ends with the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static IndexedObjectCheck<Integer> whenIndexedIntegersPathEndsWith(String... pathSegments) {
		return new IndexedObjectCheck<>(
			IntegerSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toEndsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays of integers whose path contains the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static IndexedObjectCheck<Integer> whenIndexedIntegersPathContains(String... pathSegments) {
		return new IndexedObjectCheck<>(
			IntegerSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toContainsRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays of integers whose path is the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static IndexedObjectCheck<Integer> whenIndexedIntegersPathEquals(String... pathSegments) {
		return new IndexedObjectCheck<>(
			IntegerSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toRegEx)
 		);
	}

	// Indexed numbers
	/**
	 * Creates a check of all the arrays of numbers, integers included.
	 *
	 * @return the check
	 */
	public static IndexedObjectCheck<Number> forAllIndexedNumbers() {
		return whenIndexedNumbers(null);
	}

	/**
	 * Creates a check of the arrays of numbers, integers included that satisfy a predicate.
	 *
	 * @param predicate the predicate
	 * @return the check
	 */
	public static IndexedObjectCheck<Number> whenIndexedNumbers(Predicate<Path.Validation.Context<ArraySchema, List<Number>>> predicate) {
		return new IndexedObjectCheck<>(NumberSchema.class, predicate);
	}

	/**
	 * Creates a check of the arrays of numbers, integers included whose path starts with the path formed by the given
	 * segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static IndexedObjectCheck<Number> whenIndexedNumbersPathStartsWith(String... pathSegments) {
		return new IndexedObjectCheck<>(
			NumberSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toStartsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays of numbers, integers included whose path ends with the path formed by the given
	 * segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static IndexedObjectCheck<Number> whenIndexedNumbersPathEndsWith(String... pathSegments) {
		return new IndexedObjectCheck<>(
			NumberSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toEndsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays of numbers, integers included whose path contains the path formed by the given
	 * segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static IndexedObjectCheck<Number> whenIndexedNumbersPathContains(String... pathSegments) {
		return new IndexedObjectCheck<>(
			NumberSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toContainsRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays of numbers, integers included whose path is the path formed by the given segments.
	 *
	 * @param pathSegments the segments of the path
	 * @return the check
	 */
	public static IndexedObjectCheck<Number> whenIndexedNumbersPathEquals(String... pathSegments) {
		return new IndexedObjectCheck<>(
			NumberSchema.class,
			Abst.buildPathPredicate(Path.of(pathSegments), Path.INSTANCE::toRegEx)
 		);
	}

	// Indexed boolean
	/**
	 * Creates a check of all the arrays of booleans.
	 *
	 * @return the check
	 */
	public static IndexedObjectCheck<Boolean> forAllIndexedBooleans() {
		return whenIndexedBooleans(null);
	}

	/**
	 * Creates a check of the arrays of booleans that satisfy a predicate.
	 *
	 * @param predicate the predicate
	 * @return the check
	 */
	public static IndexedObjectCheck<Boolean> whenIndexedBooleans(Predicate<Path.Validation.Context<ArraySchema, List<Boolean>>> predicate) {
		return new IndexedObjectCheck<>(BooleanSchema.class, predicate);
	}

	/**
	 * Creates a check of the arrays of booleans whose path starts with the given path.
	 *
	 * @param path the path
	 * @return the check
	 */
	public static IndexedObjectCheck<Boolean> whenIndexedBooleansPathStartsWith(String path) {
		return new IndexedObjectCheck<>(
			BooleanSchema.class,
			Abst.buildPathPredicate(path, Path.INSTANCE::toStartsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays of booleans whose path ends with the given path.
	 *
	 * @param path the path
	 * @return the check
	 */
	public static IndexedObjectCheck<Boolean> whenIndexedBooleansPathEndsWith(String path) {
		return new IndexedObjectCheck<>(
			BooleanSchema.class,
			Abst.buildPathPredicate(path, Path.INSTANCE::toEndsWithRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays of booleans whose path contains the given path.
	 *
	 * @param path the path
	 * @return the check
	 */
	public static IndexedObjectCheck<Boolean> whenIndexedBooleansPathContains(String path) {
		return new IndexedObjectCheck<>(
			BooleanSchema.class,
			Abst.buildPathPredicate(path, Path.INSTANCE::toContainsRegEx)
 		);
	}

	/**
	 * Creates a check of the arrays of booleans whose path is the given path.
	 *
	 * @param path the path
	 * @return the check
	 */
	public static IndexedObjectCheck<Boolean> whenIndexedBooleansPathEquals(String path) {
		return new IndexedObjectCheck<>(
			BooleanSchema.class,
			Abst.buildPathPredicate(path, Path.INSTANCE::toRegEx)
 		);
	}

	/**
	 * The base class of the checks of a kind of node: objects ({@link ObjectCheck}), arrays
	 * ({@link IndexedObjectCheck}) and values ({@link LeafCheck}). A check selects the nodes whose JSON schema is of
	 * the type of the check and that satisfy the predicate given at its creation.
	 *
	 * @param <S> the type of the JSON schema of the nodes
	 * @param <T> the type of the values of the nodes
	 * @param <C> the type of the check itself
	 */
	abstract class Abst<S extends JsonSchema, T, C extends Abst<S, T, C>> implements Check<S, T, C> {
		Class<S> schemaClass;
		Predicate<Path.Validation.Context<S,T>> predicate;
		Consumer<Path.Validation.Context<S,T>> action;

		Abst(Class<S> jsonSchemaClass, Predicate<Path.Validation.Context<S,T>> predicate) {
			this.schemaClass = jsonSchemaClass;
			this.predicate = buildBasicPredicate(jsonSchemaClass);
			if (predicate != null) {
				this.predicate = this.predicate.and(predicate);
			}
		}

		Predicate<Path.Validation.Context<S,T>> buildBasicPredicate(Class<? extends JsonSchema> jsonSchemaClass) {
			return pathValidationContext -> jsonSchemaClass.isInstance(pathValidationContext.jsonSchema);
		}

		static <S extends JsonSchema, T> Predicate<Path.Validation.Context<S,T>> buildPathPredicate(String path, UnaryOperator<String> pathProcessor) {
			String pathRegEx = pathProcessor != null ?
						pathProcessor.apply(path) : path;
			return new Path.Predicate<Path.Validation.Context<S,T>>(path, pathRegEx) {
				@Override
				public boolean test(Path.Validation.Context<S, T> pathValidationContext) {
					return pathValidationContext.path.matches(pathRegEx);
				}

			};
		}

		@Override
		public synchronized C execute(Consumer<Path.Validation.Context<S,T>> action) {
			if (this.action != null) {
				this.action = this.action.andThen(action);
			} else {
				this.action = action;
			}
			return (C)this;
		}

	}

	/**
	 * A group of checks, created by the methods of {@link Check} for all the kinds of node, such as
	 * {@link Check#forAll()}: the validator registers each of its checks ({@link Validator#registerCheck(Check...)}).
	 * Unlike the other checks, {@link #execute(Consumer)} sets the action on each check of the group, replacing its
	 * actions, and it fails with a {@link ClassCastException} if the group contains another group.
	 */
	public static class Group implements Check<JsonSchema, Object, Group> {
		Collection<Check<?, ?, ?>> items;

		/**
		 * Creates a group of checks.
		 *
		 * @param items the checks
		 */
		public Group(Check<?, ?, ?>... items) {
			this.items = new ArrayList<>(Arrays.asList(items));
		}

		/**
		 * Creates a group of checks.
		 *
		 * @param items the checks
		 * @return the group
		 */
		public static Check.Group of(Check<?, ?, ?>... items) {
			return new Check.Group(items);
		}

		@Override
		public Check.Group execute(Consumer<Path.Validation.Context<JsonSchema, Object>> action) {
			for (Check<?, ?, ?> item : this.items) {
				((Abst<?, ?, ?>)item).action = (Consumer)action;
			}
			return this;
		}


	}

}