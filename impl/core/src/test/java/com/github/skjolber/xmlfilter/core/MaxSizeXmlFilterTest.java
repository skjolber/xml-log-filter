package com.github.skjolber.xmlfilter.core;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.xml.sax.InputSource;
import org.xml.sax.helpers.DefaultHandler;

import com.github.skjolber.xmlfilter.XmlFilter;

public class MaxSizeXmlFilterTest {

	// Q is only used in sensitive values
	private static final String XML = "<?xml version=\"1.0\"?><!DOCTYPE a [<!ELEMENT a (b)><!-- ' -->]><n:a xmlns:n='x'>\n <b>QQQ</b>\n <c k=\"QQQ\" l='v'>text &amp; <!-- c > --></c>"
			+ "<n:b >QQQ<d l='v'>QQQ</d> <?p i > ?>QQQ&lt;<![CDATA[QQQ]]>QQQ\uD83D\uDE00</n:b><c><![CDATA[<x>]\uD83D\uDE00]]></c><b/><b>QQQ</b></n:a>";

	private static final int ROOT_END = XML.indexOf('>', XML.indexOf("<n:a")) + 1;

	private static String process(String xml, int maxSize) {
		String result = new MaxSizeXmlFilter(maxSize).process(xml);

		// same for incomplete input
		assertEquals(result, new MaxSizeXmlFilter(-1).process(xml.substring(0, Math.min(maxSize, xml.length()))));
		return result;
	}

	private static String process(String xml) {
		return new MaxSizeXmlFilter(-1).process(xml);
	}

	private static void assertWellformed(String xml) {
		assertDoesNotThrow(() -> {
			var builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
			builder.setErrorHandler(new DefaultHandler());
			builder.parse(new InputSource(new StringReader(xml)));
		}, xml);
	}

	@Test
	public void text() {
		String xml = "<a><b>text</b><c>v</c></a>";
		assertNull(process(xml, 0));
		assertNull(process(xml, 2));
		assertEquals("<a><!-- [TRUNCATED] --></a>", process(xml, 3));
		assertEquals("<a><!-- [TRUNCATED] --></a>", process(xml, 5));
		assertEquals("<a><b><!-- [TRUNCATED] --></b></a>", process(xml, 6));
		assertEquals("<a><b>te<!-- [TRUNCATED] --></b></a>", process(xml, 8));
		assertEquals("<a><b>text<!-- [TRUNCATED] --></b></a>", process(xml, 12));
		assertEquals("<a><b>text</b><!-- [TRUNCATED] --></a>", process(xml, 14));
		assertEquals(xml, process(xml, xml.length()));
		assertEquals(xml, process(xml, xml.length() + 1));
	}

	@Test
	public void entity() {
		assertEquals("<a>x<!-- [TRUNCATED] --></a>", process("<a>x&amp;y</a>", 8));
		assertEquals("<a>x&amp;<!-- [TRUNCATED] --></a>", process("<a>x&amp;y</a>", 9));
	}

	@Test
	public void partialMarkupIsDropped() {
		for(String partial : new String[]{"<", "<c", "<c ", "<c k", "<c k=", "<c k='>", "<c k='v'", "<c/", "</", "</a", "<!", "<!-", "<!--", "<!-- >", "<![", "<![CDATA", "<?", "<?x", "<?x >"}) {
			assertEquals("<a><b>x</b>t<!-- [TRUNCATED] --></a>", process("<a><b>x</b>t" + partial), partial);
		}
	}

	@Test
	public void cdata() {
		for(String partial : new String[]{"", "]", "]]"}) {
			assertEquals("<a><![CDATA[<x>]]><!-- [TRUNCATED] --></a>", process("<a><![CDATA[<x>" + partial), partial);
		}
	}

	@Test
	public void markupStartDoesNotOverlapEnd() {
		for(String xml : new String[]{"<a><!--> x --><b/></a>", "<a><!----><b/></a>", "<a><![CDATA[]>]]><b/></a>", "<a><![CDATA[]]><b/></a>", "<a><?x?><b/></a>"}) {
			assertEquals(xml, process(xml, xml.length()));
			for(int i = 3; i < xml.length(); i++) {
				assertWellformed(process(xml, i));
			}
		}
		assertEquals("<a><!-- [TRUNCATED] --></a>", process("<a><!--> x --><b/></a>", 13));
	}

	@Test
	public void names() {
		assertEquals("<x:a k='/>'><b\n><c\tk=\"'\"><!-- [TRUNCATED] --></c></b></x:a>", process("<x:a k='/>'><b\n><c\tk=\"'\">"));
	}

	@Test
	public void unsupported() {
		assertNull(process(""));
		assertNull(process("text"));
		assertNull(process("</a>"));
		assertNull(process("<a></a></a>"));
		assertNull(process("<a>< >x"));
		assertNull(process("<?xml version='1.0'"));
		assertNull(process("<!DOCTYPE a [<!ELEMENT a (b)>"));
	}

	@Test
	public void configuration() {
		assertEquals(10, new MaxSizeXmlFilter(10).getMaxSize());
		assertEquals(-1, new MaxSizeXmlFilter(-1).getMaxSize());
		assertThrows(IllegalArgumentException.class, () -> new MaxSizeXmlFilter(-2));
	}

	@Test
	public void offsetAndLength() {
		StringBuilder buffer = new StringBuilder("x");
		char[] chars = "</z><a><b>text</b></a></z>".toCharArray();
		assertTrue(new MaxSizeXmlFilter(8).process(chars, 4, 18, buffer));
		assertEquals("x<a><b>te<!-- [TRUNCATED] --></b></a>", buffer.toString());

		buffer.setLength(1);
		assertTrue(new MaxSizeXmlFilter(-1).process(chars, 4, 18, buffer));
		assertEquals("x<a><b>text</b></a>", buffer.toString());

		// output is unaffected on failure
		buffer.setLength(1);
		assertFalse(new MaxSizeXmlFilter(-1).process(chars, 4, 22, buffer));
		assertEquals("x", buffer.toString());
	}

	@Test
	public void documentType() {
		for(String subset : new String[]{"<?pi > <fake> ?>", "<?pi ' ?>", "<!-- c --><!ELEMENT a ANY>", "<!--> <fake> ' --><!ELEMENT a ANY><?x?>", "<!ENTITY e '<fake>'>"}) {
			String xml = "<!DOCTYPE a [" + subset + "]><a/>";
			assertWellformed(xml);
			assertEquals(xml, process(xml, xml.length()));
			for(int i = 0; i < xml.length(); i++) {
				assertNull(process(xml, i), xml.substring(0, i));
			}
		}
	}

	@Test
	public void maxTextNodeLengthAppliesBeforeMessage() {
		String[][] filters = {{null, null}, {"/x/y", null}, {null, "/x/y"}, {"/x/y,/x/z", null}};
		for(boolean indent : new boolean[]{false, true}) {
			for(String[] filter : filters) {
				DefaultXmlFilterFactory factory = new DefaultXmlFilterFactory();
				factory.setIndent(indent);
				factory.setMaxTextNodeLength(2);
				if(filter[0] != null) {
					factory.setAnonymizeFilters(filter[0].split(","));
				}
				if(filter[1] != null) {
					factory.setPruneFilters(filter[1]);
				}
				XmlFilter xmlFilter = factory.newXmlFilter();
				assertEquals("<a>ab...[TRUNCATEDBY6]<!--[TRUNCATED]--></a>", xmlFilter.process(process("<a>abcdefghijk</a>", 11)).replaceAll("\\s", ""), xmlFilter.toString());
				assertEquals("<a>ab<!--[TRUNCATED]--></a>", xmlFilter.process(process("<a>abcdefghijk</a>", 5)).replaceAll("\\s", ""), xmlFilter.toString());
				// formatting is not text
				assertEquals("<a><!--c--><b/></a>", xmlFilter.process("<a>\n     <!-- c -->\n     <b/></a>").replaceAll("\\s", ""), xmlFilter.toString());
			}
		}
	}

	@Test
	public void cutAfterRoot() {
		assertEquals("<a/><!-- [TRUNCATED] -->", new MaxSizeXmlFilter(10).process("<a/><!-- comment -->"));
		assertEquals("<a/><!-- comment -->", new MaxSizeXmlFilter(20).process("<a/><!-- comment -->"));
	}

	@Test
	public void messageIsKeptByOtherFilters() {
		for(boolean indent : new boolean[]{false, true}) {
			DefaultXmlFilterFactory factory = new DefaultXmlFilterFactory();
			factory.setIndent(indent);
			factory.setAnonymizeFilters("/a/b");
			String result = factory.newXmlFilter().process(process("<a><b>SECRET</b></a>", 9));
			assertEquals("<a><b>[*****]<!--[TRUNCATED]--></b></a>", result.replaceAll("\\s", ""));
		}
	}

	@Test
	public void deep() {
		int depth = 1000;
		assertEquals("<a>".repeat(depth) + "<!-- [TRUNCATED] -->" + "</a>".repeat(depth), process("<a>".repeat(depth)));
	}

	@Test
	public void resultIsWellformedForAllSizes() {
		assertWellformed(XML);
		for(int i = 0; i <= XML.length(); i++) {
			String result = process(XML, i);
			if(i < ROOT_END) {
				assertNull(result);
			} else {
				assertWellformed(result);
			}
		}
		assertEquals(XML, process(XML, XML.length()));
	}

	@Test
	public void sensitiveValuesAreHiddenForAllSizes() {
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

					for(int i = ROOT_END; i <= XML.length(); i++) {
						String limited = process(XML, i);
						String result = filter.process(limited);
						assertNotNull(result, filter + " " + limited);
						assertFalse(result.contains("Q"), result);
					}
				}
			}
		}
	}

	@Test
	public void completeDocumentsAreNotModified() throws Exception {
		List<Path> files;
		try (Stream<Path> stream = Files.walk(Paths.get("../../support/test/src/main/resources/xml"))) {
			files = stream.filter(p -> p.toString().endsWith(".xml")).collect(Collectors.toList());
		}
		assertTrue(files.size() > 50, "" + files.size());
		for(Path file : files) {
			String xml = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
			assertEquals(xml, new MaxSizeXmlFilter(xml.length()).process(xml), file.toString());
		}
	}
}
