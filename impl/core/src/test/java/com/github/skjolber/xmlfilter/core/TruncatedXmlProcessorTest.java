package com.github.skjolber.xmlfilter.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.XmlFilter;
import com.github.skjolber.xmlfilter.filter.TruncatedXmlProcessor;

public class TruncatedXmlProcessorTest {

	private static final XmlFilter FILTER = new SingleXPathAnonymizeXmlFilter(false, "/a/b");

	private static String process(String xml) {
		return TruncatedXmlProcessor.process(FILTER, xml);
	}

	@Test
	public void text() {
		assertEquals("<a><b>[*****]</b><c>v", process("<a><b>SECRET</b><c>v"));
		assertEquals("<a><b>[*****]", process("<a><b>SEC"));
		assertEquals("<a><b>", process("<a><b>"));
		assertEquals("<a>", process("<a>"));
		assertEquals("<a><c>x", process("<a><c>x&am"));
		assertEquals("<a><c>x&amp;", process("<a><c>x&amp;"));
	}

	@Test
	public void partialMarkupIsDropped() {
		for(String partial : new String[]{"<", "<c", "<c ", "<c k", "<c k=", "<c k='>", "<c k='v'", "<c/", "</", "</a", "<!", "<!-", "<!-- >", "<![", "<![CDATA", "<?x", "<?x >"}) {
			assertEquals("<a><b>[*****]</b>t", process("<a><b>SECRET</b>t" + partial), partial);
		}
	}

	@Test
	public void cdata() {
		assertEquals("<a><b><![CDATA[[*****]", process("<a><b><![CDATA[SEC<x>"));
		for(String partial : new String[]{"", "]", "]]"}) {
			assertEquals("<a><c><![CDATA[<x>", process("<a><c><![CDATA[<x>" + partial), partial);
		}
	}

	@Test
	public void namespacesAndAttributes() {
		assertEquals("<x:a k=\"'\"><x:b k='v'>[*****]</x:b ><y:c>v", process("<x:a k=\"'\"><x:b k='v'>SECRET</x:b ><y:c>v"));
		// the filters do not support this
		assertNull(process("<a><b k='/>'>SECRET"));
		assertNull(process("<a><b k='/>'>SECRET</b><c>v"));
	}

	@Test
	public void documentType() {
		assertEquals("<!DOCTYPE a [<!ELEMENT a (b)><!-- ' -->]><a><b>[*****]", process("<!DOCTYPE a [<!ELEMENT a (b)><!-- ' -->]><a><b>SEC"));
		assertNull(process("<!DOCTYPE a [<!ELEMENT a (b)>"));
	}

	@Test
	public void prune() {
		XmlFilter filter = new SingleXPathPruneXmlFilter(false, "/a/b");
		assertEquals("<a><b><!-- [SUBTREE REMOVED] --></b>", TruncatedXmlProcessor.process(filter, "<a><b>SECRET</b>"));
		assertEquals("<a><b><!-- [SUBTREE REMOVED] -->", TruncatedXmlProcessor.process(filter, "<a><b><c><b>SEC"));
	}

	@Test
	public void unsupported() {
		// not truncated
		assertNull(process("<a><b>SECRET</b></a>"));
		// malformed
		assertNull(process("<a><b>SECRET</c>"));
		assertNull(process("</a>"));
		assertNull(process("<a>< >x"));
		// nothing to filter
		assertNull(process(""));
		assertNull(process("SECRET"));
		assertNull(process("<?xml version='1.0'"));
	}

	@Test
	public void sensitiveValuesAreHiddenRegardlessOfLength() {
		// Q is only used in sensitive values
		String xml = "<?xml version=\"1.0\"?><!DOCTYPE a><n:a xmlns:n='x'>\n <b>QQQ</b>\n <c k=\"QQQ\" l='v'>text &amp; <!-- c --></c>"
				+ "<n:b >QQQ<d l='v'>QQQ</d> <?p i?>QQQ&lt;<![CDATA[QQQ]]>QQQ</n:b><c><![CDATA[x]]></c><b/><b>QQQ</b></n:a>";
		int rootStart = xml.indexOf("<n:a");
		int rootEnd = xml.indexOf('>', rootStart) + 1;

		String[][] prunes = {null, {"/a/b"}, {"//b"}};
		String[][] anonymizes = {{"/a/b", "/a/c/@k"}, {"/a/c/@k"}, {"/a/c/@k"}};

		for(int k = 0; k < prunes.length; k++) {
			for(boolean indent : new boolean[]{false, true}) {
				for(int maxLength : new int[]{-1, 2}) {
					DefaultXmlFilterFactory factory = new DefaultXmlFilterFactory();
					factory.setIndent(indent);
					factory.setMaxTextNodeLength(maxLength);
					factory.setMaxCDATANodeLength(maxLength);
					factory.setAnonymizeFilters(anonymizes[k]);
					factory.setPruneFilters(prunes[k]);
					XmlFilter filter = factory.newXmlFilter();

					for(int i = 0; i < xml.length(); i++) {
						String result = TruncatedXmlProcessor.process(filter, xml.substring(0, i));
						if(i < rootEnd) {
							assertNull(result);
						} else {
							assertNotNull(result, filter + " " + xml.substring(0, i));
							assertFalse(result.contains("Q"), result);
						}
					}
				}
			}
		}
	}
}
