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

package com.skjolberg.xmlfilter.soap;

import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.matchRegion;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondCDataEnd;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondCommentEnd;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondDTDEnd;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanBeyondStartElement;
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.scanProcessingInstructionEnd;

import com.github.skjolber.xmlfilter.filter.CharArrayFilter;
import com.github.skjolber.xmlfilter.filter.path.PathItem;

/**
 * 
 * XML filter with support for a single anonymize XPath-like expression.
 * 
 * @author Thomas Rorvik Skjolberg
 *
 */

public class SingleXPathAnonymizeSoapHeaderXmlFilter extends AbstractSingleXPathSoapHeaderXmlFilter {

	public SingleXPathAnonymizeSoapHeaderXmlFilter(boolean declaration, String expression, int filterMatches) {
		super(declaration, null, -1, -1, expression, FilterType.ANON, filterMatches);
	}

	public CharArrayFilter ranges(final char[] chars, int offset, int length) {		

		PathItem pathItem = this.pathItem;
		
		CharArrayFilter filter = new CharArrayFilter();
		
		// use length as the end index
		length += offset;

		int sourceStart = offset;

		int level = 0;

		int elementCount = 0; // number of elements filtered
		int filterCount = 0; // number of ranges at the last counted element
	
		Type type = Type.NEITHER;
		
		try {
			while(offset < length) {
				do {
					if(chars[offset++] == '<') {
						break;
					}
				} while(offset < length);
				if(offset < length) {
					if(pathItem.hasType() && (type != Type.INCREMENT || chars[offset] != '/')) {
						// text followed by something else than the end tag, or preceded by child nodes
						filter.addAnonymizeText(chars, sourceStart, offset - 1);
						sourceStart = offset - 1;
					}
					switch(chars[offset]) {
						case '/' : {  // end tag
							if(type == Type.INCREMENT) {
								type = Type.DECREMENT;
								// characters: text node
								if(pathItem.hasType() || (pathItem.hasAttributes() && pathItem.getLevel() == level + 1)) {
									if(sourceStart < offset - 1) {
										filter.add(sourceStart, offset - 1, FILTER_ANON);
									}
								}
							}
							// count each matching element once, regardless of the number of ranges filtered
							if(pathItem.isEnd() && pathItem.getLevel() == level + 1 && filter.getFilterCount() > filterCount) {
								filterCount = filter.getFilterCount();
								elementCount++;
								if(elementCount >= filterMatches) {
									return filter;
								}
							}
							level--;
							
							pathItem = pathItem.constrain(level + 1);
		
							offset = scanBeyondStartElement(chars, offset + 2, length); // + 3
							
							// complete end element
							sourceStart = offset;
							
							continue;
						}
						case '!': {
							// complete cdata and comments so nodes
							
							if(chars[offset + 1] == '-') {
								// look for -->
								
								offset = scanBeyondCommentEnd(chars, offset + 5, length); // + 6
								
								// complete comment
								sourceStart = offset;
	
								type = Type.DECREMENT;

								continue;
							} else if(chars[offset + 1] == '[') {
								// skip <![CDATA[
								sourceStart = offset + 5; // + 9, but count 3 against for the last ]]>
								
								offset = scanBeyondCDataEnd(chars, offset + 10, length); // + 11
								
								if(pathItem.hasType() || (pathItem.hasAttributes() && pathItem.getLevel() == level + 1)) {
									if(offset - sourceStart > 0) {
										filter.add(sourceStart + 3, offset - 3, FILTER_ANON);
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
							
							if(pathItem.getLevel() == level + 1 && !pathItem.isEnd()) {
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
								
								if(level == 1) {
									// check for Body
									if(matchRegion(chars, sourceStart, offset, BODY)) {
										return filter;
									}
								}

								pathItem = pathItem.matchPath(level + 1, chars, sourceStart, offset);
								
								// if element matches, match attribute
								if(pathItem.hasAttributes()) {
									// find start of first attribute
									offset = matchAttribute(chars, offset, length, pathItem, filter);
								}
							} else if(level == 1 && !pathItem.hasType()) {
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
								if(matchRegion(chars, sourceStart, offset, BODY)) {
									return filter;
								}				
							}

							
							offset = scanBeyondStartElement(chars, offset, length);
							// complete start tag
							
							if(chars[offset - 2] == '/') {
								// empty element
								if(pathItem.isEnd() && pathItem.getLevel() == level + 2 && filter.getFilterCount() > filterCount) {
									// attribute match
									filterCount = filter.getFilterCount();
									elementCount++;
									if(elementCount >= filterMatches) {
										return filter;
									}
								}
								pathItem = pathItem.constrain(level + 1);
								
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
