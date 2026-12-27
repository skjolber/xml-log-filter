package com.github.skjolber.xmlfilter.stax.soap;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.XmlFilter;

/**
 * 
 * What comes after the headers, or after the last match, must not be changed. 
 * 
 */

public class StAXSoapHeaderXmlFilterStructureTest extends BaseStAXSoapHeaderXmlFilterTest {

	private static final String START = "<s:Envelope xmlns:s=\"urn:s\"><s:Header s:x=\"1\"><b><c k=\"1\">%s</c><d/></b><b><c k=\"2\">%s</c></b><e f=\"3\">4</e></s:Header>";
	private static final String END = "<s:Body id=\"5\"><b k=\"6\"><c>7</c></b><!-- comment --><?p i?><f g=\"8\"/><![CDATA[9]]></s:Body></s:Envelope>";

	private static final String ANONYMIZED = "[*****]";
	private static final String PRUNED = "<!-- [SUBTREE REMOVED] -->";

	private static final String PATH = "/Envelope/Header/b/c";

	private static String document(String first, String second) {
		return String.format(START, first, second) + END;
	}

	private static void assertFiltered(String expected, XmlFilter filter) {
		String output = filter.process(document("a", "b"));
		assertEquals(expected, output != null ? output.replace("&#x5d;", "]") : null);
	}

	private XmlFilter anonymize(String path, int filterMatches) {
		return new SingleXPathAnonymizeStAXSoapHeaderXmlFilter(true, path, filterMatches, xmlInputFactory, xmlOutputFactory);
	}

	private XmlFilter prune(int filterMatches) {
		return new SingleXPathPruneStAXSoapHeaderXmlFilter(true, PATH, filterMatches, xmlInputFactory, xmlOutputFactory);
	}

	@Test
	public void anonymize_matches_keepsStructure() {
		assertFiltered(document(ANONYMIZED, "b"), anonymize(PATH, 1));
		// no limit, limit at the last match, and above it
		for(int filterMatches : new int[] {-1, 2, 3}) {
			assertFiltered(document(ANONYMIZED, ANONYMIZED), anonymize(PATH, filterMatches));
		}
	}

	@Test
	public void anonymizeAttribute_matches_keepsStructure() {
		String document = document("a", "b");
		String first = document.replace("k=\"1\"", "k=\"" + ANONYMIZED + "\"");
		assertFiltered(first, anonymize(PATH + "/@k", 1));
		for(int filterMatches : new int[] {-1, 2, 3}) {
			assertFiltered(first.replace("k=\"2\"", "k=\"" + ANONYMIZED + "\""), anonymize(PATH + "/@k", filterMatches));
		}
	}

	@Test
	public void prune_matches_keepsStructure() {
		assertFiltered(document(PRUNED, "b"), prune(1));
		for(int filterMatches : new int[] {-1, 2, 3}) {
			assertFiltered(document(PRUNED, PRUNED), prune(filterMatches));
		}
	}

	@Test
	public void noMatch_keepsDocument() {
		assertFiltered(document("a", "b"), anonymize("/Envelope/Header/x", -1));
	}
}
