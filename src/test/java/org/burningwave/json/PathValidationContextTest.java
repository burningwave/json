package org.burningwave.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.burningwave.json.bean.Flags;
import org.burningwave.json.bean.Item;
import org.junit.jupiter.api.Test;

class PathValidationContextTest extends BaseTest {

	@Test
	void getParentOfTheRootIsNull() {
		Item item = new Item();
		item.setFlags(new Flags());
		assertEquals(Arrays.asList("", null, null, "flags", item, ""), parentsOfTheObjects(item));
		Map<String, Object> jsonObject = mapOf("flags", mapOf("enabled", true));
		assertEquals(Arrays.asList("", null, null, "flags", jsonObject, ""), parentsOfTheObjects(jsonObject));
	}

	@Test
	void getValueReturnsTheRawValue() {
		Item item = new Item();
		item.setFlags(new Flags());
		List<Object[]> values = new ArrayList<>();
		Facade facade = Facade.create();
		facade.validator().registerCheck(
			Check.forAllObjects().execute(pathValidationContext ->
				values.add(new Object[] {pathValidationContext.getValue(), pathValidationContext.getRawValue()})
			)
		);
		facade.validator().validate(Validation.Config.forJsonObject(item).withCompleteValidation());
		assertEquals(2, values.size());
		for (Object[] valueAndRawValue : values) {
			assertSame(valueAndRawValue[1], valueAndRawValue[0]);
		}
	}

	private List<Object> parentsOfTheObjects(Object jsonObject) {
		List<Object> pathsAndParents = new ArrayList<>();
		Facade facade = Facade.create();
		facade.validator().registerCheck(
			Check.forAllObjects().execute(pathValidationContext -> {
				ObjectHandler parentObjectHandler = pathValidationContext.getParentObjectHandler();
				pathsAndParents.add(pathValidationContext.getPath());
				pathsAndParents.add(pathValidationContext.getParent());
				pathsAndParents.add(parentObjectHandler != null ? parentObjectHandler.getPath() : null);
			})
		);
		facade.validator().validate(Validation.Config.forJsonObject(jsonObject).withCompleteValidation());
		return pathsAndParents;
	}

}
