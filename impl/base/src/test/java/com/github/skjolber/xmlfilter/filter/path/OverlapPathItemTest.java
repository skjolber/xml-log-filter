package com.github.skjolber.xmlfilter.filter.path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public class OverlapPathItemTest {

	private static final String[] NAMES = {"a", "b", "x", "n:a"};
	private static final String[] ATTRIBUTES = {"k", "l", "m"};

	private static final String[] EXPRESSIONS = {"/a/*/b/@k", "/*/b/*", "/a/b/a", "/*/*/@l", "/*/a", "/a/a/b/a", "/*/*/*/x", "/x/@*"};
	private static final FilterType[] TYPES = {FilterType.ANON, FilterType.ANON, FilterType.PRUNE, FilterType.ANON, FilterType.ANON, FilterType.ANON, FilterType.PRUNE, FilterType.ANON};

	private static PathItem create(int maxStarCopies) {
		return new PathItemFactory().create(new ExpressionNodeFactory(maxStarCopies).toExpressionNode(EXPRESSIONS, TYPES));
	}

	@Test
	public void testSameAsMergedStars() {
		PathItem overlap = create(0);
		assertTrue(overlap instanceof OverlapPathItem);
		
		assertSameMatches(create(1000), overlap, 1, new ArrayList<>());
	}

	private void assertSameMatches(PathItem expected, PathItem actual, int level, List<String> path) {
		String message = path.toString();
		assertEquals(expected.getLevel(), actual.getLevel(), message);
		assertEquals(expected.getType(), actual.getType(), message);
		assertEquals(expected.isEnd(), actual.isEnd(), message);
		assertEquals(expected.hasAttributes(), actual.hasAttributes(), message);
		if(expected.hasAttributes()) {
			for(String attribute : ATTRIBUTES) {
				assertEquals(expected.matchAttribute(attribute), actual.matchAttribute(attribute), message);
				assertEquals(expected.matchAttribute(attribute.toCharArray(), 0, 1), actual.matchAttribute(attribute.toCharArray(), 0, 1), message);
			}
		}
		if(level > 5 || expected.getLevel() != level) {
			return;
		}
		for(String name : NAMES) {
			path.add(name);
			assertSameMatches(expected.matchPath(level, name), actual.matchPath(level, name), level + 1, path);
			
			char[] chars = name.toCharArray();
			PathItem next = actual.matchPath(level, chars, 0, chars.length);
			assertSameMatches(expected.matchPath(level, chars, 0, chars.length), next, level + 1, path);
			assertSame(actual, next.constrain(level));
			path.remove(path.size() - 1);
		}
	}

	@Test
	public void testOtherLevel() {
		PathItem item = create(0);
		assertSame(item, item.matchPath(2, "a"));
		assertSame(item, item.matchPath(2, new char[]{'a'}, 0, 1));
	}
}
