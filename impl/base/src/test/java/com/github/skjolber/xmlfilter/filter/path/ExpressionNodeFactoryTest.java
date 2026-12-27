package com.github.skjolber.xmlfilter.filter.path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public class ExpressionNodeFactoryTest {

	private ExpressionNodeFactory expressionNodeFactory = new ExpressionNodeFactory();

	@Test
	public void test1() {
		FilterType[] types = new FilterType[] {FilterType.ANON};
		String[] expressions = new String[]{"/a/b/c"};
		ExpressionNode expressionNode = expressionNodeFactory.toExpressionNode(expressions, types);
		
		assertEquals("a\n b\n  c (ANON)", expressionNode.print());
	}

	@Test
	public void testWildcard() {
		FilterType[] types = new FilterType[] {FilterType.ANON, FilterType.PRUNE};
		String[] expressions = new String[]{"/a/*/c/d", "/a/*/*/c"};

		ExpressionNode expressionNode = expressionNodeFactory.toExpressionNode(expressions, types);
		
		assertEquals(
				  "a\n"
				+ " *\n"
				+ "  c\n"
				+ "   d (ANON)\n"
				+ "   c (PRUNE)\n"
				+ "  *\n"
				+ "   c (PRUNE)", expressionNode.print());
	}

	@Test
	public void testWildcard2() {
		FilterType[] types = new FilterType[] {FilterType.ANON, FilterType.PRUNE};
		String[] expressions = new String[]{"/a/b/c/d/e", "/a/*/*/*/f"};

		ExpressionNode expressionNode = expressionNodeFactory.toExpressionNode(expressions, types);
		assertEquals("a\n b\n  c\n   d\n    e (ANON)\n    f (PRUNE)\n   *\n    f (PRUNE)\n  *\n   *\n    f (PRUNE)\n *\n  *\n   *\n    f (PRUNE)", expressionNode.print());
	}
	
	@Test
	public void testWildcard3() {
		FilterType[] types = new FilterType[] {FilterType.ANON, FilterType.PRUNE};
		String[] expressions = new String[]{"/a/*/*/*/*/e", "/a/*/*/*/f"};

		ExpressionNode expressionNode = expressionNodeFactory.toExpressionNode(expressions, types);
		assertEquals("a\n *\n  *\n   *\n    *\n     e (ANON)\n    f (PRUNE)\n     e (ANON)", expressionNode.print());
	}

	@Test
	public void testWildcard4() {
		FilterType[] types = new FilterType[] {FilterType.ANON, FilterType.PRUNE, FilterType.ANON};
		String[] expressions = new String[]{"/a/b/c/d/e", "/a/*/*/*/f", "/a/*/*/*/g"};

		ExpressionNode expressionNode = expressionNodeFactory.toExpressionNode(expressions, types);
		assertEquals("a\n b\n  c\n   d\n    e (ANON)\n    f (PRUNE)\n    g (ANON)\n   *\n    f (PRUNE)\n    g (ANON)\n  *\n   *\n    f (PRUNE)\n    g (ANON)\n *\n  *\n   *\n    f (PRUNE)\n    g (ANON)", expressionNode.print());
	}
	
	@Test
	public void testWildcard5() {
		FilterType[] types = new FilterType[] {FilterType.ANON, FilterType.PRUNE, FilterType.ANON};
		String[] expressions = new String[]{"/a/b/c/d/e/i", "/a/*/*/*/e/i", "/a/*/*/*/g/i"};

		ExpressionNode expressionNode = expressionNodeFactory.toExpressionNode(expressions, types);
		assertEquals("a\n b\n  c\n   d\n    e\n     i (PRUNE)\n    g\n     i (ANON)\n   *\n    e\n     i (PRUNE)\n    g\n     i (ANON)\n  *\n   *\n    e\n     i (PRUNE)\n    g\n     i (ANON)\n *\n  *\n   *\n    e\n     i (PRUNE)\n    g\n     i (ANON)", expressionNode.print());
	}

	@Test
	public void testDuplicateExpressions() {
		FilterType[] types = new FilterType[] {FilterType.ANON, FilterType.PRUNE};
		String[] expressions = new String[]{"/a/b/c", "/a/b/c"};
		ExpressionNode expressionNode = expressionNodeFactory.toExpressionNode(expressions, types);
		assertNotNull(expressionNode);
		assertEquals(
				  "a\n"
				+ " b\n"
				+ "  c (PRUNE)", expressionNode.print());
	}


	@Test
	public void testListVariant() {
		// Test toExpressionNode(List, List) variant
		FilterType[] types = new FilterType[] {FilterType.ANON};
		String[] expressions = new String[]{"/a/b/c"};
		ExpressionNode expressionNode = expressionNodeFactory.toExpressionNode(
			java.util.Arrays.asList(expressions),
			java.util.Arrays.asList(types));
		assertNotNull(expressionNode);
	}

	@Test
	public void testSamePathPrunePrecedence() {
		FilterType[] pruneFirst = new FilterType[] {FilterType.PRUNE, FilterType.ANON};
		FilterType[] anonymizeFirst = new FilterType[] {FilterType.ANON, FilterType.PRUNE};

		assertEquals("a\n b (PRUNE)", expressionNodeFactory.toExpressionNode(new String[] {"/a/b", "/a/b"}, pruneFirst).print());
		assertEquals("a\n b (PRUNE)", expressionNodeFactory.toExpressionNode(new String[] {"/a/b", "/a/b"}, anonymizeFirst).print());
		assertEquals("a\n b (PRUNE)", expressionNodeFactory.toExpressionNode(new String[] {"/a/b", "/a/b"}, pruneFirst).print());
	}

	@Test
	public void testAttributes() {
		FilterType[] types = new FilterType[] {FilterType.ANON, FilterType.ANON, FilterType.ANON, FilterType.ANON};
		String[] expressions = new String[]{"/a/b/@k", "/a/b/@l", "/a/b/@k", "/a/b"};
		assertEquals("a\n b @k @l (ANON)", expressionNodeFactory.toExpressionNode(expressions, types).print());
	}

	@Test
	public void testAnonymizedElementDoesNotCoverExpressionsBelow() {
		FilterType[] types = new FilterType[] {FilterType.ANON, FilterType.PRUNE, FilterType.ANON};
		String[] expressions = new String[]{"/a", "/a/b", "/a/c/@k"};
		assertEquals("a (ANON)\n b (PRUNE)\n c @k", expressionNodeFactory.toExpressionNode(expressions, types).print());
	}

	@Test
	public void testWildcardAppliesToSiblings() {
		FilterType[] types = new FilterType[] {FilterType.ANON, FilterType.ANON, FilterType.PRUNE, FilterType.ANON};
		String[] expressions = new String[]{"/a/b/@k", "/a/*/@l", "/a/*/c", "/a/b/c"};
		assertEquals("a\n b @k @l\n  c (PRUNE)\n * @l\n  c (PRUNE)", expressionNodeFactory.toExpressionNode(expressions, types).print());
	}

	@Test
	public void testOverlappingWildcardsAreBounded() {
		String[] expressions = new String[17];
		FilterType[] types = new FilterType[expressions.length];
		StringBuilder prefix = new StringBuilder("/r");
		int size = 1;
		for(int i = 0; i < expressions.length; i++) {
			expressions[i] = prefix + "/x/@id";
			types[i] = FilterType.ANON;
			prefix.append("/*");
			size += 2;
		}
		assertEquals(size, new ExpressionNodeFactory(0).toExpressionNode(expressions, types).size());
		
		// does not fit, so nothing is merged 
		assertEquals(size, expressionNodeFactory.toExpressionNode(expressions, types).size());
	}

	@Test
	public void testOverlapsAreMergedSeparately() {
		String[] expressions = {"/a/b/c", "/a/*/d", "/r/x/y", "/r/*/x/y", "/r/*/*/x/y"};
		FilterType[] types = new FilterType[expressions.length];
		Arrays.fill(types, FilterType.ANON);
		
		ExpressionNode root = new ExpressionNodeFactory(3).toExpressionNode(expressions, types);
		
		assertFalse(root.find("a").isOverlap());
		assertEquals(2, root.find("a").find("b").getChildren().size());
		
		assertTrue(root.find("r").isOverlap());
		assertEquals(1, root.find("r").find("x").getChildren().size());
	}

	@Test
	public void testOnlyAddedNodesCount() {
		// the same names at several levels, so nothing to copy: /name0, /*/name0, /*/*/name0 ...
		int names = 10;
		int levels = 5;
		String[] expressions = new String[names * levels];
		for(int i = 0; i < expressions.length; i++) {
			StringBuilder builder = new StringBuilder();
			for(int k = 0; k < levels - 1; k++) {
				builder.append(k < i / names ? "/*" : "/a");
			}
			expressions[i] = builder.append("/name").append(i % names).toString();
		}
		FilterType[] types = new FilterType[expressions.length];
		Arrays.fill(types, FilterType.ANON);
		
		ExpressionNode unmerged = new ExpressionNodeFactory(0).toExpressionNode(expressions, types);
		assertTrue(unmerged.isOverlap());

		// a and * have the same names below, so only the missing nodes count
		ExpressionNode merged = new ExpressionNodeFactory(100000).toExpressionNode(expressions, types);
		int copies = merged.size() - unmerged.size();
		assertEquals(merged.print(), new ExpressionNodeFactory(copies).toExpressionNode(expressions, types).print());
		assertTrue(new ExpressionNodeFactory(copies - 1).toExpressionNode(expressions, types).isOverlap());
	}

	@Test
	public void testLimitIsShared() {
		// one copy each
		String[] expressions = {"/a/b/x", "/a/*/y", "/r/b/x", "/r/*/y"};
		FilterType[] types = new FilterType[expressions.length];
		Arrays.fill(types, FilterType.ANON);

		ExpressionNode root = new ExpressionNodeFactory(1).toExpressionNode(expressions, types);
		assertFalse(root.find("a").isOverlap());
		assertTrue(root.find("r").isOverlap());

		root = new ExpressionNodeFactory(2).toExpressionNode(expressions, types);
		assertFalse(root.find("a").isOverlap());
		assertFalse(root.find("r").isOverlap());
	}

	@Test
	public void testManyNames() {
		String[] expressions = new String[1000];
		FilterType[] types = new FilterType[expressions.length];
		Arrays.fill(types, FilterType.ANON);
		for(int i = 0; i < expressions.length; i++) {
			// each path is there two times
			expressions[i] = "/a/name" + i % 500;
		}
		types[700] = FilterType.PRUNE;
		
		ExpressionNode a = expressionNodeFactory.toExpressionNode(expressions, types).find("a");
		assertEquals(500, a.getChildren().size());
		for(int i = 0; i < 500; i++) {
			assertEquals("name" + i, a.getChildren().get(i).getPath());
			assertEquals(i == 200 ? FilterType.PRUNE : FilterType.ANON, a.find("name" + i).getFilterType());
		}
	}
}
