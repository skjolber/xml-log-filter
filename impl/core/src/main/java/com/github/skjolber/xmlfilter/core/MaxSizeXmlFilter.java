package com.github.skjolber.xmlfilter.core;

import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondDTDEnd;

import java.util.Arrays;

import com.github.skjolber.xmlfilter.filter.AbstractXmlFilter;

/**
 * 
 * Limit the size of an XML document, by cutting it and closing all open elements. The result is well-formed, 
 * so this filter can be used in front of other filters.
 * <br><br>
 * Partial markup and entities at the end are dropped. Documents which already are incomplete, for example 
 * because only the first part was captured, are completed in the same way. Other documents within the max size 
 * are not modified.
 * <br><br>
 * The max size applies to the retained part of the document. The added end tags come in addition.
 * 
 */

public class MaxSizeXmlFilter extends AbstractXmlFilter {

	private static final char[] CDATA_START = "<![CDATA[".toCharArray();
	private static final char[] CDATA_END = "]]>".toCharArray();
	private static final char[] COMMENT_START = "<!--".toCharArray();
	private static final char[] COMMENT_END = "-->".toCharArray();
	private static final char[] PROCESSING_INSTRUCTION_END = "?>".toCharArray();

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

			// find the end of the markup, or -1 if incomplete
			char type = markup + 1 < limit ? chars[markup + 1] : 0;
			if(type == '!') {
				if(startsWith(chars, markup, limit, CDATA_START)) {
					offset = scanBeyond(chars, markup + CDATA_START.length, limit, CDATA_END);
					if(offset == -1 && level > 0) {
						end = findCDATAEnd(chars, markup + CDATA_START.length, limit);
						cdata = true;
						break;
					}
				} else if(startsWith(chars, markup, limit, COMMENT_START)) {
					offset = scanBeyond(chars, markup + COMMENT_START.length, limit, COMMENT_END);
				} else if(level == 0) {
					offset = scanBeyondDTD(chars, markup + 2, limit);
				} else {
					offset = -1; // first part of comment or CDATA
				}
			} else if(type == '?') {
				offset = scanBeyond(chars, markup + 2, limit, PROCESSING_INSTRUCTION_END);
			} else {
				offset = scanBeyondTag(chars, markup + 1, limit);
				if(offset != -1) {
					if(type == '/') {
						level--;
						if(level < 0) {
							return false;
						}
					} else {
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
			}

			if(offset == -1) {
				end = markup;
				break;
			}
		}

		if(!root) {
			return false;
		}

		buffer.append(chars, start, end - start);
		if(cdata) {
			buffer.append(CDATA_END);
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

	private static boolean startsWith(char[] chars, int offset, int limit, char[] value) {
		if(limit - offset < value.length) {
			return false;
		}
		for(int i = 0; i < value.length; i++) {
			if(chars[offset + i] != value[i]) {
				return false;
			}
		}
		return true;
	}

	private static int scanBeyond(char[] chars, int offset, int limit, char[] value) {
		while(offset <= limit - value.length) {
			if(chars[offset] == value[0] && startsWith(chars, offset, limit, value)) {
				return offset + value.length;
			}
			offset++;
		}
		return -1;
	}

	private static int scanBeyondTag(char[] chars, int offset, int limit) {
		while(offset < limit) {
			char c = chars[offset++];
			if(c == '>') {
				return offset;
			} 
			if(c == '"' || c == '\'') {
				// skip attribute value
				while(offset < limit && chars[offset] != c) {
					offset++;
				}
				offset++;
			}
		}
		return -1;
	}

	private static int scanBeyondDTD(char[] chars, int offset, int limit) {
		try {
			int end = scanBeyondDTDEnd(chars, offset, limit);
			return end <= limit ? end : -1;
		} catch(ArrayIndexOutOfBoundsException e) {
			return -1;
		}
	}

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
