package com.github.skjolber.xmlfilter.stax;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.XmlFilter;

public class SingleXPathAnonymizeMaxNodeLengthStAXXmlFilterTest extends SingleXPathStAXXmlFilterTest {

	/* TODO double max length
	@Test
	public void filter_xpath_maxlength() throws Exception {
		String[] regularXPaths = {DEFAULT_XPATH, DEFAULT_WILDCARD_XPATH};
		
		List<XmlFilter> filters = new ArrayList<>();
		for(String xpath : regularXPaths) {
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(true, xpath, DEFAULT_MAX_LENGTH, DEFAULT_MAX_LENGTH));
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(false, xpath, DEFAULT_MAX_LENGTH, DEFAULT_MAX_LENGTH));

		}
		assertProcess(filters);
	}
	*/

	@Test
	public void filter_text_filtered() throws Exception {
		String[] regularXPaths = {DEFAULT_XPATH, DEFAULT_WILDCARD_XPATH, DEFAULT_ATTRIBUTE_XPATH, DEFAULT_ATTRIBUTE_WILDCARD_XPATH};
		
		List<XmlFilter> filters = new ArrayList<>();
		for(String xpath : regularXPaths) {
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(true, xpath, -1, -1, xmlInputFactory, xmlOutputFactory));
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(false, xpath, -1, -1, xmlInputFactory, xmlOutputFactory));
		}
		assertProcess(filters);
	}	
	
	@Test
	public void filter_xpath_maxlength_cdata() throws Exception {
		String[] regularXPaths = {DEFAULT_XPATH, DEFAULT_WILDCARD_XPATH};
		
		List<XmlFilter> filters = new ArrayList<>();
		for(String xpath : regularXPaths) {
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(true, xpath, -1, DEFAULT_MAX_LENGTH, xmlInputFactory, xmlOutputFactory));
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(false, xpath, 1, DEFAULT_MAX_LENGTH, xmlInputFactory, xmlOutputFactory));
		}
		assertProcess(filters);
		
	}

	@Test
	public void filter_xpath_maxlength_text() throws Exception {
		String[] regularXPaths = {DEFAULT_XPATH, DEFAULT_WILDCARD_XPATH};
		
		List<XmlFilter> filters = new ArrayList<>();
		for(String xpath : regularXPaths) {
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(true, xpath, DEFAULT_MAX_LENGTH, -1, xmlInputFactory, xmlOutputFactory));
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(false, xpath, DEFAULT_MAX_LENGTH, -1, xmlInputFactory, xmlOutputFactory));
		}
		assertProcess(filters);
		
	}

	@Test
	public void filter_maxlength_text() throws Exception {
		String[] regularXPaths = {PASSTHROUGH_XPATH};
		
		List<XmlFilter> filters = new ArrayList<>();
		for(String xpath : regularXPaths) {
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(true, xpath, DEFAULT_MAX_LENGTH, -1, xmlInputFactory, xmlOutputFactory));
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(false, xpath, DEFAULT_MAX_LENGTH, -1, xmlInputFactory, xmlOutputFactory));
		}
		assertProcess(filters);
		
	}

	@Test
	public void filter_maxlength_cdata() throws Exception {
		String[] regularXPaths = {PASSTHROUGH_XPATH};
		
		List<XmlFilter> filters = new ArrayList<>();
		for(String xpath : regularXPaths) {
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(true, xpath, -1, DEFAULT_MAX_LENGTH, xmlInputFactory, xmlOutputFactory));
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(false, xpath, 1, DEFAULT_MAX_LENGTH, xmlInputFactory, xmlOutputFactory));
		}
		assertProcess(filters);
		
	}


	@Test
	public void filter_passthrough_xpath() throws Exception {
		String[] passthroughXPaths = {PASSTHROUGH_XPATH};
		List<XmlFilter> filters = new ArrayList<>();
		for(String xpath : passthroughXPaths) {
			filters.add(new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(true, xpath, -1, -1, xmlInputFactory, xmlOutputFactory));
		}
		assertProcess(filters);
		
	}
	
	@Test
	public void filter_textWithAny_throwsException() throws Exception {
		Assertions.assertThrows(IllegalArgumentException.class, () -> {
			new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(true, DEFAULT_ANY_XPATH, -1, -1, xmlInputFactory, xmlOutputFactory);
		});
	}
	
	@Test
	public void filter_invalidXML_noFiltering() throws Exception {
		XmlFilter filter = new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(true, DEFAULT_XPATH, -1, -1, xmlInputFactory, xmlOutputFactory);
		assertNull(filter.process("</xml>"));
	}

	@Test
	public void filter_invalidRange_noFiltering() throws Exception {
		XmlFilter filter = new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(true, DEFAULT_XPATH, -1, -1, xmlInputFactory, xmlOutputFactory);
		assertFalse(filter.process("<xml></xml>".toCharArray(), 0, 100, new StringBuilder()));
	}

	@Test
	public void filter_subtree() throws Exception {
		XmlFilter filter = new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(false, "/a/b/c", -1, -1, xmlInputFactory, xmlOutputFactory);
		String result = filter.process("<a><b><c>SECRET<!-- x -->SECRET<d>SECRET</d> <e><![CDATA[SECRET]]></e>SECRET</c><f>keep</f></b></a>");
		Assertions.assertNotNull(result);
		// the end bracket might be escaped
		Assertions.assertEquals("<a><b><c>[*****]<!-- x -->[*****]<d>[*****]</d> <e><![CDATA[[*****]]]></e>[*****]</c><f>keep</f></b></a>", 
				result.replace("&#x5d;", "]"));
	}

	@Test
	public void filter_sameNameInOtherElements_notFiltered() throws Exception {
		// after an empty element, and after an end tag
		XmlFilter filter = new SingleXPathAnonymizeMaxNodeLengthStAXXmlFilter(true, "/a/b/c", -1, -1, xmlInputFactory, xmlOutputFactory);
		assertEquals("<a><b k=\"1\"/><x><c>1</c></x><c>1</c><b><c>[*****]</c><d/></b><c>3</c><x><c>3</c></x><b><c>[*****]</c></b></a>", filter.process("<a><b k=\"1\"/><x><c>1</c></x><c>1</c><b><c>2</c><d/></b><c>3</c><x><c>3</c></x><b><c>4</c></b></a>").replace("&#x5d;", "]"));
	}
}
