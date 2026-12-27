package com.github.skjolber.xmlfilter.filter.path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;


import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.filter.path.SinglePathItem;

public class SinglePathItemTest {

	@Test
	public void testPath() {
		SinglePathItem a = new SinglePathItem(1, "a", null);
		assertEquals(a.matchPath(1, "b"), a);
		assertSame(a, a.matchPath(0, "x"));
	}

	@Test
	public void testBytesAndCharsReturnNext() {
		// When level matches and fieldName matches, matchPath should return next (null here)
		SinglePathItem item = new SinglePathItem(1, "a", null);
		// item.next is null, so successful match returns null
		assertNull(item.matchPath(1, "a".toCharArray(), 0, 1));
	}

	@Test
	public void testBytesAndCharsLevelMismatch() {
		// When level mismatches, matchPath should return self
		SinglePathItem item = new SinglePathItem(1, "a", null);
		assertSame(item, item.matchPath(0, "a".toCharArray(), 0, 1));
	}
}
