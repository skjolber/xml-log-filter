package com.github.skjolber.xmlfilter.filter.path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public class OverlappingStarPathItemTest {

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
		assertTrue(overlap instanceof OverlappingStarPathItem);
		
		assertSameMatches(create(1000), overlap, 1, new ArrayList<>(), NAMES);
	}

	private void assertSameMatches(PathItem expected, PathItem actual, int level, List<String> path, String... names) {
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
		if(level > 4 || expected.getLevel() != level) {
			return;
		}
		for(String name : names) {
			path.add(name);
			assertSameMatches(expected.matchPath(level, name), actual.matchPath(level, name), level + 1, path, names);
			
			char[] chars = name.toCharArray();
			PathItem next = actual.matchPath(level, chars, 0, chars.length);
			assertSameMatches(expected.matchPath(level, chars, 0, chars.length), next, level + 1, path, names);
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

	@Test
	public void testManyNames() {
		// more names than are compared one by one, some of them with the same first character
		String[] names = {"a", "ab", "abc", "b", "bc", "\u00e5", "\u01e5", "x"};
		String[] expressions = new String[3 * names.length];
		FilterType[] types = new FilterType[expressions.length];
		for(int i = 0; i < names.length; i++) {
			expressions[3 * i] = "/" + names[i] + "/" + names[(i + 1) % names.length];
			expressions[3 * i + 1] = "/*/" + names[i] + "/x";
			expressions[3 * i + 2] = "/*/" + names[i] + "/@k";
			types[3 * i] = i % 2 == 0 ? FilterType.PRUNE : FilterType.ANON;
			types[3 * i + 1] = FilterType.ANON;
			types[3 * i + 2] = FilterType.ANON;
		}
		PathItem merged = new PathItemFactory().create(new ExpressionNodeFactory(1000).toExpressionNode(expressions, types));
		PathItem overlap = new PathItemFactory().create(new ExpressionNodeFactory(0).toExpressionNode(expressions, types));
		assertTrue(overlap instanceof OverlappingStarPathItem);

		assertSameMatches(merged, overlap, 1, new ArrayList<>(), "a", "ab", "abc", "ac", "b", "bc", "\u00e5", "\u01e5", "\u02e5", "x", "y");
	}

	@Test
	public void testLongPathsDoNotOverflowStack() throws Exception {
		// the long path is covered by /a/*, but still in the tree, since the wildcards are not merged
		String[] expressions = {"/a/*", "/a".repeat(20_000), "/*" + "/b".repeat(515), "/c/d"};
		FilterType[] types = {FilterType.ANON, FilterType.ANON, FilterType.ANON, FilterType.ANON};

		PathItem[] result = new PathItem[1];
		// use a fixed stack size, as the default differs between platforms
		Thread thread = new Thread(null, () -> {
			result[0] = new PathItemFactory().create(new ExpressionNodeFactory().toExpressionNode(expressions, types));
		}, "small-stack", 512 * 1024);
		thread.start();
		thread.join();

		assertTrue(result[0] instanceof OverlappingStarPathItem);
		assertEquals(FilterType.ANON, result[0].matchPath(1, "a").matchPath(2, "a").getType());
		assertEquals(FilterType.ANON, result[0].matchPath(1, "c").matchPath(2, "d").getType());
	}
}
