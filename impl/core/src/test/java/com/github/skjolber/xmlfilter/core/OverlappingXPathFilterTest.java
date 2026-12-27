package com.github.skjolber.xmlfilter.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 
 * Multiple expressions which match the same elements.
 * 
 */

public class OverlappingXPathFilterTest {

	private static final String XML = "<a><b k=\"1\" l=\"2\">t1<c>t2</c></b><d k=\"3\" l=\"4\">t3<c>t4</c></d></a>";

	private static void assertFiltered(String expected, String[] anonymizes, String[] prunes) {
		assertEquals(expected, new MultiXPathXmlFilter(true, anonymizes, prunes).process(XML));
		assertEquals(expected, new MultiXPathMaxNodeLengthXmlFilter(true, 100, 100, anonymizes, prunes).process(XML));
	}

	@Test
	public void testWildcardAndName() {
		assertFiltered("<a><b k=\"1\" l=\"2\">t1<c>[*****]</c></b><d k=\"3\" l=\"4\">t3<c><!-- [SUBTREE REMOVED] --></c></d></a>",
				new String[] {"/a/b/c"}, new String[] {"/a/d/c"});
		assertFiltered("<a><b k=\"[*****]\" l=\"[*****]\">t1<c>[*****]</c></b><d k=\"3\" l=\"[*****]\">t3<c>[*****]</c></d></a>",
				new String[] {"/a/b/@k", "/a/*/@l", "/a/*/c"}, null);
	}

	@Test
	public void testPruneTakesPrecedence() {
		assertFiltered("<a><b k=\"1\" l=\"2\">t1<c><!-- [SUBTREE REMOVED] --></c></b><d k=\"3\" l=\"4\">t3<c>[*****]</c></d></a>",
				new String[] {"/a/*/c"}, new String[] {"/a/b/c"});
	}

	@Test
	public void testAttributesAndPruneWithinAnonymizedElement() {
		assertFiltered("<a><b k=\"[*****]\" l=\"2\">[*****]<c><!-- [SUBTREE REMOVED] --></c></b><d k=\"3\" l=\"4\">[*****]<c>[*****]</c></d></a>",
				new String[] {"/a", "/a/b/@k"}, new String[] {"/a/b/c"});
	}

	@Test
	public void testAttributeWildcard() {
		assertFiltered("<a><b k=\"[*****]\" l=\"[*****]\">t1<c>t2</c></b><d k=\"3\" l=\"[*****]\">t3<c>t4</c></d></a>",
				new String[] {"/a/b/@*", "/a/d/@l"}, null);
	}
}
