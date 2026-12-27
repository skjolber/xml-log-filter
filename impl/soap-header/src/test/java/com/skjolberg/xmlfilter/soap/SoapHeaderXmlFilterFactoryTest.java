package com.skjolberg.xmlfilter.soap;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.XmlFilter;

public class SoapHeaderXmlFilterFactoryTest {

	private static final String XML = "<Envelope><Header><a>1</a><b>2</b></Header><Body><a>3</a></Body></Envelope>";

	@Test
	public void newXmlFilter_singleAnonymize_anonymizes() {
		SoapHeaderXmlFilterFactory factory = new SoapHeaderXmlFilterFactory();
		factory.setAnonymizeFilters("/Envelope/Header/a");
		
		XmlFilter filter = factory.newXmlFilter();
		assertEquals(SingleXPathAnonymizeSoapHeaderXmlFilter.class, filter.getClass());
		assertEquals(XML.replace("<a>1</a>", "<a>[*****]</a>"), filter.process(XML));
	}

	@Test
	public void newXmlFilter_singlePrune_prunes() {
		SoapHeaderXmlFilterFactory factory = new SoapHeaderXmlFilterFactory();
		factory.setPruneFilters("/Envelope/Header/a");
		
		XmlFilter filter = factory.newXmlFilter();
		assertEquals(SingleXPathPruneSoapHeaderXmlFilter.class, filter.getClass());
		assertEquals(XML.replace("<a>1</a>", "<a><!-- [SUBTREE REMOVED] --></a>"), filter.process(XML));
	}
}
