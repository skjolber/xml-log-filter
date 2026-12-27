package com.github.skjolber.xmlfilter.filter.path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public class PathNamesTest {

	@Test
	public void testItemsWithSameNamesShareTables() {
		String[] expressions = {"/a/x", "/a/y", "/b/x", "/b/y", "/c/y", "/c/x"};
		FilterType[] types = new FilterType[expressions.length];
		Arrays.fill(types, FilterType.ANON);
		ExpressionNode root = new ExpressionNodeFactory().toExpressionNode(expressions, types);

		PathItem item = new PathItemFactory().create(root);
		
		// a and b have x, y; and c has y, x
		assertSame(root.find("a").getPathNames(), root.find("b").getPathNames());
		assertNotSame(root.find("a").getPathNames(), root.find("c").getPathNames());

		// each item still has its own position 
		PathItem a = item.matchPath(1, "a");
		PathItem b = item.matchPath(1, "b");
		assertNotSame(a, b);
		for(String expression : expressions) {
			String[] path = expression.substring(1).split("/");
			PathItem parent = item.matchPath(1, path[0]);
			PathItem end = parent.matchPath(2, path[1].toCharArray(), 0, 1);
			assertEquals(FilterType.ANON, end.getType(), expression);
			assertEquals(parent, end.constrain(2), expression);
		}
	}
}
