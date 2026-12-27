package com.github.skjolber.xmlfilter.core;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.github.skjolber.xmlfilter.XmlFilterFactory;


public class XmlFilterFactoryTest extends BaseXmlFilterTest {

	@Test
	public void test_setters() throws Exception {
		DefaultXmlFilterFactory factory = new DefaultXmlFilterFactory();
		
		factory.setAnonymizeFilterList(Arrays.asList("/a/b"));
		factory.setPruneFilterList(Arrays.asList("/c/d"));

		assertThat(factory.getAnonymizeFilters(), is(new String[]{"/a/b"}));
		assertThat(factory.getPruneFilters(), is(new String[]{"/c/d"}));
	}

	@Test
	public void test_properties() throws Exception {
		DefaultXmlFilterFactory factory = new DefaultXmlFilterFactory();

		factory.setProperty(XmlFilterFactory.ANONYMIZE, "/a/b");
		factory.setProperty(XmlFilterFactory.PRUNE, Arrays.asList("/a/c"));
		factory.setProperty(XmlFilterFactory.MAX_TEXT_LENGTH, "100");
		factory.setProperty(XmlFilterFactory.MAX_CDATA_LENGTH, 100);
		factory.setProperty(XmlFilterFactory.MAX_XPATH_MATCHES, 5);
		factory.setProperty(XmlFilterFactory.IS_XML_DECLARATION, true);

		assertThat(factory.getAnonymizeFilters(), is(new String[]{"/a/b"}));
		assertThat(factory.getPruneFilters(), is(new String[]{"/a/c"}));
		assertThat(factory.getMaxFilterMatches(), is(5));
		assertThat(factory.newXmlFilter().process("<a><b>1</b><c>2</c></a>"), is("<a><b>[*****]</b><c><!-- [SUBTREE REMOVED] --></c></a>"));
		
		factory.setProperty(XmlFilterFactory.IS_INDENT, true);
		assertThat(factory.newXmlFilter() instanceof MultiXPathMaxNodeLengthXmlIndentationFilter, is(true));
	}

	@Test
	public void test_unknownProperty_throwsException() throws Exception {
		assertThrows(IllegalArgumentException.class, () -> new DefaultXmlFilterFactory().setProperty("abc", "def"));
	}
}
