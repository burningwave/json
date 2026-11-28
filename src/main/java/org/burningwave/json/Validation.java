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
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import org.burningwave.Strings;
import org.burningwave.Throwables;

import com.fasterxml.jackson.module.jsonSchema.JsonSchema;
import com.fasterxml.jackson.module.jsonSchema.types.AnySchema;
import com.fasterxml.jackson.module.jsonSchema.types.ArraySchema;
import com.fasterxml.jackson.module.jsonSchema.types.BooleanSchema;
import com.fasterxml.jackson.module.jsonSchema.types.IntegerSchema;
import com.fasterxml.jackson.module.jsonSchema.types.NumberSchema;
import com.fasterxml.jackson.module.jsonSchema.types.ObjectSchema;
import com.fasterxml.jackson.module.jsonSchema.types.StringSchema;

/**
 * The configuration ({@link Validation.Config}) and the context ({@link Validation.Context}) of a validation of a JSON
 * object by a {@link Validator}, and the exception of a rejected value ({@link Validation.Exception}).
 */
public interface Validation {

	/**
	 * The configuration of a validation: the JSON object, the filters of the nodes and of the checks, the selected
	 * groups of checks, the behavior at the first rejected value and the logging:
	 * <pre>{@code
	 * Collection<Throwable> exceptions = validator.validate(
	 *     Validation.Config.forJsonObject(jsonObject)
	 *     .withPathFilter(pathValidationContext -> !pathValidationContext.getPath().startsWith("internal"))
	 *     .withCompleteValidation()
	 * );
	 * }</pre>
	 *
	 * @param <I> the type of the JSON object
	 */
	public static class Config<I> {
		private static final Predicate<Path.Validation.Context<?, ?>> DEFAULT_PATH_FILTER;
		private static final Function<Check<?, ?, ?>, Predicate<Path.Validation.Context<?, ?>>> DEFAULT_CHECK_FILTER;

		static {
			DEFAULT_PATH_FILTER =
				pathValidationContext ->
					true;
			DEFAULT_CHECK_FILTER = check ->
				pathValidationContext ->
					true;
		}

		I jsonObjectOrSupplier;
		Predicate<Path.Validation.Context<?, ?>> pathFilter;
		Function<Check<?, ?, ?>, Predicate<Path.Validation.Context<?, ?>>> checkFilter;
		boolean validateAll;
		int logMode;
		Collection<String> checkGroupIds;

		private Config(I jsonObject) {
			this.jsonObjectOrSupplier = jsonObject;
			this.pathFilter = DEFAULT_PATH_FILTER;
			this.checkFilter = DEFAULT_CHECK_FILTER;
			this.logMode = 1;
			this.checkGroupIds = new ArrayList<>();
		}

		/**
		 * Creates the configuration of the validation of a JSON object, which checks all the nodes with the checks
		 * registered without a group, stops at the first rejected value and logs the failures.
		 *
		 * @param <I> the type of the JSON object
		 * @param jsonObject the JSON object, a {@link java.util.function.Supplier} of it, or its {@link ObjectHandler}
		 * @return the configuration
		 */
		public static <I> Config<I> forJsonObject(I jsonObject) {
			return new Config<>(jsonObject);
		}

		/**
		 * Sets the filter of the nodes: a node that it does not accept is not checked, and neither are its descendants.
		 * The filter applies only to the validation of an object of a class.
		 *
		 * @param pathFilter the filter
		 * @return this configuration
		 */
		public Config<I> withPathFilter(Predicate<Path.Validation.Context<?, ?>> pathFilter) {
			this.pathFilter = pathFilter;
			return this;
		}

		/**
		 * Sets the filter of the checks, which returns for each check the predicate of the nodes on which the check can
		 * be executed. The filter applies only to the validation of an object of a class.
		 *
		 * @param checkFilter the filter
		 * @return this configuration
		 */
		public Config<I> withCheckFilter(Function<Check<?, ?, ?>, Predicate<Path.Validation.Context<?, ?>>> checkFilter) {
			this.checkFilter = checkFilter;
			return this;
		}

		/**
		 * Makes the validation go on after a rejected value and collect the exceptions of all the rejected values,
		 * which {@link Validator#validate(Validation.Config)} returns.
		 *
		 * @return this configuration
		 */
		public Config<I> withCompleteValidation() {
			this.validateAll = true;
			return this;
		}

		/**
		 * Makes the validation stop at the first rejected value, whose exception is thrown even though it is not
		 * declared: this is the default.
		 *
		 * @return this configuration
		 */
		public Config<I> withExitStrategyAtFirstError() {
			this.validateAll = false;
			return this;
		}

		/**
		 * Selects groups of checks ({@link Validator#registerCheck(String, Check...)}): the validation executes the
		 * checks of the selected groups instead of the checks registered without a group, see
		 * {@link Validator#computeChecks(java.util.Collection, java.util.Map, java.util.Collection)}.
		 *
		 * @param checkGroupIds the identifiers of the groups
		 * @return this configuration
		 */
		public Config<I> withTheseChecks(String... checkGroupIds) {
			this.checkGroupIds.addAll(Arrays.asList(checkGroupIds));
			return this;
		}

		/**
		 * Disables the logging of the validation.
		 *
		 * @return this configuration
		 */
		public Config<I> disableLogging() {
			this.logMode = 0;
			return this;
		}

		/**
		 * Enables the detailed logging of the validation, at the debug level: the start and the end of the validation
		 * of each node with checks, and the nodes skipped or without checks. By default only the failures are logged.
		 *
		 * @return this configuration
		 */
		public Config<I> enableDeepLogging() {
			this.logMode = 2;
			return this;
		}

		boolean isDeepLoggingEnabled() {
			return logMode == 2;
		}

		boolean isErrorLoggingEnabled() {
			return isDeepLoggingEnabled() || logMode == 1;
		}

		Collection<String> getGroupIds() {
			return checkGroupIds;
		}
	}

	/**
	 * The context of a validation, shared by the contexts of the validation of its nodes
	 * ({@link Path.Validation.Context}): it holds the configuration, the handler of the root of the JSON object, the
	 * checks and the exceptions collected.
	 */
	public static class Context {
		static final String MOCK_SCHEMA_LABEL;
		/**
		 * The logger of SLF4J, an {@code org.slf4j.Logger}, or {@code null} if SLF4J is not in the class path.
		 */
		protected static final Object logger;

		static {
			logger = SLF4J.INSTANCE.tryToInitLogger(Context.class);
			MOCK_SCHEMA_LABEL = Strings.INSTANCE.toStringWithRandomUUIDSuffix("schemaMock");
		}

		final Function<Path.Validation.Context<?, ?>, Function<String, Function<String, Function<Object[], Throwable>>>> exceptionBuilder;
		final Validation.Config<?> validationConfig;
		final ObjectHandler inputHandler;
		final Collection<Throwable> exceptions;
		final Function<Path.Validation.Context<?, ?>, Consumer<Throwable>> exceptionAdder;
		final Collection<ObjectCheck> objectChecks;
		final Collection<IndexedObjectCheck<?>> indexedObjectChecks;
		final Collection<LeafCheck<?, ?>> leafChecks;

		Context(
				Function<Path.Validation.Context<?, ?>, Function<String, Function<String, Function<Object[], Throwable>>>> exceptionBuilder,
			Validation.Config<?> validationConfig,
			ObjectHandler jsonObjectWrapper,
			Collection<ObjectCheck> objectChecks,
			Collection<IndexedObjectCheck<?>> indexedObjectChecks,
			Collection<LeafCheck<?, ?>> leafChecks
		) {
			this.exceptionBuilder = exceptionBuilder;
			this.validationConfig = validationConfig;
			this.inputHandler = jsonObjectWrapper;
			this.exceptions = validationConfig.validateAll ? new ArrayList<>() : null;
			this.exceptionAdder = validationConfig.validateAll ?
				pathValidationContext -> exceptions::add :
				pathValidationContext -> exc -> {
					if (logger != null && validationConfig.isErrorLoggingEnabled()) {
						((org.slf4j.Logger)logger).debug(
							"Validation of path {} failed",
							pathValidationContext.path
						);
					}
					Throwables.INSTANCE.throwException(exc);
				};
			this.objectChecks = objectChecks;
			this.indexedObjectChecks = indexedObjectChecks;
			this.leafChecks = leafChecks;
		}

		void rejectValue(
			Path.Validation.Context<?, ?> pathValidationContext,
			String checkType,
			String message,
			Object... messageArgs
		) {
			exceptionAdder.apply(
				pathValidationContext
			).accept(
				exceptionBuilder
				.apply(pathValidationContext)
				.apply(checkType)
				.apply(message)
				.apply(messageArgs)
			);
		}

		boolean checkValue(JsonSchema jsonSchema, Object value) {
			if (value == null) {
				return true;
			}
			if (jsonSchema instanceof ArraySchema) {
				if (!(value instanceof Collection)) {
					return false;
				}
				JsonSchema itemsSchema = ((ArraySchema)jsonSchema).getItems().asSingleItems().getSchema();
				if (itemsSchema != null) {
					for (Object item : (Collection<?>)value) {
						if (item != null && !checkUnindexedObject(itemsSchema, item)) {
							return false;
						}
					}
				}
				return true;
			}
			return checkUnindexedObject(jsonSchema, value);
		}

		private boolean checkUnindexedObject(JsonSchema jsonSchema, Object value) {
			return (jsonSchema instanceof ObjectSchema && value instanceof Map) ||
				(jsonSchema instanceof StringSchema && value instanceof String) ||
				(jsonSchema instanceof IntegerSchema && value instanceof Integer) ||
				(jsonSchema instanceof NumberSchema && !(jsonSchema instanceof IntegerSchema) && value instanceof Number) ||
				(jsonSchema instanceof BooleanSchema && value instanceof Boolean) ||
				(jsonSchema instanceof AnySchema && !(value instanceof Map) && !(value instanceof Collection));
		}

		/**
		 * Returns the handler of the root of the validated object.
		 *
		 * @return the handler
		 */
		public ObjectHandler getInputHandler() {
			return inputHandler;
		}

	}

	/**
	 * The exception of a value rejected by a check, built by the default builder of the exceptions of the validator
	 * ({@link Validator#DEFAULT_EXCEPTION_BUILDER}): its message is the path of the node, a colon and the message of
	 * the check.
	 */
	public static class Exception extends RuntimeException {
		private static final long serialVersionUID = 391707186751457489L;

		/**
		 * The path of the node whose value is rejected.
		 */
		protected final String path;
		/**
		 * The type of the check that rejects the value.
		 */
		protected final String checkType;

		/**
		 * Creates the exception of a rejected value.
		 *
		 * @param path the path of the node
		 * @param checkType the type of the check, such as {@code IS_NULL}
		 * @param message the message of the check
		 */
		public Exception(String path, String checkType, String message) {
			super(path + ": " + message);
			this.path = path;
			this.checkType = checkType;
		}

		/**
		 * Returns the path of the node whose value is rejected.
		 *
		 * @return the path
		 */
		public String getPath() {
			return path;
		}

		/**
		 * Returns the type of the check that rejects the value.
		 *
		 * @return the type of the check
		 */
		public String getCheckType() {
			return this.checkType;
		}

	}

}
