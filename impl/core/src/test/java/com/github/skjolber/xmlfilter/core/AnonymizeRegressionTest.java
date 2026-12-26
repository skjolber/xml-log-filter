package com.github.skjolber.xmlfilter.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.XmlFilter;

/**
 * Sensitive values must be removed regardless of which filter implementation the factory selects.
 */

public class AnonymizeRegressionTest {

	private static List<XmlFilter> filters(String ... anonymize) {
		List<XmlFilter> filters = new ArrayList<>();
		for(boolean indent : new boolean[]{false, true}) {
			for(int maxLength : new int[]{-1, 1000}) {
				DefaultXmlFilterFactory factory = new DefaultXmlFilterFactory();
				factory.setIndent(indent);
				factory.setMaxTextNodeLength(maxLength);
				factory.setMaxCDATANodeLength(maxLength);
				factory.setAnonymizeFilters(anonymize);
				filters.add(factory.newXmlFilter());
			}
		}
		return filters;
	}

	private static void assertFiltered(String xml, String expected, String ... anonymize) {
		for(XmlFilter filter : filters(anonymize)) {
			String result = filter.process(xml);
			assertNotNull(result, filter.toString());
			// ignore indentation
			assertEquals(expected, result.replaceAll("\\s", ""), filter.toString());
		}
	}

	@Test
	public void multipleAttributeFilters() {
		assertFiltered("<a><b k='SECRET'>x</b><c k='SECRET' l='y'/></a>", 
				"<a><bk='[*****]'>x</b><ck='[*****]'l='y'/></a>", "/a/b/@k", "/a/c/@k");
	}

	@Test
	public void overlappingAttributeFilters() {
		assertFiltered("<a><b k='SECRET'>x</b></a>", "<a><bk='[*****]'>x</b></a>", "/a/b/@k", "/a/b/@*");
	}

	@Test
	public void attributeAndDeeperElementFilters() {
		assertFiltered("<a><b k='SECRET'>x</b><c><d><e>SECRET</e></d></c></a>", 
				"<a><bk='[*****]'>x</b><c><d><e>[*****]</e></d></c></a>", "/a/b/@k", "/a/c/d/e");
	}

	@Test
	public void attributeFiltersAtDifferentLevels() {
		assertFiltered("<a k='SECRET'><b><c k='SECRET'>x</c></b><b><c k='SECRET'>x</c></b></a>", 
				"<ak='[*****]'><b><ck='[*****]'>x</c></b><b><ck='[*****]'>x</c></b></a>", "/a/@k", "/a/b/c/@k");
	}

	@Test
	public void mixedContent() {
		String[][] expressions = {{"/a/b"}, {"/a/b", "/x/y"}, {"//b"}};
		for(String[] expression : expressions) {
			assertFiltered("<a><b>SECRET<!-- x -->SECRET</b>z</a>", "<a><b>[*****]<!--x-->[*****]</b>z</a>", expression);
			assertFiltered("<a><b>SECRET<?x y?>SECRET</b>z</a>", "<a><b>[*****]<?xy?>[*****]</b>z</a>", expression);
			assertFiltered("<a><b>SECRET<![CDATA[SECRET]]>SECRET</b>z</a>", "<a><b>[*****]<![CDATA[[*****]]]>[*****]</b>z</a>", expression);
			assertFiltered("<a><b>SECRET<i/>SECRET</b>z</a>", "<a><b>[*****]<i/>[*****]</b>z</a>", expression);
			assertFiltered("<a><b>SECRET<i>y</i>SECRET<i>y</i><![CDATA[SECRET]]></b>z</a>", "<a><b>[*****]<i>y</i>[*****]<i>y</i><![CDATA[[*****]]]></b>z</a>", expression);
		}
	}

	@Test
	public void whitespaceBetweenChildrenIsNotAnonymized() {
		assertFiltered("<a><b>\n  <i>y</i>\n  <i>y</i>\n</b></a>", "<a><b><i>y</i><i>y</i></b></a>", "/a/b");
		assertFiltered("<a><b>\n  <i>y</i>\n  <i>y</i>\n</b></a>", "<a><b><i>y</i><i>y</i></b></a>", "//b");
	}

	@Test
	public void nestedAnyElement() {
		assertFiltered("<b>SECRET<b>SECRET</b>SECRET</b>", "<b>[*****]<b>[*****]</b>[*****]</b>", "//b");
	}

	@Test
	public void sensitiveFilters() {
		for(XmlFilter filter : filters("/a/b")) {
			assertEquals(true, com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.isSensitive(filter));
		}
		for(XmlFilter filter : filters()) {
			assertFalse(com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.isSensitive(filter));
		}
		assertFalse(com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.isSensitive(null));
	}
}
