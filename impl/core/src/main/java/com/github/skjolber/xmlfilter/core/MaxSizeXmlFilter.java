package com.github.skjolber.xmlfilter.core;

import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.FILTER_MAX_SIZE_MESSAGE_COMMENT;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondCDataEnd;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondCommentEnd;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondDTDEnd;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondStartElement;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanProcessingInstructionEnd;

import java.util.Arrays;

import com.github.skjolber.xmlfilter.filter.AbstractXmlFilter;

/**
 * 
 * Limit the size of an XML document, by cutting it and closing all open elements. The result is well-formed, 
 * so this filter can be used in front of other filters.
 * <br><br>
 * A comment is added where the document was cut. Partial markup and entities at the end are dropped. Documents which already are incomplete, for example 
 * because only the first part was captured, are completed in the same way. Other documents within the max size 
 * are not modified.
 * <br><br>
 * The max size applies to the retained part of the document. The added comment and end tags come in addition.
 * 
 */

public class MaxSizeXmlFilter extends AbstractXmlFilter {

	private static final int CDATA_START_LENGTH = "<![CDATA[".length();
	private static final String CDATA_END = "]]>";

	private final int maxSize;

	/**
	 * Construct filter.
	 * 
	 * @param maxSize max number of characters to keep, or -1 for no limit
	 */

	public MaxSizeXmlFilter(int maxSize) {
		super(true, null);

		if(maxSize < -1) {
			throw new IllegalArgumentException("Expected max size of -1 or more");
		}
		this.maxSize = maxSize == -1 ? Integer.MAX_VALUE : maxSize;
	}

	public int getMaxSize() {
		return maxSize == Integer.MAX_VALUE ? -1 : maxSize;
	}

	@Override
	public boolean process(final char[] chars, int offset, int length, final StringBuilder buffer) {
		final int start = offset;
		final int limit = offset + Math.min(length, maxSize);

		int[] names = new int[32]; // start of the names of the open elements
		int level = 0;

		boolean root = false;
		boolean cdata = false;

		int end; // end of the retained part
		while(true) {
			int markup = offset;
			while(markup < limit && chars[markup] != '<') {
				markup++;
			}
			if(markup == limit) {
				end = level > 0 ? findTextEnd(chars, offset, limit) : limit;
				break;
			}

			char type = markup + 1 < limit ? chars[markup + 1] : 0;

			offset = scanBeyondMarkup(chars, markup, limit, type, level);
			if(offset == -1) {
				if(level > 0 && type == '!' && markup + CDATA_START_LENGTH <= limit && chars[markup + 2] == '[') {
					// keep first part of CDATA
					end = findCDATAEnd(chars, markup + CDATA_START_LENGTH, limit);
					cdata = true;
				} else {
					end = markup;
				}
				break;
			}

			if(type == '/') {
				level--;
				if(level < 0) {
					return false;
				}
			} else if(type != '!' && type != '?') {
				if(isEndOfLocalName(type)) {
					return false;
				}
				root = true;
				if(chars[offset - 2] != '/') {
					if(level == names.length) {
						names = Arrays.copyOf(names, 2 * level);
					}
					names[level] = markup + 1;
					level++;
				}
			}
		}

		if(!root) {
			return false;
		}

		buffer.append(chars, start, end - start);
		if(cdata) {
			buffer.append(CDATA_END);
		}
		if(level > 0 || end < start + length) {
			buffer.append(FILTER_MAX_SIZE_MESSAGE_COMMENT);
		}
		while(level > 0) {
			level--;

			int nameEnd = names[level];
			while(!isEndOfLocalName(chars[nameEnd])) {
				nameEnd++;
			}
			buffer.append("</").append(chars, names[level], nameEnd - names[level]).append('>');
		}
		return true;
	}

	/**
	 * Find the end of a tag, comment, CDATA, processing instruction or document type declaration.
	 * 
	 * @return offset one character past the end, or -1 if incomplete
	 */

	private static int scanBeyondMarkup(char[] chars, int offset, int limit, char type, int level) {
		try {
			switch(type) {
				case '/' : 
					return scanBeyondStartElement(chars, offset + 2, limit);
				case '?' : 
					return scanProcessingInstructionEnd(chars, offset + 3, limit);
				case '!' : 
					// skip the start and the first part of the end, so that they cannot overlap
					if(offset + 2 < limit && chars[offset + 2] == '-') {
						return scanBeyondCommentEnd(chars, offset + 6, limit);
					} else if(offset + 2 < limit && chars[offset + 2] == '[') {
						return scanBeyondCDataEnd(chars, offset + CDATA_START_LENGTH + 2, limit);
					}
					return level == 0 ? scanBeyondDTDEnd(chars, offset + 2, limit) : -1;
				default : 
					return scanBeyondStartTag(chars, offset + 1, limit);
			}
		} catch(ArrayIndexOutOfBoundsException e) {
			// reached the limit
			return -1;
		}
	}

	private static int scanBeyondStartTag(char[] chars, int offset, int limit) {
		// unlike scanBeyondStartElement, skip attribute values; a tag cut within a value which contains > is not complete
		while(offset < limit) {
			char c = chars[offset++];
			if(c == '>') {
				return offset;
			} 
			if(c == '"' || c == '\'') {
				while(offset < limit && chars[offset] != c) {
					offset++;
				}
				offset++;
			}
		}
		return -1;
	}

	// AbstractXmlFilter.findMaxTextNodeLength and findMaxCDATANodeLength might exceed the limit, so do not use them here

	private static int findTextEnd(char[] chars, int start, int end) {
		// drop partial entity
		for(int i = end - 1; i >= start && chars[i] != ';'; i--) {
			if(chars[i] == '&') {
				return i;
			}
		}
		return findCodePointEnd(chars, start, end);
	}

	private static int findCDATAEnd(char[] chars, int start, int limit) {
		// drop partial end
		int end = limit;
		while(end > start && limit - end < 2 && chars[end - 1] == ']') {
			end--;
		}
		return findCodePointEnd(chars, start, end);
	}

	private static int findCodePointEnd(char[] chars, int start, int end) {
		return end > start && Character.isHighSurrogate(chars[end - 1]) ? end - 1 : end;
	}

}
