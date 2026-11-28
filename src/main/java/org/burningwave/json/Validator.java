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

import static org.burningwave.json.Path.Segment.root;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.burningwave.Strings;
import org.burningwave.Throwables;
import org.json.JSONException;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.module.jsonSchema.JsonSchema;
import com.fasterxml.jackson.module.jsonSchema.types.AnySchema;
import com.fasterxml.jackson.module.jsonSchema.types.ArraySchema;
import com.fasterxml.jackson.module.jsonSchema.types.ArraySchema.Items;
import com.fasterxml.jackson.module.jsonSchema.types.ArraySchema.SingleItems;
import com.fasterxml.jackson.module.jsonSchema.types.BooleanSchema;
import com.fasterxml.jackson.module.jsonSchema.types.IntegerSchema;
import com.fasterxml.jackson.module.jsonSchema.types.NumberSchema;
import com.fasterxml.jackson.module.jsonSchema.types.ObjectSchema;
import com.fasterxml.jackson.module.jsonSchema.types.StringSchema;

/**
 * Validates JSON objects with the checks registered in it ({@link Check}). An object of a class is visited along the
 * JSON schema of its class ({@link SchemaHolder}), and each object, array and value is passed to the checks of its kind
 * ({@link ObjectCheck}, {@link IndexedObjectCheck}, {@link LeafCheck}) that select it; a map, a collection of maps or a
 * simple value has no schema, and each check is applied to the nodes whose value has the type of the check. A check
 * rejects a value with {@link Path.Validation.Context#rejectValue(String, String, Object...)}: the rejection becomes an
 * exception, which the validation collects or throws ({@link Validation.Config}):
 * <pre>{@code
 * Validator validator = Facade.create().validator();
 * validator.registerCheck(
 *     Check.forAll().checkMandatory(),
 *     Check.forAllStringValues().execute(pathValidationContext -> {
 *         String value = pathValidationContext.getRawValue();
 *         if (value != null && value.trim().isEmpty()) {
 *             pathValidationContext.rejectValue("IS_EMPTY", "is empty");
 *         }
 *     })
 * );
 * Collection<Throwable> exceptions = validator.validate(
 *     Validation.Config.forJsonObject(jsonObject).withCompleteValidation()
 * );
 * }</pre>
 */
@SuppressWarnings({"unchecked"})
public class Validator {
	/**
	 * The default builder of the exceptions of the rejected values. A builder is a chain of functions that take, one
	 * after another, the context of the validation of the node, the type of the check, the message and the arguments of
	 * the message, and return the exception: this one returns a {@link Validation.Exception} with the path of the node,
	 * the type of the check and the message, whose {@code {}} placeholders are replaced by the arguments.
	 */
	public static final Function<Path.Validation.Context<?, ?>, Function<String, Function<String, Function<Object[], Throwable>>>> DEFAULT_EXCEPTION_BUILDER;


	private static final String DEFAULT_LEAF_CHECKS_ID;
	private static final String DEFAULT_OBJECT_CHECKS_ID;
	private static final String DEFAULT_INDEXED_OBJECT_CHECKS_ID;
	/**
	 * The logger of SLF4J, an {@code org.slf4j.Logger}, or {@code null} if SLF4J is not in the class path.
	 */
	protected static final Object logger;

	static {
		DEFAULT_LEAF_CHECKS_ID = Strings.INSTANCE.toStringWithRandomUUIDSuffix("defaultLeafChecks");
		DEFAULT_OBJECT_CHECKS_ID = Strings.INSTANCE.toStringWithRandomUUIDSuffix("defaultObjectChecks");
		DEFAULT_INDEXED_OBJECT_CHECKS_ID = Strings.INSTANCE.toStringWithRandomUUIDSuffix("defaultIndexedObjectChecks");
		DEFAULT_EXCEPTION_BUILDER = pathValidationContext -> checkType -> message -> messageArguments -> {
			Strings.INSTANCE.compile(checkType, messageArguments);
			return new Validation.Exception(
				pathValidationContext.getPath(), checkType, Strings.INSTANCE.compile(message, messageArguments)
			);
		};
		logger = SLF4J.INSTANCE.tryToInitLogger(Validator.class);
	}



	/**
	 * The object mapper, which converts the objects of the classes into maps and lists.
	 */
	protected final ObjectMapper objectMapper;
	/**
	 * The holder of the JSON schemas of the classes.
	 */
	protected final SchemaHolder schemaHolder;
	/**
	 * The builder of the exceptions of the rejected values, see {@link #DEFAULT_EXCEPTION_BUILDER}.
	 */
	protected Function<Path.Validation.Context<?, ?>, Function<String, Function<String, Function<Object[], Throwable>>>> exceptionBuilder;
	/**
	 * The checks of the objects, for the identifier of their group: the checks registered without a group are under an
	 * identifier generated by the validator.
	 */
	protected final Map<String, Collection<ObjectCheck>> objectChecks;
	/**
	 * The checks of the arrays, for the identifier of their group: the checks registered without a group are under an
	 * identifier generated by the validator.
	 */
	protected final Map<String, Collection<IndexedObjectCheck<?>>> indexedObjectChecks;
	/**
	 * The checks of the values, for the identifier of their group: the checks registered without a group are under an
	 * identifier generated by the validator.
	 */
	protected final Map<String, Collection<LeafCheck<?, ?>>> leafChecks;
	/**
	 * The checks of the values registered without a group.
	 */
	protected final Collection<LeafCheck<?, ?>> defaultLeafChecks;
	/**
	 * The checks of the objects registered without a group.
	 */
	protected final Collection<ObjectCheck> defaultObjectChecks;
	/**
	 * The checks of the arrays registered without a group.
	 */
	protected final Collection<IndexedObjectCheck<?>> defaultIndexedObjectChecks;

	/**
	 * Creates a validator that uses the given object mapper and a new holder of the JSON schemas.
	 *
	 * @param objectMapper the object mapper
	 */
	public Validator(
		ObjectMapper objectMapper
	) {
		this(objectMapper, new SchemaHolder(objectMapper), DEFAULT_EXCEPTION_BUILDER);
	}

	/**
	 * Creates a validator that uses a holder of the JSON schemas and its object mapper.
	 *
	 * @param schemaHolder the holder of the JSON schemas
	 */
	public Validator(
		SchemaHolder schemaHolder
	) {
		this(
			schemaHolder.objectMapper,
			schemaHolder,
			DEFAULT_EXCEPTION_BUILDER
		);
	}

	/**
	 * Creates a validator that uses a holder of the JSON schemas, its object mapper and a builder of the exceptions.
	 *
	 * @param schemaHolder the holder of the JSON schemas
	 * @param exceptionBuilder the builder of the exceptions of the rejected values, see
	 * {@link #DEFAULT_EXCEPTION_BUILDER}
	 */
	public Validator(
		SchemaHolder schemaHolder,
		Function<Path.Validation.Context<?, ?>, Function<String, Function<String, Function<Object[], Throwable>>>> exceptionBuilder
	) {
		this(
			schemaHolder.objectMapper,
			schemaHolder,
			exceptionBuilder
		);
	}

	/**
	 * Creates a validator.
	 *
	 * @param objectMapper the object mapper
	 * @param schemaHolder the holder of the JSON schemas
	 * @param exceptionBuilder the builder of the exceptions of the rejected values, see
	 * {@link #DEFAULT_EXCEPTION_BUILDER}
	 */
	public Validator(
		ObjectMapper objectMapper,
		SchemaHolder schemaHolder,
		Function<Path.Validation.Context<?, ?>, Function<String, Function<String, Function<Object[], Throwable>>>> exceptionBuilder
	) {
		this.objectMapper = objectMapper;
		this.schemaHolder = schemaHolder;
		this.exceptionBuilder = exceptionBuilder;
		this.leafChecks = new LinkedHashMap<>();
		this.leafChecks.put(
			DEFAULT_LEAF_CHECKS_ID,
			this.defaultLeafChecks = new ArrayList<>()
		);
		this.objectChecks = new LinkedHashMap<>();
		this.objectChecks.put(
			DEFAULT_OBJECT_CHECKS_ID,
			this.defaultObjectChecks = new ArrayList<>()
		);
		this.indexedObjectChecks = new LinkedHashMap<>();
		this.indexedObjectChecks.put(
			DEFAULT_INDEXED_OBJECT_CHECKS_ID,
			this.defaultIndexedObjectChecks = new ArrayList<>()
		);
	}

	/**
	 * Sets the builder of the exceptions of the rejected values.
	 *
	 * @param exceptionBuilder the builder, see {@link #DEFAULT_EXCEPTION_BUILDER}
	 */
	public void setExceptionBuilder(Function<Path.Validation.Context<?, ?>, Function<String, Function<String, Function<Object[], Throwable>>>> exceptionBuilder) {
		this.exceptionBuilder = exceptionBuilder;
	}

	/**
	 * Registers checks without a group: they are executed by the validations that do not select groups
	 * ({@link Validation.Config#withTheseChecks(String...)}). A {@link Check.Group} registers each of its checks.
	 *
	 * @param items the checks
	 * @return this validator
	 * @throws IllegalArgumentException if a check is not of a known kind
	 */
	public synchronized Validator registerCheck(Check<?, ?, ?>... items) {
		return registerCheck(null, items);
	}

	/*
	 * L'ordine di esecuzione controlli rispetta l'ordine in cui vengono registrati
	 * qualora l'input fornito sia di tipo raw (Map, Collection o tipi primitivi).
	 * Qualora l'input è invece rappresentato da un'oggetto di una classe
	 * non raw l'ordine in cui vengono eseguiti i controlli segue l'ordine
	 * in cui vengono definiti i campi all'interno di tale classe
	 */
	/**
	 * Registers checks in a group, or without a group if its identifier is {@code null}. A {@link Check.Group}
	 * registers each of its checks. In the validation of a map, a collection of maps or a value, the checks are applied
	 * in the order in which they are registered; in the validation of an object of a class, they follow the order in
	 * which the properties are declared in the class.
	 *
	 * @param checkGroupId the identifier of the group, or {@code null}
	 * @param items the checks
	 * @return this validator
	 * @throws IllegalArgumentException if a check is not of a known kind
	 */
	public synchronized Validator registerCheck(
		String checkGroupId,
		Check<?, ?, ?>... items
	) {
		for (Check<?, ?, ?> item : items) {
			Map<String, ?> checkMap = null;
			String defaultCheckListName = null;
			if (item instanceof ObjectCheck) {
				checkMap = this.objectChecks;
				defaultCheckListName = DEFAULT_OBJECT_CHECKS_ID;
			} else if (item instanceof IndexedObjectCheck) {
				checkMap = this.indexedObjectChecks;
				defaultCheckListName = DEFAULT_INDEXED_OBJECT_CHECKS_ID;
			} else if (item instanceof LeafCheck) {
				checkMap = this.leafChecks;
				defaultCheckListName = DEFAULT_LEAF_CHECKS_ID;
			}
			if (item instanceof Check.Group) {
				for (Check<?, ?, ?> nestedItem : ((Check.Group)item).items) {
					registerCheck(checkGroupId, nestedItem);
				}
			} else if (checkMap != null) {
				String classNameForRegistration = checkGroupId != null? checkGroupId : defaultCheckListName;
				Collection<Check<?, ?, ?>> checkList =
					((Map<String, Collection<Check<?, ?, ?>>>)checkMap)
						.computeIfAbsent(classNameForRegistration, clsName -> new ArrayList<>());
				checkList.add(item);
			} else {
				throw new IllegalArgumentException(item + " is not a valid check type");
			}
		}
		return this;
	}

	/**
	 * Validates a JSON object with the default configuration ({@link Validation.Config#forJsonObject(Object)}): the
	 * validation stops at the first rejected value, whose exception is thrown even though it is not declared.
	 *
	 * @param jsonObject the JSON object, a {@link java.util.function.Supplier} of it, or its {@link ObjectHandler}
	 * @return {@code null}, since with this configuration the exceptions are thrown
	 */
	public Collection<Throwable> validate(Object jsonObject) {
		return validate(Validation.Config.forJsonObject(jsonObject));
	}

	/**
	 * Validates a JSON object as configured. The object, given as it is, through a {@link java.util.function.Supplier}
	 * or as an {@link ObjectHandler}, is wrapped in a handler: if its value is an object of a class, it is visited
	 * along the JSON schema of the class, otherwise it is validated by {@link #validateRaw(Validation.Context)}.
	 *
	 * @param <I> the type of the JSON object
	 * @param config the configuration of the validation
	 * @return the exceptions of the rejected values if the validation is complete
	 * ({@link Validation.Config#withCompleteValidation()}), otherwise {@code null}, since the first exception is thrown
	 * even though it is not declared
	 */
	public <I> Collection<Throwable> validate(
		Validation.Config<I> config
	) {
		try {
			Object jsonObject = config.jsonObjectOrSupplier;
			if (jsonObject instanceof Supplier) {
				jsonObject = ((Supplier<?>)config.jsonObjectOrSupplier).get();
			}
			ObjectHandler objectHandler;
			if (jsonObject instanceof ObjectHandler) {
				objectHandler = (ObjectHandler)jsonObject;
			} else {
				objectHandler = ObjectHandler.create(objectMapper, jsonObject);
			}
			Validation.Context validationContext = createValidationContext(
				config,
				objectHandler
			);
			if (ObjectHandler.isConvertible(objectHandler.getValue())) {
				validate(
					root,
					schemaHolder.getJsonSchema(objectHandler.getValue()),
					objectHandler.getRawValue(),
					validationContext
				);
			} else {
				validateRaw(
					validationContext
				);
			}
			return validationContext.exceptions;
		} catch (JSONException exc) {
			return Throwables.INSTANCE.throwException(exc);
		}
	}

	/**
	 * Validates a map, a collection of maps or a simple value, which have no JSON schema: it applies the checks of the
	 * objects, then those of the arrays and then those of the values, each one with an empty schema of its type
	 * ({@link #buildSchemaMock(Class, Class)}). The path filter and the check filter of the configuration are not
	 * applied.
	 *
	 * @param validationContext the context of the validation
	 */
	protected void validateRaw(Validation.Context validationContext) {
		validateRaw(
			validationContext,
			validationContext.objectChecks,
			check -> buildSchemaMock(check.schemaClass, null)
		);
		validateRaw(
			validationContext,
			(Collection)validationContext.indexedObjectChecks,
			(Function)check -> buildSchemaMock(((IndexedObjectCheck)check).schemaClass, ((IndexedObjectCheck)check).itemsSchemaClass)
		);
		validateRaw(
			validationContext,
			(Collection)validationContext.leafChecks,
			(Function)check -> buildSchemaMock(((LeafCheck)check).schemaClass, null)
		);
	}

	/**
	 * Applies checks of a kind to a map, a collection of maps or a simple value, one after another, with
	 * {@link #processCheck(Validation.Context, Function, Check.Abst)}.
	 *
	 * @param <S> the type of the JSON schemas of the checks
	 * @param <T> the type of the values of the nodes
	 * @param <C> the type of the checks
	 * @param validationContext the context of the validation
	 * @param checkList the checks
	 * @param schemaMockBuilder the builder of the empty schema of the type of a check
	 */
	protected <S extends JsonSchema, T, C extends Check.Abst<S, T, C>> void validateRaw(
		Validation.Context validationContext,
		Collection<C> checkList,
		Function<C, S> schemaMockBuilder
	) {
		for (C check : checkList) {
			processCheck(validationContext, schemaMockBuilder, check);
		}
	}

	/**
	 * Applies a check whose predicate is a path predicate: it finds the nodes whose paths match the regular expressions
	 * of the predicate and executes the actions of the check on those that satisfy the predicate, after rejecting, with
	 * the check type {@code UNEXPECTED_TYPE}, the value of a node that does not have the type of the check. If no node
	 * matches, it executes the actions once for each path of the predicate, with a {@code null} value.
	 *
	 * @param <S> the type of the JSON schema of the check
	 * @param <T> the type of the values of the nodes
	 * @param <C> the type of the check
	 * @param validationContext the context of the validation
	 * @param schemaMockBuilder the builder of the empty schema of the type of the check
	 * @param check the check
	 * @deprecated the validator does not use this method: it applies every check, the checks of the paths included,
	 * with {@link #processCheck(Validation.Context, Function, Check.Abst)}
	 */
	@Deprecated
	protected <S extends JsonSchema, T, C extends Check.Abst<S, T, C>> void processPathCheck(
		Validation.Context validationContext,
		Function<C, S> schemaMockBuilder,
		C check
	) {
		Path.Predicate<Path.Validation.Context<S,T>> pathPredicate =
			(Path.Predicate<Path.Validation.Context<S,T>>) check.predicate;
		Collection<ObjectHandler> objectHandlers = new ArrayList<>();
		Collection<Map.Entry<String, String>> pathForRegExColl = pathPredicate.pathForRegEx;
		for (Map.Entry<String, String> pathForRegEx : pathForRegExColl) {
			objectHandlers.addAll(validationContext.inputHandler.newFinder().findForPathMatches(pathForRegEx.getValue()));
		}
		if (!objectHandlers.isEmpty()) {
			for (ObjectHandler objectHandler : objectHandlers) {
				Path.Validation.Context<S,T> pathValidationContext =
					new Path.Validation.Context<>(
						validationContext,
						objectHandler.path,
						schemaMockBuilder.apply(check),
						objectHandler.rawValue
					);
				if (pathPredicate.test(pathValidationContext)) {
					check.action.accept(pathValidationContext);
				}
			}
		} else {
			for (Map.Entry<String, String> pathForRegEx : pathForRegExColl) {
				Path.Validation.Context<S,T> pathValidationContext =
					new Path.Validation.Context<>(validationContext, pathForRegEx.getKey(), schemaMockBuilder.apply(check), null);
				check.action.accept(pathValidationContext);
			}
		}
	}

	/**
	 * Applies a check to each node whose value has the type of the check, executing its actions on the nodes that
	 * satisfy its predicate. A {@code null} value has every type; any other value must be:
	 * <ul>
	 * <li>a map, for the checks of the objects;</li>
	 * <li>a collection, for the checks of the arrays, whose elements that are not {@code null} must have the type of
	 * the elements of the check, if it has one;</li>
	 * <li>neither a map nor a collection, for the checks of the values of any type;</li>
	 * <li>a string, an {@link Integer}, a {@link Number} or a {@link Boolean}, for the checks of the strings, of the
	 * integers, of the numbers and of the booleans.</li>
	 * </ul>
	 *
	 * @param <S> the type of the JSON schema of the check
	 * @param <T> the type of the values of the nodes
	 * @param <C> the type of the check
	 * @param validationContext the context of the validation
	 * @param schemaMockBuilder the builder of the empty schema of the type of the check
	 * @param check the check
	 */
	protected <S extends JsonSchema, T, C extends Check.Abst<S, T, C>> void processCheck(
		Validation.Context validationContext,
		Function<C, S> schemaMockBuilder,
		C check
	) {
		Collection<ObjectHandler> objectHandlers = validationContext.inputHandler.newFinder().findForPathMatches(".*?");
		S schemaMock = schemaMockBuilder.apply(check);
		for (ObjectHandler objectHandler : objectHandlers) {
			if (validationContext.checkValue(schemaMock, objectHandler.rawValue)) {
				Path.Validation.Context<S,T> pathValidationContext =
					new Path.Validation.Context<>(
						validationContext,
						objectHandler.path,
						schemaMock,
						objectHandler.rawValue
					);
				if (check.predicate.test(pathValidationContext)) {
					check.action.accept(pathValidationContext);
				}
			}
		}
	}

	/**
	 * Builds an empty JSON schema of a type, marked as built by the validator: an object, a string, an integer, a
	 * number, a boolean, an array, whose items have an empty schema of the nested type, or, for {@link JsonSchema}
	 * itself, a schema of any type ({@link AnySchema}).
	 *
	 * @param <S> the type of the schema
	 * @param schemaClass the type of the schema, or {@code null}
	 * @param nestedTypeSchema the type of the schema of the items of an array, or {@code null}
	 * @return the schema, or {@code null} for a type that is none of those
	 */
	protected <S extends JsonSchema> S buildSchemaMock(Class<S> schemaClass, Class<? extends JsonSchema> nestedTypeSchema) {
		S schema = null;
		if (schemaClass != null) {
			if (schemaClass.equals(ObjectSchema.class)) {
				schema = (S)new ObjectSchema();
			} else if (schemaClass.equals(StringSchema.class)) {
				schema = (S)new StringSchema();
			} else if (schemaClass.equals(IntegerSchema.class)) {
				schema = (S)new IntegerSchema();
			} else if (schemaClass.equals(NumberSchema.class)) {
				schema = (S)new NumberSchema();
			} else if (schemaClass.equals(BooleanSchema.class)) {
				schema = (S)new BooleanSchema();
			} else if (schemaClass.equals(ArraySchema.class)) {
				ArraySchema arraySchema = new ArraySchema();
				SingleItems singleItems = new SingleItems(buildSchemaMock(nestedTypeSchema, null));
				arraySchema.setItems(new Items() {
					@Override
					public SingleItems asSingleItems() {
						return singleItems;
					}
				});
				schema = (S)arraySchema;
			} else if (schemaClass.equals(JsonSchema.class)) {
				schema = (S)new AnySchema();
			}
			if (schema != null) {
				schema.setDescription(Validation.Context.MOCK_SCHEMA_LABEL);
			}
		}
		return schema;
	}

	/**
	 * Validates a node of an object of a class along its JSON schema: an object, an array or a value.
	 *
	 * @param <I> the type of the elements of an array
	 * @param path the path of the node
	 * @param jsonSchema the schema of the node
	 * @param jsonObject the raw value of the node
	 * @param validationContext the context of the validation
	 */
	protected <I> void validate(
		String path,
		JsonSchema jsonSchema,
		Object jsonObject,
		Validation.Context validationContext
	) {
		if (jsonSchema instanceof ObjectSchema) {
			validate(
				path,
				(ObjectSchema)jsonSchema,
				(Map<String, Object>)jsonObject,
				validationContext
			);
		} else if (jsonSchema instanceof ArraySchema) {
			validate(
				path,
				(ArraySchema)jsonSchema,
				(Collection<I>)jsonObject,
				validationContext
			);
		} else {
			validateValue(
				path,
				jsonSchema,
				jsonObject,
				validationContext
			);
		}
	}

	/**
	 * Validates an object node: if the path filter of the configuration accepts it, this method applies the checks of
	 * the objects and then validates each property of the schema, in its order; otherwise it skips the node and its
	 * properties.
	 *
	 * @param path the path of the node
	 * @param jsonSchema the schema of the node
	 * @param jSonObject the raw value of the node, a map of its properties
	 * @param validationContext the context of the validation
	 */
	protected void validate(
		String path,
		ObjectSchema jsonSchema,
		Map<String, Object> jSonObject,
		Validation.Context validationContext
	) {
		Path.Validation.Context<ObjectSchema,Map<String, Object>> pathValidationContext =
			new Path.Validation.Context<>(validationContext, path, jsonSchema, jSonObject);
		if (validationContext.validationConfig.pathFilter.test(pathValidationContext)) {
			tryToExecuteChecks(
				validationContext.objectChecks,
				pathValidationContext
			);
			for (Map.Entry<String, JsonSchema> descriptor : jsonSchema.getProperties().entrySet()) {
				JsonSchema iteratedItemSchema = descriptor.getValue();
				String iteratedPath = (!path.isEmpty() ?
					path + "." :
					path
				) + descriptor.getKey();
				validate(
					iteratedPath,
					iteratedItemSchema,
					getObject(
						() -> jSonObject::get,
						descriptor.getKey()
					),
					validationContext
				);
			}
		} else {
			logSkippingValidation(pathValidationContext);
		}
	}

	/**
	 * Returns the value of a property of a map, or {@code null} if the map is {@code null}.
	 *
	 * @param <I> the type of the value
	 * @param fieldRetriever the supplier of the function that reads a property of the map
	 * @param fieldName the name of the property
	 * @return the value, or {@code null}
	 */
	protected <I> I getObject(Supplier<Function<String, I>> fieldRetriever, String fieldName) {
		try {
			return fieldRetriever.get().apply(fieldName);
		} catch (NullPointerException exc) {

		}
		return null;
	}

	/**
	 * Validates an array node: if the path filter of the configuration accepts it, this method applies the checks of
	 * the arrays and then validates each element with the schema of the items; otherwise it skips the node and its
	 * elements. A {@code null} array is validated as an array with a single {@code null} element.
	 *
	 * @param <I> the type of the elements
	 * @param <S> the type of the JSON schemas of the checks
	 * @param <T> the type of the values of the nodes
	 * @param <C> the type of the checks
	 * @param path the path of the node
	 * @param jsonSchema the schema of the node
	 * @param jSonObject the raw value of the node, a collection of its elements
	 * @param validationContext the context of the validation
	 */
	protected <I, S extends JsonSchema, T, C extends Check.Abst<S, T, C>> void validate(
		String path,
		ArraySchema jsonSchema,
		Collection<I> jSonObject,
		Validation.Context validationContext
	) {
		Path.Validation.Context<ArraySchema,?> pathValidationContext =
			new Path.Validation.Context<>(validationContext, path, jsonSchema, jSonObject);
		if (validationContext.validationConfig.pathFilter.test(pathValidationContext)) {
			Stream<I> indexedObjectStream = jSonObject != null?
				(jSonObject).stream():
				Stream.of((I)null);
			Collection<C> checkList = (Collection<C>)validationContext.indexedObjectChecks;
			tryToExecuteChecks(
				checkList,
				(Path.Validation.Context<S, T>)pathValidationContext
			);
			JsonSchema itemSchema = jsonSchema.getItems().asSingleItems().getSchema();
			AtomicInteger index = new AtomicInteger(0);
			indexedObjectStream.forEach(value ->
				validate(
					path +"[" + index.getAndIncrement() + "]",
					itemSchema,
					value,
					validationContext
				)
			);
		} else {
			logSkippingValidation(pathValidationContext);
		}
	}

	/**
	 * Validates a value node: if the path filter of the configuration accepts it, this method applies the checks of the
	 * values, otherwise it skips the node.
	 *
	 * @param <S> the type of the JSON schemas of the checks
	 * @param <T> the type of the value
	 * @param <C> the type of the checks
	 * @param path the path of the node
	 * @param jsonSchema the schema of the node
	 * @param value the raw value of the node
	 * @param validationContext the context of the validation
	 */
	protected <S extends JsonSchema, T, C extends Check.Abst<S, T, C>> void validateValue(
		String path,
		JsonSchema jsonSchema,
		Object value,
		Validation.Context validationContext
	) {
		Path.Validation.Context<?, ?> pathValidationContext = new Path.Validation.Context<>(validationContext, path, jsonSchema, value);
		if (validationContext.validationConfig.pathFilter.test(pathValidationContext)) {
			Collection<C> checkList = (Collection<C>)validationContext.leafChecks;
			tryToExecuteChecks(
				checkList,
				(Path.Validation.Context<S, T>)pathValidationContext
			);
		} else {
			logSkippingValidation(pathValidationContext);
		}
	}

	/**
	 * Executes on a node the checks that the check filter of the configuration accepts and whose predicate the node
	 * satisfies, in their order, and logs the result as the configuration requires.
	 *
	 * @param <S> the type of the JSON schemas of the checks
	 * @param <T> the type of the value of the node
	 * @param <C> the type of the checks
	 * @param checkList the checks
	 * @param pathValidationContext the context of the validation of the node
	 */
	protected <S extends JsonSchema, T, C extends Check.Abst<S, T, C>> void tryToExecuteChecks(
		Collection<C> checkList,
		Path.Validation.Context<S, T> pathValidationContext
	) {
		int executedChecks = 0;
		for (C check : checkList) {
			if (pathValidationContext.validationContext.validationConfig.checkFilter.apply(check).test(pathValidationContext) &&
				check.predicate.test(pathValidationContext)
			) {
				if (executedChecks++ == 0 && logger != null && pathValidationContext.validationContext.validationConfig.isDeepLoggingEnabled()) {
					((org.slf4j.Logger)logger).debug(
						"Starting validation of path {} with value {}",
						pathValidationContext.path,
						pathValidationContext.validationContext.inputHandler.valueToString(pathValidationContext.rawValue)
					);
				}
				check.action.accept(pathValidationContext);
			}
		}
		if (executedChecks > 0) {
			if (pathValidationContext.validationContext.exceptions == null || pathValidationContext.validationContext.exceptions.isEmpty()) {
				if (logger != null && pathValidationContext.validationContext.validationConfig.isDeepLoggingEnabled()) {
					((org.slf4j.Logger)logger).debug(
						"Validation of path {} successfully completed",
						pathValidationContext.path
					);
				}
			} else if (logger != null && pathValidationContext.validationContext.validationConfig.isErrorLoggingEnabled()) {
				((org.slf4j.Logger)logger).debug(
					"Validation of path {} completed with errors",
					pathValidationContext.path
				);
			}
		} else if (logger != null && pathValidationContext.validationContext.validationConfig.isDeepLoggingEnabled()){
			((org.slf4j.Logger)logger).debug(
				"No custom check executed for path {} with value {}",
				pathValidationContext.path,
				pathValidationContext.validationContext.inputHandler.valueToString(pathValidationContext.rawValue)
			);
		}
	}

	/**
	 * Creates the context of a validation, with the checks returned by
	 * {@link #computeChecks(Collection, Map, Collection)} for each kind.
	 *
	 * @param <I> the type of the JSON object
	 * @param config the configuration of the validation
	 * @param objectHandler the handler of the root of the JSON object
	 * @return the context of the validation
	 */
	protected <I> Validation.Context createValidationContext(
		Validation.Config<I> config,
		ObjectHandler objectHandler
	) {
		return new Validation.Context(
			exceptionBuilder,
			config,
			objectHandler,
			computeChecks(config.getGroupIds(), objectChecks, defaultObjectChecks),
			computeChecks(config.getGroupIds(), (Map)indexedObjectChecks, (Collection)defaultIndexedObjectChecks),
			computeChecks(config.getGroupIds(), (Map)leafChecks, (Collection)defaultLeafChecks)
		);
	}

	/**
	 * Returns the checks of a kind for the groups selected by a validation
	 * ({@link Validation.Config#withTheseChecks(String...)}): if no group is selected, the checks registered without a
	 * group; otherwise the checks of the kind of the selected groups, group by group in the order of the selection,
	 * each group once.
	 *
	 * @param <C> the type of the checks
	 * @param groupIds the identifiers of the selected groups
	 * @param registeredChecks the checks of the kind, for the identifier of their group
	 * @param defaultChecks the checks of the kind registered without a group
	 * @return the checks
	 */
	protected <C extends Check<?, ?, C>> Collection<C> computeChecks(
		Collection<String> groupIds,
		Map<String, Collection<C>> registeredChecks,
		Collection<C> defaultChecks
	) {
		if (groupIds.isEmpty()) {
			return defaultChecks;
		}
		return groupIds.stream().distinct()
			.map(registeredChecks::get)
			.filter(Objects::nonNull)
			.flatMap(Collection::stream)
			.collect(Collectors.toList());
	}

	/**
	 * Logs at the debug level, if the configuration enables the deep logging, that a node is skipped because the path
	 * filter does not accept it.
	 *
	 * @param pathValidationContext the context of the validation of the node
	 */
	protected void logSkippingValidation(
		Path.Validation.Context<?, ?> pathValidationContext
	) {
		if (logger != null && pathValidationContext.validationContext.validationConfig.isDeepLoggingEnabled()){
			((org.slf4j.Logger)logger).debug(
				"Skipping validation of path {} with value {}",
				pathValidationContext.path,
				pathValidationContext.validationContext.inputHandler.valueToString(pathValidationContext.rawValue)
			);
		}
	}

}
