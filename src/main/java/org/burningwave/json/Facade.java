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

import java.io.File;
import java.io.InputStream;
import java.io.Reader;
import java.net.URL;

import org.burningwave.Executor;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The entry point of the library: it holds an {@link ObjectMapper} of Jackson, creates the handlers that search the
 * nodes of the JSON objects ({@link ObjectHandler}) and holds the validator of the JSON objects ({@link Validator}),
 * which use that object mapper:
 * <pre>{@code
 * Facade facade = Facade.create();
 * ObjectHandler objectHandler = facade.newObjectHandler(inputStream, Root.class);
 * Sport sport = objectHandler.newValueFinder().findFirstForPathEndsWith("sport");
 * Collection<Throwable> exceptions = facade.validator().registerCheck(
 *     Check.forAll().checkMandatory()
 * ).validate(
 *     Validation.Config.forJsonObject(objectHandler.getValue()).withCompleteValidation()
 * );
 * }</pre>
 */
public class Facade {

	private ObjectMapper objectMapper;
	private Validator validator;
	private SchemaHolder schemaHolder;

	private Facade() {
		this(new ObjectMapper());
	}

	private Facade(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
		this.schemaHolder = new SchemaHolder(objectMapper);
		this.validator = new Validator(
			this.schemaHolder
		);
	}

	/**
	 * Creates a facade with a new {@link ObjectMapper}.
	 *
	 * @return the new facade
	 */
	public static Facade create() {
		return new Facade();
	}

	/**
	 * Creates a facade that uses the given object mapper.
	 *
	 * @param objectMapper the object mapper
	 * @return the new facade
	 */
	public static Facade create(ObjectMapper objectMapper) {
		return new Facade(objectMapper);
	}

	/**
	 * Returns the object mapper of this facade.
	 *
	 * @return the object mapper
	 */
	public ObjectMapper objectMapper() {
		return objectMapper;
	}

	/**
	 * Creates the handler of the root of a JSON object, see {@link ObjectHandler#create(ObjectMapper, Object)}.
	 *
	 * @param jsonObject the JSON object: an object of any class, a map, a collection or a simple value
	 * @return the handler
	 */
	public ObjectHandler newObjectHandler(Object jsonObject) {
		return ObjectHandler.create(objectMapper, jsonObject);
	}

	/**
	 * Reads a JSON object of a type from bytes with the object mapper, and creates the handler of its root. The
	 * exceptions of the reading are thrown even though they are not declared.
	 *
	 * @param <T> the type of the object
	 * @param src the bytes of the JSON
	 * @param type the type of the object
	 * @return the handler
	 */
	public <T> ObjectHandler newObjectHandler(byte[] src, Class<T> type) {
		return Executor.get(() -> ObjectHandler.create(objectMapper, objectMapper.readValue(src, type)));
	}

	/**
	 * Reads a JSON object of a type from a file with the object mapper, and creates the handler of its root. The
	 * exceptions of the reading are thrown even though they are not declared.
	 *
	 * @param <T> the type of the object
	 * @param src the file
	 * @param type the type of the object
	 * @return the handler
	 */
	public <T> ObjectHandler newObjectHandler(File src, Class<T> type) {
		return Executor.get(() -> ObjectHandler.create(objectMapper, objectMapper.readValue(src, type)));
	}

	/**
	 * Reads a JSON object of a type from a stream with the object mapper, and creates the handler of its root. The
	 * exceptions of the reading are thrown even though they are not declared.
	 *
	 * @param <T> the type of the object
	 * @param src the stream
	 * @param type the type of the object
	 * @return the handler
	 */
	public <T> ObjectHandler newObjectHandler(InputStream src, Class<T> type) {
		return Executor.get(() -> ObjectHandler.create(objectMapper, objectMapper.readValue(src, type)));
	}

	/**
	 * Reads a JSON object of a type from a reader with the object mapper, and creates the handler of its root. The
	 * exceptions of the reading are thrown even though they are not declared.
	 *
	 * @param <T> the type of the object
	 * @param src the reader
	 * @param type the type of the object
	 * @return the handler
	 */
	public <T> ObjectHandler newObjectHandler(Reader src, Class<T> type) {
		return Executor.get(() -> ObjectHandler.create(objectMapper, objectMapper.readValue(src, type)));
	}

	/**
	 * Reads a JSON object of a type from a string with the object mapper, and creates the handler of its root. The
	 * exceptions of the reading are thrown even though they are not declared.
	 *
	 * @param <T> the type of the object
	 * @param src the JSON
	 * @param type the type of the object
	 * @return the handler
	 */
	public <T> ObjectHandler newObjectHandler(String src, Class<T> type) {
		return Executor.get(() -> ObjectHandler.create(objectMapper, objectMapper.readValue(src, type)));
	}

	/**
	 * Reads a JSON object of a type from a URL with the object mapper, and creates the handler of its root. The
	 * exceptions of the reading are thrown even though they are not declared.
	 *
	 * @param <T> the type of the object
	 * @param src the URL
	 * @param type the type of the object
	 * @return the handler
	 */
	public <T> ObjectHandler newObjectHandler(URL src, Class<T> type) {
		return Executor.get(() -> ObjectHandler.create(objectMapper, objectMapper.readValue(src, type)));
	}

	/**
	 * Returns the validator of this facade, which uses its object mapper.
	 *
	 * @return the validator
	 */
	public Validator validator() {
		return this.validator;
	}

}
