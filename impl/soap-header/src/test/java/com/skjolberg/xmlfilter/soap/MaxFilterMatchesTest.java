package com.skjolberg.xmlfilter.soap;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class MaxFilterMatchesTest {

	private static final String PRUNED = "<!-- [SUBTREE REMOVED] -->";
	private static final String ANON = "[*****]";

	private static String soap(String a, String b, String c) {
		return "<Envelope><Header><S>" + a + "</S><S>" + b + "</S><S>" + c + "</S></Header><Body>x</Body></Envelope>";
	}

	@Test
	public void prune() {
		String xml = soap("1", "2", "3");
		assertEquals(soap(PRUNED, "2", "3"), new SingleXPathPruneSoapHeaderXmlFilter(true, "/Envelope/Header/S", 1).process(xml));
		assertEquals(soap(PRUNED, PRUNED, "3"), new SingleXPathPruneSoapHeaderXmlFilter(true, "/Envelope/Header/S", 2).process(xml));
		assertEquals(soap(PRUNED, PRUNED, PRUNED), new SingleXPathPruneSoapHeaderXmlFilter(true, "/Envelope/Header/S", 3).process(xml));
		assertEquals(soap(PRUNED, PRUNED, PRUNED), new SingleXPathPruneSoapHeaderXmlFilter(true, "/Envelope/Header/S", -1).process(xml));
	}

	@Test
	public void anonymize() {
		String xml = soap("1", "2", "3");
		assertEquals(soap(ANON, "2", "3"), new SingleXPathAnonymizeSoapHeaderXmlFilter(true, "/Envelope/Header/S", 1).process(xml));
		assertEquals(soap(ANON, ANON, "3"), new SingleXPathAnonymizeSoapHeaderXmlFilter(true, "/Envelope/Header/S", 2).process(xml));
		assertEquals(soap(ANON, ANON, ANON), new SingleXPathAnonymizeSoapHeaderXmlFilter(true, "/Envelope/Header/S", 3).process(xml));
		assertEquals(soap(ANON, ANON, ANON), new SingleXPathAnonymizeSoapHeaderXmlFilter(true, "/Envelope/Header/S", -1).process(xml));
	}

	@Test
	public void anonymizeCountsElementsNotRanges() {
		String xml = soap("1<i/>1<!-- x -->1", "<![CDATA[2]]>", "3");
		assertEquals(soap(ANON + "<i/>" + ANON + "<!-- x -->" + ANON, "<![CDATA[" + ANON + "]]>", "3"), 
				new SingleXPathAnonymizeSoapHeaderXmlFilter(true, "/Envelope/Header/S", 2).process(xml));
	}

	@Test
	public void anonymizeAttributes() {
		String xml = "<Envelope><Header><S k='1'/><S k='2'/><S k='3'/></Header><Body>x</Body></Envelope>";
		assertEquals("<Envelope><Header><S k='[*****]'/><S k='[*****]'/><S k='3'/></Header><Body>x</Body></Envelope>", 
				new SingleXPathAnonymizeSoapHeaderXmlFilter(true, "/Envelope/Header/S/@k", 2).process(xml));
	}

	@Test
	public void anonymizeSubtreeCountsMatchingElement() {
		String xml = soap("<u>1</u><p>1</p>", "<u>2</u>", "3");
		assertEquals(soap("<u>" + ANON + "</u><p>" + ANON + "</p>", "<u>" + ANON + "</u>", "3"), 
				new SingleXPathAnonymizeSoapHeaderXmlFilter(true, "/Envelope/Header/S", 2).process(xml));
	}

	@Test
	public void anonymizeSubtreeIncludesBody() {
		assertEquals("<Envelope><Header><S>" + ANON + "</S></Header><Body>" + ANON + "</Body></Envelope>", 
				new SingleXPathAnonymizeSoapHeaderXmlFilter(true, "/Envelope", -1).process("<Envelope><Header><S>1</S></Header><Body>x</Body></Envelope>"));
	}
}
