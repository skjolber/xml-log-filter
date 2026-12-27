package com.github.skjolber.xmlfilter.filter.path;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.filter.path.SinglePathItem;
import com.github.skjolber.xmlfilter.filter.path.StarMultiPathItem;

public class StarMultiPathItemTest extends AbstractPathTest {

	@Test
	public void test() {
		SinglePathItem p = new SinglePathItem(0, "a", null);
		
		SinglePathItem star = new SinglePathItem(2, "c", null);
		
		StarMultiPathItem item = new StarMultiPathItem(Arrays.asList("a", "b"), 0, null);
		item.setAny(star);
		item.setNext(p, 0);
		item.setNext(p, 1);

		// string
		assertSame(p, item.matchPath(0, "a"));
		assertSame(p, item.matchPath(0, "b"));
		assertSame(star, item.matchPath(0, "d"));
		
		// char
		assertSame(p, item.matchPath(0, aChars, 0, 1));
		assertSame(p, item.matchPath(0, bChars, 0, 1));
		assertSame(star, item.matchPath(0, dChars, 0, 1));
		
	}

	@Test
	public void testLevelMismatch() {
		SinglePathItem p = new SinglePathItem(0, "a", null);
		SinglePathItem star = new SinglePathItem(2, "c", null);
		StarMultiPathItem item = new StarMultiPathItem(Arrays.asList("a", "b"), 0, null);
		item.setAny(star);
		item.setNext(p, 0);
		item.setNext(p, 1);

		// level mismatch -> returns self
		assertSame(item, item.matchPath(1, "a"));
		assertSame(item, item.matchPath(1, aChars, 0, 1));
	}

	@Test
	public void testEmptyKey() {
		SinglePathItem p = new SinglePathItem(0, "a", null);
		SinglePathItem star = new SinglePathItem(1, "x", null);
		StarMultiPathItem item = new StarMultiPathItem(Arrays.asList("a", "b"), 0, null);
		item.setAny(star);
		item.setNext(p, 0);
		item.setNext(p, 1);

		// empty key -> slow path -> no match -> returns any
		assertSame(star, item.matchPath(0, new char[0], 0, 0));
	}

	@Test
	public void testNamesAreCopied() {
		String[] names = {"secret", "other"};
		StarMultiPathItem item = new StarMultiPathItem(names, 1, null);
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
		StarMultiPathItem item = new StarMultiPathItem(names, 1, null);
		PathItem[] next = new PathItem[names.length];
		for(int i = 0; i < names.length; i++) {
			next[i] = new EndPathItem(2, item, null);
			item.setNext(next[i], i);
		}
		PathItem any = new EndPathItem(2, item, null);
		item.setAny(any);
		for(int i = 0; i < names.length; i++) {
			assertSame(next[i], item.matchPath(1, names[i]), names[i]);
			char[] chars = ("<" + names[i] + ">").toCharArray();
			assertSame(next[i], item.matchPath(1, chars, 1, chars.length - 1), names[i]);
		}
		for(String name : new String[] {"nam", "names", "nombre", "\u02e5b", "x"}) {
			assertSame(any, item.matchPath(1, name), name);
			assertSame(any, item.matchPath(1, name.toCharArray(), 0, name.length()), name);
		}
	}
}
