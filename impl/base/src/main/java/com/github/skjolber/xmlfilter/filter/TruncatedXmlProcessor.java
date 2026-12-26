package com.github.skjolber.xmlfilter.filter;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;

import com.github.skjolber.xmlfilter.XmlFilter;

/**
 * 
 * Filter XML which ends prematurely, for example because it was cut by a size limit.
 * <br><br>
 * The document is completed by dropping any partial markup at the end and adding the missing end tags, 
 * so that a regular filter can be applied. The added end tags are then removed from the result.
 * <br><br>
 * Intended as a fallback for when a filter is unable to process a document.
 *
 */

public final class TruncatedXmlProcessor {

	private static final String CDATA_START = "<![CDATA[";
	private static final String CDATA_END = "]]>";

	private TruncatedXmlProcessor() {
	}

	/**
	 * Filter XML which ends prematurely.
	 * 
	 * @param filter filter to apply
	 * @param xml truncated XML
	 * @return filtered XML, or null if the XML is not truncated, is malformed in some other way, 
	 *         or could not be filtered.
	 */

	public static String process(XmlFilter filter, String xml) {
		Deque<String> endTags = new ArrayDeque<>(); // innermost first

		int end = scan(xml, endTags);
		if(end == -1 || endTags.isEmpty()) {
			return null;
		}

		StringBuilder completed = new StringBuilder(end + 16 * endTags.size());
		completed.append(xml, 0, end);
		for(String endTag : endTags) {
			completed.append(endTag);
		}

		String filtered;
		try {
			filtered = filter.process(completed.toString());
		} catch(RuntimeException e) {
			return null;
		}
		if(filtered == null) {
			return null;
		}
		return removeEndTags(filtered, endTags);
	}

	/**
	 * Find the end of the last complete markup or text, and the end tags which are missing at that point. 
	 * 
	 * @param xml XML to scan
	 * @param endTags missing end tags, innermost first
	 * @return end offset, or -1 if malformed
	 */

	private static int scan(String xml, Deque<String> endTags) {
		int offset = 0;
		while(true) {
			int start = xml.indexOf('<', offset);
			if(start == -1) {
				return skipPartialEntity(xml, offset);
			}

			if(xml.startsWith(CDATA_START, start)) {
				offset = beyond(xml, CDATA_END, start + CDATA_START.length());
				if(offset == -1) {
					endTags.push(CDATA_END);
					return skipPartialCDataEnd(xml, start + CDATA_START.length());
				}
			} else if(xml.startsWith("<!--", start)) {
				offset = beyond(xml, "-->", start + 4);
			} else if(xml.startsWith("<!", start)) {
				// document type declaration, or the first part of a comment or CDATA
				offset = endTags.isEmpty() ? beyondDTD(xml, start + 2) : -1;
			} else if(xml.startsWith("<?", start)) {
				offset = beyond(xml, "?>", start + 2);
			} else if(xml.startsWith("</", start)) {
				offset = beyond(xml, ">", start + 2);
				if(offset != -1) {
					String endTag = "</" + xml.substring(start + 2, offset - 1).trim() + ">";
					if(!endTag.equals(endTags.poll())) {
						return -1;
					}
				}
			} else {
				offset = beyondStartTag(xml, start + 1);
				if(offset != -1 && xml.charAt(offset - 2) != '/') {
					int nameEnd = start + 1;
					while(!AbstractXmlFilter.isEndOfLocalName(xml.charAt(nameEnd))) {
						nameEnd++;
					}
					if(nameEnd == start + 1) {
						return -1;
					}
					endTags.push("</" + xml.substring(start + 1, nameEnd) + ">");
				}
			}

			if(offset == -1) {
				// drop partial markup
				return start;
			}
		}
	}

	private static int beyond(String xml, String value, int offset) {
		int index = xml.indexOf(value, offset);
		return index == -1 ? -1 : index + value.length();
	}

	private static int beyondDTD(String xml, int offset) {
		try {
			return CharArrayFilter.scanBeyondDTDEnd(xml.toCharArray(), offset, xml.length());
		} catch(IndexOutOfBoundsException e) {
			return -1;
		}
	}

	private static int beyondStartTag(String xml, int offset) {
		char quote = 0;
		for(int i = offset; i < xml.length(); i++) {
			char c = xml.charAt(i);
			if(quote != 0) {
				if(c == quote) {
					quote = 0;
				}
			} else if(c == '"' || c == '\'') {
				quote = c;
			} else if(c == '>') {
				return i + 1;
			}
		}
		return -1;
	}

	private static int skipPartialEntity(String xml, int textStart) {
		int entity = xml.lastIndexOf('&');
		if(entity >= textStart && xml.indexOf(';', entity) == -1) {
			return entity;
		}
		return xml.length();
	}

	private static int skipPartialCDataEnd(String xml, int contentStart) {
		int end = xml.length();
		while(end > contentStart && end > xml.length() - 2 && xml.charAt(end - 1) == ']') {
			end--;
		}
		return end;
	}

	private static String removeEndTags(String filtered, Deque<String> endTags) {
		int length = filtered.length();

		Iterator<String> outermostFirst = endTags.descendingIterator();
		while(outermostFirst.hasNext()) {
			String endTag = outermostFirst.next();

			// skip indentation
			int end = length;
			while(end > 0 && CharArrayFilter.isIndentationWhitespace(filtered.charAt(end - 1))) {
				end--;
			}
			if(!filtered.startsWith(endTag, end - endTag.length())) {
				// within a removed subtree
				break;
			}
			length = end - endTag.length();
		}
		return filtered.substring(0, length);
	}

}
