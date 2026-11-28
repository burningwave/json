package org.burningwave.json.bean;

import java.util.List;

public class Item {
	String name;
	Integer quantity;
	Double price;
	Boolean available;
	Flags flags;
	List<String> tags;

	public String getName() {
		return this.name;
	}

	public Integer getQuantity() {
		return this.quantity;
	}

	public Double getPrice() {
		return this.price;
	}

	public Boolean getAvailable() {
		return this.available;
	}

	public Flags getFlags() {
		return this.flags;
	}

	public List<String> getTags() {
		return this.tags;
	}

	public void setName(String name) {
		this.name = name;
	}

	public void setQuantity(Integer quantity) {
		this.quantity = quantity;
	}

	public void setPrice(Double price) {
		this.price = price;
	}

	public void setAvailable(Boolean available) {
		this.available = available;
	}

	public void setFlags(Flags flags) {
		this.flags = flags;
	}

	public void setTags(List<String> tags) {
		this.tags = tags;
	}
}
