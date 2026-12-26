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
		final int documentStart = offset;
		final int documentEnd = offset + length;

		// use length as the end index
		length = offset + Math.min(length, maxSize);

		int sourceStart = offset;

		int level = 0;
		int[] names = new int[32]; // start of the names of the open elements

		boolean root = false;
		boolean cdata = false;

		try {
			while(offset < length) {

				if(chars[offset] == '<') {
					switch(chars[offset + 1]) {
						case '/' : {  // end tag
							offset = scanBeyondStartElement(chars, offset + 2, length);

							level--;
							if(level < 0) {
								return false;
							}

							// complete end element
							sourceStart = offset;

							continue;
						}
						case '!': {
							// complete cdata and comments so nodes

							if(chars[offset + 2] == '-') {
								// look for -->
								offset = scanBeyondCommentEnd(chars, offset + 6, length);
							} else if(chars[offset + 2] == '[') {
								// look for ]]>
								offset = scanBeyondCDataEnd(chars, offset + 11, length);
							} else {
								// assume entity declaration
								// look for >
								offset = scanBeyondDTDEnd(chars, offset + 2, length);
							}
							sourceStart = offset;

							continue;
						}
						case '?' : {
							// processing instruction
							offset = scanProcessingInstructionEnd(chars, offset + 3, length);

							// complete processing instruction
							sourceStart = offset;

							continue;
						} 
						default : {
							// start element
							int nameStart = offset + 1;

							// scan to end of start element
							offset = scanBeyondStartTag(chars, nameStart, length);

							if(isEndOfLocalName(chars[nameStart])) {
								return false;
							}
							root = true;

							// see if empty start element
							if(chars[offset - 2] != '/') {
								if(level == names.length) {
									names = Arrays.copyOf(names, 2 * level);
								}
								names[level] = nameStart;

								level++;
							}

							// complete start tag
							sourceStart = offset;

							continue;
						}
					}
				}

				offset++;
			}

			if(level > 0) {
				// cut within text
				offset = findTextEnd(chars, sourceStart, length);
			}
		} catch(ArrayIndexOutOfBoundsException e) {
			// cut within markup, offset is still at the start of it
			if(level > 0 && offset + CDATA_START_LENGTH <= length && chars[offset + 1] == '!' && chars[offset + 2] == '[') {
				// keep first part of CDATA
				offset = findCDATAEnd(chars, offset + CDATA_START_LENGTH, length);
				cdata = true;
			}
		}

		if(!root) {
			return false;
		}

		buffer.append(chars, documentStart, offset - documentStart);
		if(cdata) {
			buffer.append(CDATA_END);
		}
		if(level > 0 || offset < documentEnd) {
			buffer.append(FILTER_MAX_SIZE_MESSAGE_COMMENT);
		}

		// close open elements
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
		throw new ArrayIndexOutOfBoundsException("Unable to find end");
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
