package com.github.skjolber.xmlfilter.core;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.github.skjolber.indent.LinebreakType;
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

		factory.setProperty(XmlFilterFactory.IS_INDENT, "true");
		factory.setProperty(XmlFilterFactory.INDENT_CHARACTER, "\t");
		factory.setProperty(XmlFilterFactory.INDENT_COUNT, 1);
		factory.setProperty(XmlFilterFactory.INDENT_LINEBREAK, "\n");
		factory.setProperty(XmlFilterFactory.INDENT_PREPARED_LEVELS, "8");
		factory.setProperty(XmlFilterFactory.INDENT_RESET_LEVEL, 16);
		factory.setProperty(XmlFilterFactory.MAX_TEXT_LENGTH, "10");
		factory.setProperty(XmlFilterFactory.MAX_CDATA_LENGTH, 20);
		factory.setProperty(XmlFilterFactory.MAX_XPATH_MATCHES, 30);
		factory.setProperty(XmlFilterFactory.ANONYMIZE, "/a/b");
		factory.setProperty(XmlFilterFactory.PRUNE, Arrays.asList("/c/d"));
		factory.setProperty(XmlFilterFactory.IS_XML_DECLARATION, true);

		assertThat(factory.isIndent(), is(true));
		assertThat(factory.getIndentCharacter(), is('\t'));
		assertThat(factory.getIndentCount(), is(1));
		assertThat(factory.getIndentLinebreakType(), is(LinebreakType.LineFeed));
		assertThat(factory.getIndentPreparedLevels(), is(8));
		assertThat(factory.getIndentResetLevel(), is(16));
		assertThat(factory.getMaxTextNodeLength(), is(10));
		assertThat(factory.getMaxCDATANodeLength(), is(20));
		assertThat(factory.getMaxFilterMatches(), is(30));
		assertThat(factory.getAnonymizeFilters(), is(new String[]{"/a/b"}));
		assertThat(factory.getPruneFilters(), is(new String[]{"/c/d"}));
		assertThat(factory.isXmlDeclaration(), is(true));
	}

	@Test
	public void test_unknownOrInvalidProperty() throws Exception {
		DefaultXmlFilterFactory factory = new DefaultXmlFilterFactory();

		assertThrows(IllegalArgumentException.class, () -> factory.setProperty("unknown", "value"));
		assertThrows(IllegalArgumentException.class, () -> factory.setProperty(XmlFilterFactory.MAX_TEXT_LENGTH, true));
	}

}
