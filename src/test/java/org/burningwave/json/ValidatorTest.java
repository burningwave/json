package org.burningwave.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.burningwave.json.bean.Flags;
import org.burningwave.json.bean.Item;
import org.burningwave.json.bean.Root;
import org.junit.jupiter.api.Test;

class ValidatorTest extends BaseTest {

	static final Facade facade = Facade.create();

	@Test
	void validateTestOne() {
		testThrow(() -> {
			facade.validator().registerCheck(
				//Checking whether a value in any field marked as required (e.g.: @JsonProperty(value = "answer", required = true)) is null
				Check.forAll().checkMandatory(),
				//Checking whether a string value in any field is empty
				Check.forAllStringValues().execute(pathValidationContext -> {
					if (pathValidationContext.getValue() != null && pathValidationContext.getValue().trim().equals("")) {
						pathValidationContext.rejectValue("IS_EMPTY", "is empty");
					}
				})
			);

			//Loading the JSON object
			ObjectHandler objectHandler = facade.newObjectHandler(
				ObjectHandlerTest.class.getClassLoader().getResourceAsStream("quiz.json"),
				Root.class
			);
			Collection<Throwable> exceptions = facade.validator().validate(
				Validation.Config.forJsonObject(objectHandler.getValue())
				//By calling this method the validation will be performed on the entire document,
				//otherwise the validation will stop at the first exception thrown
				.withCompleteValidation()
			);
			for (Throwable exc : exceptions) {
				System.err.println(exc.getMessage());
			};
			throw exceptions.iterator().next();
		});

	}

	@Test
	void validateWithTheSelectedGroupsOfChecks() {
		Facade facade = Facade.create();
		List<String> executions = new ArrayList<>();
		facade.validator().registerCheck(
			Check.forAllStringValues().execute(pathValidationContext -> executions.add("default:" + pathValidationContext.getPath()))
		).registerCheck(
			"strings",
			Check.forAllStringValues().execute(pathValidationContext -> executions.add("strings:" + pathValidationContext.getPath()))
		).registerCheck(
			"objects",
			Check.forAllObjects().execute(pathValidationContext -> executions.add("objects:" + pathValidationContext.getPath()))
		);
		Map<String, Object> jsonObject = mapOf("name", "x");
		facade.validator().validate(Validation.Config.forJsonObject(jsonObject).withCompleteValidation());
		assertEquals(Arrays.asList("default:name"), executions);
		executions.clear();
		facade.validator().validate(
			Validation.Config.forJsonObject(jsonObject).withTheseChecks("strings", "strings").withCompleteValidation()
		);
		assertEquals(Arrays.asList("strings:name"), executions);
		executions.clear();
		Item item = new Item();
		item.setName("x");
		item.setFlags(new Flags());
		item.setTags(Arrays.asList("a"));
		facade.validator().validate(
			Validation.Config.forJsonObject(item).withTheseChecks("objects", "strings").withCompleteValidation()
		);
		Collections.sort(executions);
		assertEquals(Arrays.asList("objects:", "objects:flags", "strings:name", "strings:tags[0]"), executions);
	}

	@Test
	void validateTheArraysOfAMap() {
		Map<String, Object> jsonObject = mapOf(
			"strings", Arrays.asList("a", "b"),
			"numbers", Arrays.asList(1, 2.5),
			"integers", Arrays.asList(1, 2),
			"empty", new ArrayList<>(),
			"name", "x"
		);
		assertEquals(Arrays.asList("strings", "numbers", "integers", "empty"), pathsSelectedBy(jsonObject, Check.forAllIndexedObjects()));
		assertEquals(Arrays.asList("strings", "empty"), pathsSelectedBy(jsonObject, Check.forAllIndexedStrings()));
		assertEquals(Arrays.asList("numbers", "integers", "empty"), pathsSelectedBy(jsonObject, Check.forAllIndexedNumbers()));
		assertEquals(Arrays.asList("integers", "empty"), pathsSelectedBy(jsonObject, Check.forAllIndexedIntegers()));
		assertEquals(Arrays.asList("empty"), pathsSelectedBy(jsonObject, Check.forAllIndexedBooleans()));
		assertTrue(pathsSelectedBy(mapOf("strings", Arrays.asList("a", null)), Check.forAllIndexedStrings()).contains("strings"));
	}

	@Test
	void validateTheValuesOfAMap() {
		Map<String, Object> jsonObject = mapOf(
			"name", "x",
			"count", 1,
			"price", 2.5,
			"flags", mapOf("enabled", true),
			"tags", Arrays.asList("a")
		);
		assertEquals(Arrays.asList("name", "count", "price", "flags.enabled", "tags[0]"), pathsSelectedBy(jsonObject, Check.forAllValues()));
		assertEquals(Arrays.asList("count"), pathsSelectedBy(jsonObject, Check.forAllIntegerValues()));
		assertEquals(Arrays.asList("count", "price"), pathsSelectedBy(jsonObject, Check.forAllNumberValues()));
	}

	@Test
	void validateAMapWithNullValues() {
		assertEquals(Arrays.asList("name"), pathsSelectedBy(mapOf("name", null), Check.forAllValues()));
		Facade facade = Facade.create();
		facade.validator().registerCheck(Check.forAll().checkMandatory());
		assertTrue(
			facade.validator().validate(Validation.Config.forJsonObject(mapOf("name", null)).withCompleteValidation()).isEmpty()
		);
	}

}
