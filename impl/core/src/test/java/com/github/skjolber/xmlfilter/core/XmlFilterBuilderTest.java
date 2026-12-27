package com.github.skjolber.xmlfilter.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.xml.sax.InputSource;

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

	@Test
	public void testBuilderIndentWithXmlDeclaration() throws Exception {
		assertParsed(XmlFilterBuilder.newXmlFilter().withIdent());
		assertParsed(XmlFilterBuilder.newXmlFilter().withSpaceIndent(2));
		assertParsed(XmlFilterBuilder.newXmlFilter().withTabIndent());
		assertParsed(XmlFilterBuilder.newXmlFilter().with(' ', 2));
		assertParsed(XmlFilterBuilder.newXmlFilter().withIdent(new IndentBuilder().withSpace(2).withUnixLinebreak().build()));
	}

	/** Parse the output of all the filters with indentation as is, i.e. with nothing in front of the XML declaration */
	private static void assertParsed(XmlFilterBuilder builder) throws Exception {
		builder.keepXMLDeclaration();
		assertParsed(XmlIndentationFilter.class, builder);
		assertParsed(SingleXPathXmlIndentationFilter.class, builder.anonymize("/a/b"));
		assertParsed(MultiXPathXmlIndentationFilter.class, builder.anonymize("/a/b", "/a/c"));
		
		builder.maxNodeLength(100);
		assertParsed(MultiXPathMaxNodeLengthXmlIndentationFilter.class, builder);
		assertParsed(SingleXPathMaxNodeLengthXmlIndentationFilter.class, builder.anonymize("/a/b"));
		assertParsed(MaxNodeLengthXmlIndentationFilter.class, builder.anonymize());
	}

	private static void assertParsed(Class<?> type, XmlFilterBuilder builder) throws Exception {
		XmlFilter filter = builder.build();
		assertEquals(type, filter.getClass());
		
		// other processing instructions are still on a line of their own
		String output = filter.process("<?xml version=\"1.0\"?><?p i?><a><b>1</b></a>");
		assertTrue(output.startsWith("<?xml version=\"1.0\"?>\n<?p i?>\n<a>\n"), output);
		
		DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new InputSource(new StringReader(output)));
	}

}
