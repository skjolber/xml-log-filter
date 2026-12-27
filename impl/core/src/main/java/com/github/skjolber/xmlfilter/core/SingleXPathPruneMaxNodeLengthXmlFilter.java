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
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.skipSubtree;

import com.github.skjolber.xmlfilter.filter.CharArrayFilter;
import com.github.skjolber.xmlfilter.filter.SingleCharArrayXPathFilter;
import com.github.skjolber.xmlfilter.filter.path.PathItem;

/**
 * 
 * XML filter with support for for max text and CDATA node sizes and a single prune XPath-like expression.
 * 
 * @author Thomas Rorvik Skjolberg
 *
 */

public class SingleXPathPruneMaxNodeLengthXmlFilter extends SingleCharArrayXPathFilter {

	public SingleXPathPruneMaxNodeLengthXmlFilter(boolean declaration, String expression, int maxTextNodeLength, int maxCDATANodeLength) {
		super(declaration, null, maxTextNodeLength, maxCDATANodeLength, expression, FilterType.PRUNE);
	}

	public CharArrayFilter ranges(final char[] chars, int offset, int length) {	
		
		PathItem pathItem = this.pathItem;
		int pathLevel = pathItem.getLevel();
		
		// use length as the end index
		length += offset;
		
		CharArrayFilter filter = new CharArrayFilter();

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
					switch(chars[offset]) {
						case '/' : {  // end tag
							if(type == Type.INCREMENT) {
								type = Type.DECREMENT;
								// characters: text node, enforce max length
								if(offset - sourceStart > maxTextNodeLength) {
									int part = findMaxTextNodeLength(chars, sourceStart, offset, maxTextNodeLength);
									if(offset - 1 - sourceStart - part > 0) {
										filter.add(sourceStart + part, offset - 1, -(offset - 1 - sourceStart - part));
									}
								}
							}
							level--;
							if(pathLevel > level + 1) {
								pathItem = pathItem.constrain(level + 1);
								pathLevel = pathItem.getLevel();
							}
		
							// complete end element
							sourceStart = offset = scanBeyondStartElement(chars, offset + 2, length); // + 3
							
							continue;
						}
						case '!': {
							// complete cdata and comments so nodes
							
							if(chars[offset + 1] == '-') {
								// look for -->
								
								// complete comment
								sourceStart = offset = scanBeyondCommentEnd(chars, offset + 5, length); // + 6
								
								type = Type.DECREMENT;

								continue;
							} else if(chars[offset + 1] == '[') {
								// skip <![CDATA[
								sourceStart = offset + 5; // + 9, but count 3 against for the last ]]>
								
								offset = scanBeyondCDataEnd(chars, offset + 10, length); // + 11
								
								if(offset - 3 - sourceStart > maxCDATANodeLength) {
									int part = findMaxCDATANodeLength(chars, sourceStart, offset - 3, maxCDATANodeLength);
									if(offset - 6 - sourceStart - part > 0) {
										filter.add(sourceStart + part + 3, offset - 3, -(offset - 6 - sourceStart - part));
									}
								}

								// complete cdata
								sourceStart = offset;

								continue;
							} else {
								// assume entity declaration
								// look for >
								
								// complete entity declaration
								sourceStart = offset = scanBeyondDTDEnd(chars, offset + 1, length); // + 2

								continue;
							}
						}
						case '?' : {
							// processing instruction
	
							// complete processing instruction
							sourceStart = offset = scanProcessingInstructionEnd(chars, offset + 1, length); // + 2
							
							continue;
						} 
						default : {
							// start element

							match:
							if(pathLevel == level + 1 && !pathItem.isEnd()) {
								
								sourceStart = offset;
								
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
								
								pathItem = pathItem.matchPath(level + 1, chars, sourceStart, offset);
								pathLevel = pathItem.getLevel();
								if(pathLevel == level + 1) {
									// no match
									break match;
								}
							
								// complete local name
								sourceStart = offset;
							}
							
							offset = scanBeyondStartElement(chars, offset, length);
							
							if(chars[offset - 2] == '/') {
								// empty element
					
								if(pathLevel > level + 1) {
									pathItem = pathItem.constrain(level + 1);
									pathLevel = pathItem.getLevel();
								}
								
								// do not increment level
								type = Type.DECREMENT;
							} else if(pathItem.hasType()) {
								// complete start tag
								
								level++;
								
								filter.add(offset, offset = skipSubtree(chars, offset, length), FILTER_PRUNE);
								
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
