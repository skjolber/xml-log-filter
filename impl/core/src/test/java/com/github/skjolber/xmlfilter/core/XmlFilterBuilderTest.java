package com.github.skjolber.xmlfilter.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

import com.github.skjolber.indent.IndentBuilder;
import com.github.skjolber.xmlfilter.XmlFilter;

public class XmlFilterBuilderTest {

	@Test
	public void testBuilderNone() throws Exception {
		XmlFilter newXmlFilter = XmlFilterBuilder.newXmlFilter().build();
		
		assertEquals(MaxNodeLengthXmlFilter.class, newXmlFilter.getClass());
	}
	
	@Test
	public void testBuilderAll() throws Exception {
		XmlFilter newXmlFilter = XmlFilterBuilder.newXmlFilter()
				.anonymize(new String[]{"/abcd/a"})
				.keepXMLDeclaration()
				.maxCDataNodeLength(1024)
				.maxNodeLength(1024)
				.maxTextNodeLength(1024)
				.prune(new String[]{"/abcd/a"})
				.build();
		
		assertNotNull(newXmlFilter);
	}

	@Test
	public void testBuilderIndentHasLinebreaks() throws Exception {
		String xml = "<a><b>1</b></a>";
		String twoSpaces = "<a>\n  <b>1</b>\n</a>";

		assertEquals(twoSpaces, XmlFilterBuilder.newXmlFilter().withIdent().build().process(xml).trim());
		assertEquals(twoSpaces, XmlFilterBuilder.newXmlFilter().withSpaceIndent(2).build().process(xml).trim());
		assertEquals(twoSpaces, XmlFilterBuilder.newXmlFilter().with(' ', 2).build().process(xml).trim());
		assertEquals("<a>\n\t<b>1</b>\n</a>", XmlFilterBuilder.newXmlFilter().withTabIndent().build().process(xml).trim());
	}

	@Test
	public void testBuilderIndentWithoutLinebreaks() throws Exception {
		XmlFilter filter = XmlFilterBuilder.newXmlFilter().withIdent(new IndentBuilder().withSpace(2).withoutLinebreak().build()).build();

		assertEquals("<a>  <b>1</b></a>", filter.process("<a><b>1</b></a>"));
	}

}
