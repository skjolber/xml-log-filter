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
			assertFiltered("<a><b>SECRET<i>y</i>SECRET<i>y</i><![CDATA[SECRET]]></b>z</a>", "<a><b>[*****]<i>[*****]</i>[*****]<i>[*****]</i><![CDATA[[*****]]]></b>z</a>", expression);
		}
	}

	@Test
	public void whitespaceBetweenChildrenIsNotAnonymized() {
		assertFiltered("<a><b>\n  <i>y</i>\n  <i>y</i>\n</b></a>", "<a><b><i>[*****]</i><i>[*****]</i></b></a>", "/a/b");
		assertFiltered("<a><b>\n  <i>y</i>\n  <i>y</i>\n</b></a>", "<a><b><i>[*****]</i><i>[*****]</i></b></a>", "//b");
	}

	@Test
	public void nestedAnyElement() {
		assertFiltered("<b>SECRET<b>SECRET</b>SECRET</b>", "<b>[*****]<b>[*****]</b>[*****]</b>", "//b");
	}

	@Test
	public void subtree() {
		String[][] expressions = {{"/a/b"}, {"/a/b", "/x/y"}, {"//b"}, {"/a/b", "//d"}, {"/a/b", "/a/b/c/d"}};
		for(String[] expression : expressions) {
			assertFiltered("<a><x>1</x><b><c>SECRET<d>SECRET</d><e/></c><f><![CDATA[SECRET]]></f></b><x>2</x><b><c>SECRET</c></b><b/><x>3</x></a>", 
					"<a><x>1</x><b><c>[*****]<d>[*****]</d><e/></c><f><![CDATA[[*****]]]></f></b><x>2</x><b><c>[*****]</c></b><b/><x>3</x></a>", expression);
		}
	}

	@Test
	public void pruneWithinAnonymizedSubtree() {
		for(boolean indent : new boolean[]{false, true}) {
			for(int maxLength : new int[]{-1, 1000}) {
				DefaultXmlFilterFactory factory = new DefaultXmlFilterFactory();
				factory.setIndent(indent);
				factory.setMaxTextNodeLength(maxLength);
				factory.setAnonymizeFilters("/a/b");
				factory.setPruneFilters("/a/b/c");
				assertEquals("<a><b>[*****]<c><!--[SUBTREEREMOVED]--></c><d>[*****]</d></b><e>x</e></a>", 
						factory.newXmlFilter().process("<a><b>SECRET<c><d>SECRET</d></c><d>SECRET</d></b><e>x</e></a>").replaceAll("\\s", ""));
			}
		}
	}

	@Test
	public void whitespaceAroundEquals() {
		String[][] expressions = {{"/a/b/@k"}, {"/a/b/@k", "/x/y"}, {"/a/b/@k", "/a/b/@z"}};
		for(String[] expression : expressions) {
			for(String equals : new String[]{"=", " =", "= ", " = ", "\n=\t", "  =  "}) {
				for(String quote : new String[]{"'", "\""}) {
					for(boolean indent : new boolean[]{false, true}) {
						for(int maxLength : new int[]{-1, 1000}) {
							DefaultXmlFilterFactory factory = new DefaultXmlFilterFactory();
							factory.setIndent(indent);
							factory.setMaxTextNodeLength(maxLength);
							factory.setAnonymizeFilters(expression);
							String xml = "<a><b j" + equals + quote + "=" + quote + " n:k" + equals + quote + "%s" + quote + " l" + equals + quote + "v" + quote + "/></a>";
							assertEquals(String.format(xml, "[*****]").replaceAll("\\s", ""), 
									String.valueOf(factory.newXmlFilter().process(String.format(xml, "SECRET"))).replaceAll("\\s", ""), factory.newXmlFilter().toString());
						}
					}
				}
			}
		}
	}

	@Test
	public void documentTypeWithProcessingInstructionOrComment() {
		for(String subset : new String[]{"<?pi > <fake> ?>", "<?pi ' ?>", "<!-- c --><!ELEMENT a ANY>", "<!--> <fake> ' --><!ELEMENT a ANY><?x?>", "<!ENTITY e '<fake>'>"}) {
			for(int maxLength : new int[]{-1, 1000}) {
				DefaultXmlFilterFactory factory = new DefaultXmlFilterFactory();
				factory.setMaxTextNodeLength(maxLength);
				factory.setAnonymizeFilters("/a/b");
				String xml = "<!DOCTYPE a [" + subset + "]><a><b>%s</b></a>";
				assertEquals(String.format(xml, "[*****]"), factory.newXmlFilter().process(String.format(xml, "SECRET")));
			}
		}
	}

	@Test
	public void attributeFilterDoesNotAnonymizeSubtree() {
		assertFiltered("<a><b k='SECRET'><c>x</c></b></a>", "<a><bk='[*****]'><c>x</c></b></a>", "/a/b/@k");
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
