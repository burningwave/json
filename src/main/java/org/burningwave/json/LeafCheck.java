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

import java.util.function.Predicate;

import com.fasterxml.jackson.module.jsonSchema.JsonSchema;
import com.fasterxml.jackson.module.jsonSchema.types.StringSchema;

/**
 * A check of the values of a JSON object, that is the nodes that are neither objects nor arrays, created by the methods
 * of {@link Check} for the values, such as {@link Check#forAllValues()}.
 *
 * @param <S> the type of the JSON schema of the values
 * @param <T> the type of the values
 */
public class LeafCheck<S extends JsonSchema, T> extends Check.Abst<S, T, LeafCheck<S, T>> {

	LeafCheck(Class<S> jsonSchemaClass, Predicate<Path.Validation.Context<S,T>> predicate) {
		super(jsonSchemaClass, predicate);
	}

	/**
	 * A check of the string values, with the actions specific to strings.
	 */
	public static class OfString extends LeafCheck<StringSchema, String>{

		OfString(Predicate<Path.Validation.Context<StringSchema, String>> predicate) {
			super(StringSchema.class, predicate);
		}

		/**
		 * Adds an action that rejects an empty string with the check type {@code IS_EMPTY} and the message
		 * {@code is empty}. It does not reject a {@code null} value, which {@link Check#checkMandatory()} rejects if
		 * the node is required.
		 *
		 * @return this check
		 */
		public OfString checkNotEmpty() {
			return (OfString)execute(pathValidationContext -> {
				String value = pathValidationContext.getRawValue();
				if (value != null && value.isEmpty()) {
					pathValidationContext.rejectValue("IS_EMPTY", "is empty");
				}
			});
		}

	}

}