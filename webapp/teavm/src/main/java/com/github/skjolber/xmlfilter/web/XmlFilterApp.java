package com.github.skjolber.xmlfilter.web;

import java.util.ArrayList;
import java.util.List;

import org.teavm.jso.JSExport;

import com.github.skjolber.indent.IndentBuilder;
import com.github.skjolber.xmlfilter.XmlFilter;
import com.github.skjolber.xmlfilter.core.XmlFilterBuilder;

/**
 * Browser entry point, compiled to JavaScript by TeaVM. The exported methods become global JavaScript functions.
 */

public class XmlFilterApp {

	private static final String ERROR = "Error: ";

	public static void main(String[] args) {
		// methods are exported using @JSExport
	}

	/**
	 * Filter an XML document.
	 *
	 * @param input XML document
	 * @param anonymize newline- or comma-separated anonymize expressions
	 * @param prune newline- or comma-separated prune expressions
	 * @param maxTextNodeLength max text node length, -1 for no limit
	 * @param maxCDATANodeLength max CDATA node length, -1 for no limit
	 * @param xmlDeclaration true if the XML declaration is to be kept
	 * @param indent "tab", the number of spaces per level, or empty for no indentation
	 * @return filtered XML, or a message starting with "Error: "
	 */

	@JSExport
	public static String applyFilter(
			String input,
			String anonymize,
			String prune,
			int maxTextNodeLength,
			int maxCDATANodeLength,
			boolean xmlDeclaration,
			String indent) {
		try {
			String result = buildFilter(anonymize, prune, maxTextNodeLength, maxCDATANodeLength, xmlDeclaration, indent).process(input);
			if(result == null) {
				return ERROR + "The document could not be filtered. Is it well-formed XML?";
			}
			return result;
		} catch(IllegalArgumentException e) {
			return ERROR + e.getMessage();
		} catch(Exception e) {
			// filters without indentation do not catch all exceptions
			return ERROR + "The document could not be filtered. Is it well-formed XML?";
		}
	}

	/**
	 * Get the simple class name of the filter for a configuration.
	 *
	 * @param anonymize newline- or comma-separated anonymize expressions
	 * @param prune newline- or comma-separated prune expressions
	 * @param maxTextNodeLength max text node length, -1 for no limit
	 * @param maxCDATANodeLength max CDATA node length, -1 for no limit
	 * @param xmlDeclaration true if the XML declaration is to be kept
	 * @param indent "tab", the number of spaces per level, or empty for no indentation
	 * @return class name, or empty if the configuration is invalid
	 */

	@JSExport
	public static String getFilterClass(
			String anonymize,
			String prune,
			int maxTextNodeLength,
			int maxCDATANodeLength,
			boolean xmlDeclaration,
			String indent) {
		try {
			return buildFilter(anonymize, prune, maxTextNodeLength, maxCDATANodeLength, xmlDeclaration, indent).getClass().getSimpleName();
		} catch(Exception e) {
			return "";
		}
	}

	private static XmlFilter buildFilter(String anonymize, String prune, int maxTextNodeLength, int maxCDATANodeLength, boolean xmlDeclaration, String indent) {
		if(maxTextNodeLength < -1 || maxCDATANodeLength < -1) {
			throw new IllegalArgumentException("Max node lengths cannot be negative.");
		}

		XmlFilterBuilder builder = XmlFilterBuilder.newXmlFilter()
				.maxTextNodeLength(maxTextNodeLength)
				.maxCDataNodeLength(maxCDATANodeLength);

		String[] anonymizeExpressions = split(anonymize);
		if(anonymizeExpressions.length > 0) {
			builder.anonymize(anonymizeExpressions);
		}
		String[] pruneExpressions = split(prune);
		if(pruneExpressions.length > 0) {
			builder.prune(pruneExpressions);
		}
		if(xmlDeclaration) {
			builder.keepXMLDeclaration();
		}
		if("tab".equals(indent)) {
			builder.withIdent(new IndentBuilder().withTab().withUnixLinebreak().build());
		} else if(!indent.isEmpty()) {
			builder.withIdent(new IndentBuilder().withSpace(Integer.parseInt(indent)).withUnixLinebreak().build());
		}
		return builder.build();
	}

	/** Split into trimmed, non-blank expressions. */
	private static String[] split(String value) {
		List<String> result = new ArrayList<>();
		for(String part : value.split("[,\n\r]")) {
			String expression = part.trim();
			if(!expression.isEmpty()) {
				result.add(expression);
			}
		}
		return result.toArray(new String[0]);
	}
}
