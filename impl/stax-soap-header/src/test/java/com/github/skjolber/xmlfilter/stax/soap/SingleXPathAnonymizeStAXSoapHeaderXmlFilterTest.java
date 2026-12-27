package com.github.skjolber.xmlfilter.stax.soap;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.XmlFilter;

public class SingleXPathAnonymizeStAXSoapHeaderXmlFilterTest extends BaseStAXSoapHeaderXmlFilterTest {

	/* TODO double max length
	@Test
	public void filter_xpath_maxlength() throws Exception {
		String[] regularXPaths = {DEFAULT_XPATH, DEFAULT_WILDCARD_XPATH};
		
		List<XmlFilter> filters = new ArrayList<>();
		for(String xpath : regularXPaths) {
			filters.add(new SingleXPathAnonymizeStAXSoapHeaderXmlFilter(true, xpath, DEFAULT_MAX_LENGTH, DEFAULT_MAX_LENGTH));
			filters.add(new SingleXPathAnonymizeStAXSoapHeaderXmlFilter(false, xpath, DEFAULT_MAX_LENGTH, DEFAULT_MAX_LENGTH));

		}
		assertProcess(filters);
	}
	*/

	@Test
	public void filter_text_filtered() throws Exception {
		String[] regularXPaths = {DEFAULT_XPATH, DEFAULT_WILDCARD_XPATH, DEFAULT_ATTRIBUTE_XPATH, DEFAULT_ATTRIBUTE_WILDCARD_XPATH};
		
		List<XmlFilter> filters = new ArrayList<>();
		for(String xpath : regularXPaths) {
			filters.add(new SingleXPathAnonymizeStAXSoapHeaderXmlFilter(true, xpath, -1, xmlInputFactory, xmlOutputFactory));
			filters.add(new SingleXPathAnonymizeStAXSoapHeaderXmlFilter(false, xpath, -1, xmlInputFactory, xmlOutputFactory));
		}
		assertProcess(filters);
	}	

	@Test
	public void filter_passthrough_xpath() throws Exception {
		String[] passthroughXPaths = {PASSTHROUGH_XPATH};
		List<XmlFilter> filters = new ArrayList<>();
		for(String xpath : passthroughXPaths) {
			filters.add(new SingleXPathAnonymizeStAXSoapHeaderXmlFilter(true, xpath, -1, xmlInputFactory, xmlOutputFactory));
		}
		assertProcess(filters);
	}
	
	@Test
	public void filter_textWithAny_throwsException() throws Exception {
		Assertions.assertThrows(IllegalArgumentException.class, () -> {
			new SingleXPathAnonymizeStAXSoapHeaderXmlFilter(true, DEFAULT_ANY_XPATH, -1, xmlInputFactory, xmlOutputFactory);
		});
	}
	
	@Test
	public void filter_invalidXML_noFiltering() throws Exception {
		XmlFilter filter = new SingleXPathAnonymizeStAXSoapHeaderXmlFilter(true, DEFAULT_XPATH, -1, xmlInputFactory, xmlOutputFactory);
		assertNull(filter.process("</xml>"));
	}

	@Test
	public void filter_invalidRange_noFiltering() throws Exception {
		XmlFilter filter = new SingleXPathAnonymizeStAXSoapHeaderXmlFilter(true, DEFAULT_XPATH, -1, xmlInputFactory, xmlOutputFactory);
		assertFalse(filter.process("<xml></xml>".toCharArray(), 0, 100, new StringBuilder()));
	}
	@Test
	public void testSoap1k() throws IOException {
		String string = IOUtils.toString(getClass().getResourceAsStream("/soap/1k.xml"), StandardCharsets.UTF_8);
		
		String xpath = "/Envelope/Header/Security/UsernameToken/Password";
		XmlFilter filter = new SingleXPathAnonymizeStAXSoapHeaderXmlFilter(true, xpath, 1, xmlInputFactory, xmlOutputFactory);
		
		System.out.println(filter.process(string));

		
	}

	@Test
	public void filter_subtree() throws Exception {
		XmlFilter filter = new SingleXPathAnonymizeStAXSoapHeaderXmlFilter(false, "/a/b/c", -1, xmlInputFactory, xmlOutputFactory);
		String result = filter.process("<a><b><c>SECRET<!-- x -->SECRET<d>SECRET</d> <e><![CDATA[SECRET]]></e>SECRET</c><f>keep</f></b></a>");
		Assertions.assertNotNull(result);
		// the end bracket might be escaped
		Assertions.assertEquals("<a><b><c>[*****]<!-- x -->[*****]<d>[*****]</d> <e><![CDATA[[*****]]]></e>[*****]</c><f>keep</f></b></a>", 
				result.replace("&#x5d;", "]"));
	}

	@Test
	public void filter_sameNameInOtherElements_notFiltered() throws Exception {
		// after an empty element, and after an end tag. Only compare until the last match.
		XmlFilter filter = new SingleXPathAnonymizeStAXSoapHeaderXmlFilter(true, "/Envelope/Header/b/c", 2, xmlInputFactory, xmlOutputFactory);
		String output = filter.process("<Envelope><Header><b k=\"1\"/><x><c>1</c></x><c>1</c><b><c>2</c><d/></b><c>3</c><x><c>3</c></x><b><c>4</c></b></Header><Body>5</Body></Envelope>").replace("&#x5d;", "]");
		assertTrue(output.startsWith("<Envelope><Header><b k=\"1\"/><x><c>1</c></x><c>1</c><b><c>[*****]</c><d/></b><c>3</c><x><c>3</c></x><b><c>[*****]</c></b>"), output);
	}
}
