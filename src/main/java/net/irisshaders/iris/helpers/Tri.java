package net.irisshaders.iris.helpers;

public record Tri<X, Y, Z>(X first, Y second, Z third) {


	// Visus 0.9.5: the record's own equals (component equals). The override compared components with ==, which broke
	// the equals/hashCode contract (the record hashCode is by value): two equal names from different strings were
	// different keys, and equal transform parameters from two pack loads never matched.

	@Override
	public String toString() {
		return "First: " + first.toString() + " Second: " + second.toString() + " Third: " + third.toString();
	}
}
