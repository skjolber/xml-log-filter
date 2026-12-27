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
import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.skipSubtree;

import com.github.skjolber.xmlfilter.filter.CharArrayFilter;
import com.github.skjolber.xmlfilter.filter.path.PathItem;

/**
 * 
 * XML filter with support for a single prune XPath-like expression.
 * 
 * @author Thomas Rorvik Skjolberg
 *
 */
public class SingleXPathPruneSoapHeaderXmlFilter extends AbstractSingleXPathSoapHeaderXmlFilter {

	public SingleXPathPruneSoapHeaderXmlFilter(boolean declaration, String expression, int filterMatches) {
		super(declaration, null, -1, -1, expression, FilterType.PRUNE, filterMatches);
	}

	public CharArrayFilter ranges(final char[] chars, int offset, int length) {
		/**
		 * 
		 * Note: This filter has the advantage of not keeping track of the current source start
		 * 
		 */
		PathItem pathItem = this.pathItem;
		
		length += offset;
		
		CharArrayFilter filter = new CharArrayFilter();
		// use length as the end index

		int level = 0;
	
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
							level--;
							
							pathItem = pathItem.constrain(level + 1);
		
							offset = scanBeyondStartElement(chars, offset + 2, length); // + 3
							
							// complete end element
							
							continue;
						}
						case '!': {
							// complete cdata and comments so nodes
							
							if(chars[offset + 1] == '-') {
								// look for -->
								
								// complete comment
								offset = scanBeyondCommentEnd(chars, offset + 5, length); // + 6
	
								continue;
							} else if(chars[offset + 1] == '[') {
								// skip <![CDATA[
								offset = scanBeyondCDataEnd(chars, offset + 10, length); // + 11

								continue;
							} else {
								// assume entity declaration
								// look for >
								
								// complete entity declaration
								offset = scanBeyondDTDEnd(chars, offset + 1, length); // + 2

								continue;
							}
						}
						case '?' : {
							// processing instruction
	
							// complete processing instruction
							offset = scanProcessingInstructionEnd(chars, offset + 1, length); // + 2
							
							continue;
						} 
						default : {
							match:
							if(pathItem.getLevel() == level + 1 && !pathItem.isEnd()) {
								int sourceStart = offset;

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
								if(pathItem.getLevel() == level + 1) {
									// no match
									break match;
								}
							
								// complete local name
							} else if(level == 1) {
								int sourceStart = offset;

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
							
							if(chars[offset - 2] == '/') {
								// empty element
				
								pathItem = pathItem.constrain(level + 1);
								
								// do not increment level
							} else if(pathItem.hasType()) {
								// complete start tag
								
								level++;
								
								filter.add(offset, offset = skipSubtree(chars, offset, length), FILTER_PRUNE);
								
								if(filter.getFilterCount() >= filterMatches) {
									return filter;
								}
							} else {

								level++;
							}
							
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
