/***************************************************************************
 * Copyright 2016 Thomas Rorvik Skjolberg
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * 
 */

package com.github.skjolber.xmlfilter.core;

import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondCDataEnd;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondCommentEnd;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondDTDEnd;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondStartElement;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanProcessingInstructionEnd;

import com.github.skjolber.xmlfilter.filter.CharArrayFilter;
import com.github.skjolber.xmlfilter.filter.SingleCharArrayXPathFilter;

/**
 * 
 * XML filter with support for max text and CDATA node sizes and a single anonymize XPath-like expression.
 * 
 * @author Thomas Rorvik Skjolberg
 *
 */

public class SingleXPathAnonymizeMaxNodeLengthXmlFilter extends SingleCharArrayXPathFilter {
	
	public SingleXPathAnonymizeMaxNodeLengthXmlFilter(boolean declaration, String expression, int maxTextNodeLength, int maxCDATANodeLength) {
		super(declaration, null, maxTextNodeLength, maxCDATANodeLength, expression, FilterType.ANON);
	}

	public CharArrayFilter ranges(final char[] chars, int offset, int length) {		

		int matches = 0;
		
		final char[][] elementPaths = this.paths;
		final char[] attribute = this.attribute;
		
		CharArrayFilter filter = new CharArrayFilter();
		
		// use length as the end index
		length += offset;

		int sourceStart = offset;

		int level = 0;
	
		Type type = Type.NEITHER;
		
		try {
			while(offset < length) {
				do {
					if(chars[offset++] == '<') {
						break;
					}
				} while(offset < length);
				if(offset < length) {
					if(attribute == null && matches >= elementPaths.length && (type != Type.INCREMENT || chars[offset] != '/')) {
						// text followed by something else than the end tag, or preceded by child nodes
						filter.addAnonymizeText(chars, sourceStart, offset - 1);
						sourceStart = offset - 1;
					}
					switch(chars[offset]) {
						case '/' : {  // end tag
							if(type == Type.INCREMENT) {
								type = Type.DECREMENT;
								// characters: text node
								if(matches >= elementPaths.length && (attribute == null || level == elementPaths.length)) {
									if(sourceStart < offset - 1) {
										filter.add(sourceStart, offset - 1, FILTER_ANON);
									}
								} else {
									if(offset - sourceStart > maxTextNodeLength) {
										int part = findMaxTextNodeLength(chars, sourceStart, offset, maxTextNodeLength);
										if(offset - 1 - sourceStart - part > 0) {
											filter.add(sourceStart + part, offset - 1, -(offset - 1 - sourceStart - part));
										}
									}
								}
							}
							level--;

							if(matches >= level) {
								matches = level;
							}
		
							offset = scanBeyondStartElement(chars, offset + 2, length); // + 3
							
							// complete end element
							sourceStart = offset;
							
							continue;
						}
						case '!': {
							// complete cdata and comments so nodes
							
							if(chars[offset + 1] == '-') {
								// look for -->
								
								if(type == Type.INCREMENT) {
									addMaxTextNodeLength(chars, sourceStart, offset - 1, maxTextNodeLength, filter);
								}
								offset = scanBeyondCommentEnd(chars, offset + 5, length); // + 6
								
								// complete comment
								sourceStart = offset;
	
								type = Type.DECREMENT;

								continue;
							} else if(chars[offset + 1] == '[') {
								// skip <![CDATA[
								sourceStart = offset + 5; // + 9, but count 3 against for the last ]]>
								
								offset = scanBeyondCDataEnd(chars, offset + 10, length); // + 11
								
								if((matches >= elementPaths.length && (attribute == null || level == elementPaths.length))) {
									if(offset - sourceStart > 0) {
										filter.add(sourceStart + 3, offset - 3, FILTER_ANON);
									}
								} else if(offset - 3 - sourceStart > maxCDATANodeLength) {
									int part = findMaxCDATANodeLength(chars, sourceStart, offset - 3, maxCDATANodeLength);
									if(offset - 6 - sourceStart - part > 0) {
										filter.add(sourceStart + 3 + part, offset - 3, -(offset - 6 - sourceStart - part));
									}
								}
								

								// complete cdata
								sourceStart = offset;

								continue;
							} else {
								// assume entity declaration
								// look for >
								
								offset = scanBeyondDTDEnd(chars, offset + 1, length); // + 2
								type = Type.DECREMENT;
								
								// complete entity declaration
								sourceStart = offset;

								continue;
							}
						}
						case '?' : {
							// processing instruction
	
							offset = scanProcessingInstructionEnd(chars, offset + 1, length); // + 2
							
							// complete processing instruction
							sourceStart = offset;
								
							type = Type.DECREMENT;
							
							continue;
						} 
						default : {
							// start element
							
							if(matches == level && level < elementPaths.length) {
								// first match element, then attribute
								// match element
								
								sourceStart = offset; // start of element name
								
								// scan to end of local name
								offset += 1; // skip < and first character
								while(offset < length) {
									if(chars[offset] == ':') {
										// ignore namespace
										sourceStart = offset + 1;
									} else if(isEndOfLocalName(chars[offset])) {
										break;
									}
									offset++;
								}
								
								if(matchXPath(chars, sourceStart, offset, elementPaths[matches])) {
									matches++;
									// if element matches, match attribute
									if(attribute != null && matches == elementPaths.length) {
										offset = matchAttribute(chars, offset, length, attribute, filter);
									}
								}
							}
							
							offset = scanBeyondStartElement(chars, offset, length);
							// complete start tag
							
							if(chars[offset - 2] == '/') {
								// empty element
								if(matches >= level) {
									matches = level;
								}
								
								// do not increment level
								type = Type.DECREMENT;
							} else {
								type = Type.INCREMENT;

								level++;
							}
							
							sourceStart = offset;
	
							continue;
						}
					}	
				}
			}

			if(level != 0) {
				return null;
			}

			return filter;			

		} catch(Exception e) {
			return null;
		}
	}

}
