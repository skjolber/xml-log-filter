package com.github.skjolber.xmlfilter.filter.path;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.filter.path.MultiPathItem;
import com.github.skjolber.xmlfilter.filter.path.SinglePathItem;

public class MultiPathItemTest {

	@Test
	public void test() {
		SinglePathItem p = new SinglePathItem(0, "a", null);
		
		MultiPathItem item = new MultiPathItem(Arrays.asList("a", "b"), 0, null);
		item.setNext(p, 0);
		item.setNext(p, 1);
		
		assertSame(p, item.matchPath(0, "a"));
		assertSame(p, item.matchPath(0, "b"));
		
		assertSame(item, item.matchPath(0, "x"));
	}

	@Test
	public void testLevelMismatch() {
		SinglePathItem p = new SinglePathItem(0, "a", null);
		MultiPathItem item = new MultiPathItem(Arrays.asList("name", "my"), 0, null);
		item.setNext(p, 0);
		item.setNext(p, 1);

		// level mismatch -> returns self
		assertSame(item, item.matchPath(1, "name"));
		assertSame(item, item.matchPath(1, "name".toCharArray(), 0, 4));
	}

	@Test
	public void testFastPathNullCandidates() {
		// Key starts with a char ('z') not in the dispatch table of "name"/"my"
		SinglePathItem p = new SinglePathItem(0, "a", null);
		MultiPathItem item = new MultiPathItem(Arrays.asList("name", "my"), 0, null);
		item.setNext(p, 0);
		item.setNext(p, 1);

		assertSame(item, item.matchPath(0, "xyz".toCharArray(), 0, 3));
	}

	@Test
	public void testFastPathMatchFound() {
		// Direct byte/char match via fast path
		SinglePathItem p = new SinglePathItem(0, "a", null);
		MultiPathItem item = new MultiPathItem(Arrays.asList("name", "my"), 0, null);
		item.setNext(p, 0);
		item.setNext(p, 1);

		assertSame(p, item.matchPath(0, "name".toCharArray(), 0, 4));
		assertSame(p, item.matchPath(0, "my".toCharArray(), 0, 2));
	}

	@Test
	public void testNamesAreCopied() {
		String[] names = {"secret", "other"};
		MultiPathItem item = new MultiPathItem(names, 1, null);
		EndPathItem next = new EndPathItem(2, item, null);
		item.setNext(next, 0);
		
		names[0] = "changed";
		
		assertSame(next, item.matchPath(1, "secret"));
		assertSame(next, item.matchPath(1, "secret".toCharArray(), 0, 6));
	}

	@Test
	public void testSameFirstCharacter() {
		// the last two are the same as each other if limited to 8 bits, and not ASCII
		String[] names = {"name", "number", "n", "\u00e5b", "\u01e5b"};
		MultiPathItem item = new MultiPathItem(names, 1, null);
		PathItem[] next = new PathItem[names.length];
		for(int i = 0; i < names.length; i++) {
			next[i] = new EndPathItem(2, item, null);
			item.setNext(next[i], i);
		}
		for(int i = 0; i < names.length; i++) {
			assertSame(next[i], item.matchPath(1, names[i]), names[i]);
			char[] chars = ("<" + names[i] + ">").toCharArray();
			assertSame(next[i], item.matchPath(1, chars, 1, chars.length - 1), names[i]);
		}
		for(String name : new String[] {"nam", "names", "nombre", "\u02e5b", "x"}) {
			assertSame(item, item.matchPath(1, name), name);
			assertSame(item, item.matchPath(1, name.toCharArray(), 0, name.length()), name);
		}
	}
}
