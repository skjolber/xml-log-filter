package com.github.skjolber.xmlfilter.filter.path.any;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public class AnyPathFiltersTest {

	private static void assertMatch(FilterType expected, AnyPathFilters filters, String name) {
		assertEquals(expected, filters.matchPath(name), name);
		char[] chars = ("<" + name + ">").toCharArray();
		assertEquals(expected, filters.matchPath(chars, 1, 1 + name.length()), name);
	}

	@Test
	public void testMatchAny() {
		// same first character and length, and characters which are the same if limited to 8 bits
		AnyPathFilters filters = AnyPathFilters.create(new AnyPathFilter("abc", FilterType.ANON), new AnyPathFilter("abd", FilterType.PRUNE), new AnyPathFilter("b", FilterType.ANON), new AnyPathFilter("\u0162", FilterType.PRUNE));
		assertMatch(FilterType.ANON, filters, "abc");
		assertMatch(FilterType.PRUNE, filters, "abd");
		assertMatch(FilterType.ANON, filters, "b");
		assertMatch(FilterType.PRUNE, filters, "\u0162");
		for(String name : new String[]{"", "a", "c", "ab", "abe", "xbc", "abcd", "\u0262"}) {
			assertMatch(null, filters, name);
		}
	}

	@Test
	public void testPruneTakesPrecedence() {
		AnyPathFilter anon = new AnyPathFilter("a", FilterType.ANON);
		AnyPathFilter prune = new AnyPathFilter("a", FilterType.PRUNE);
		assertMatch(FilterType.PRUNE, AnyPathFilters.create(anon, prune), "a");
		assertMatch(FilterType.PRUNE, AnyPathFilters.create(prune, anon), "a");
	}

	@Test
	public void testNotAscii() {
		AnyPathFilters filters = AnyPathFilters.create(new AnyPathFilter("\u00e5b", FilterType.ANON), new AnyPathFilter("eb", FilterType.PRUNE));
		assertMatch(FilterType.ANON, filters, "\u00e5b");
		assertMatch(FilterType.PRUNE, filters, "eb");
		assertMatch(null, filters, "\u01e5b");
	}
}
