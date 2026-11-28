package org.burningwave.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.burningwave.json.bean.Flags;
import org.burningwave.json.bean.Item;
import org.burningwave.json.bean.Root;
import org.junit.jupiter.api.Test;

class CheckTest extends BaseTest {

	@Test
	void whenBooleanValuePathEqualsSelectsTheWholePath() {
		Item item = newItemWithFlags();
		assertEquals(Collections.emptyList(), pathsSelectedBy(item, Check.whenBooleanValuePathEquals("enabled")));
		assertEquals(Arrays.asList("flags.enabled"), pathsSelectedBy(item, Check.whenBooleanValuePathEquals("flags", "enabled")));
	}

	@Test
	void whenBooleanValuePathContainsSelectsAPartOfThePath() {
		Item item = newItemWithFlags();
		assertEquals(Arrays.asList("flags.enabled"), pathsSelectedBy(item, Check.whenBooleanValuePathContains("enabled")));
		assertEquals(Arrays.asList("flags.enabled"), pathsSelectedBy(item, Check.whenBooleanValuePathContains("flags", "enabled")));
	}

	@Test
	void valuePathChecksHaveTheTypeOfTheirValues() {
		Item item = new Item();
		item.setQuantity(3);
		item.setPrice(2.5);
		item.setAvailable(true);
		Map<String, Object> values = new LinkedHashMap<>();
		Facade facade = Facade.create();
		facade.validator().registerCheck(
			Check.whenIntegerValuePathEquals("quantity").execute(pathValidationContext -> {
				Integer value = pathValidationContext.getRawValue();
				values.put(pathValidationContext.getPath(), value);
			}),
			Check.whenNumberValuePathEquals("price").execute(pathValidationContext -> {
				Number value = pathValidationContext.getRawValue();
				values.put(pathValidationContext.getPath(), value);
			}),
			Check.whenBooleanValuePathEquals("available").execute(pathValidationContext -> {
				Boolean value = pathValidationContext.getRawValue();
				values.put(pathValidationContext.getPath(), value);
			})
		);
		facade.validator().validate(item);
		Map<String, Object> expectedValues = new LinkedHashMap<>();
		expectedValues.put("quantity", 3);
		expectedValues.put("price", 2.5);
		expectedValues.put("available", true);
		assertEquals(expectedValues, values);
	}

	@Test
	void checkNotEmptyRejectsOnlyTheEmptyStrings() {
		Facade facade = Facade.create();
		facade.validator().registerCheck(Check.whenStringValue(null).checkNotEmpty());
		Item item = new Item();
		item.setTags(Arrays.asList("", "a"));
		assertEquals(
			Arrays.asList("tags[0]: is empty"),
			messagesOf(facade.validator().validate(Validation.Config.forJsonObject(item).withCompleteValidation()))
		);
		assertEquals(
			Arrays.asList("empty: is empty"),
			messagesOf(
				facade.validator().validate(
					Validation.Config.forJsonObject(mapOf("name", null, "empty", "", "full", "a")).withCompleteValidation()
				)
			)
		);
	}

	@Test
	void groupAddsTheActionToEachOfItsChecks() {
		Facade facade = Facade.create();
		List<String> paths = new ArrayList<>();
		facade.validator().registerCheck(
			Check.forAll().checkMandatory().execute(pathValidationContext -> paths.add(pathValidationContext.getPath()))
		);
		Root root = facade.newObjectHandler(
			CheckTest.class.getClassLoader().getResourceAsStream("quiz-to-be-validated.json"),
			Root.class
		).getValue();
		assertEquals(
			Arrays.asList("quiz.maths.q1.answer: is null", "quiz.maths.q2.text: is null"),
			messagesOf(facade.validator().validate(Validation.Config.forJsonObject(root).withCompleteValidation()))
		);
		assertTrue(paths.containsAll(Arrays.asList("", "quiz.maths.q1.answer", "quiz.maths.q2.text")));
	}

	@Test
	void groupAddsTheActionToTheChecksOfItsNestedGroups() {
		Item item = new Item();
		item.setName("x");
		List<String> paths = pathsSelectedBy(item, Check.Group.of(Check.forAll(), Check.forAllStringValues()));
		assertTrue(paths.contains(""));
		assertEquals(2, Collections.frequency(paths, "name"));
	}

	private Item newItemWithFlags() {
		Flags flags = new Flags();
		flags.setEnabled(true);
		Item item = new Item();
		item.setFlags(flags);
		return item;
	}

}
