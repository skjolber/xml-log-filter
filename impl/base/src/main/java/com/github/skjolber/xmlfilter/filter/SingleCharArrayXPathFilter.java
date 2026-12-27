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

package com.github.skjolber.xmlfilter.filter;

import static com.github.skjolber.xmlfilter.filter.CharArrayFilter.isIndentationWhitespace;

import com.github.skjolber.indent.Indent;
import com.github.skjolber.xmlfilter.filter.path.PathItem;

public abstract class SingleCharArrayXPathFilter extends AbstractSingleXPathXmlFilter {

	public SingleCharArrayXPathFilter(boolean declaration, Indent indentation, int maxTextNodeLength, int maxCDATANodeLength, String expression, FilterType type) {
		super(declaration, indentation, maxTextNodeLength, maxCDATANodeLength, expression, type);
	}
	
	protected static int matchAttribute(final char[] chars, int offset, int length, final PathItem pathItem, CharArrayFilter filter) {
		while(offset < length && chars[offset] != '>') {
			// some attributes use ', others " as delimiters
			
			if(isIndentationWhitespace(chars[offset])) {
				
				// skip across whitespace (accept some whitespace)
				do {
					offset++;
				} while(isIndentationWhitespace(chars[offset]));
				
				if(chars[offset] != '/' && chars[offset] != '>') {
					// start of attribute?
					int sourceStart = offset;
					do {
						offset++;

						if(chars[offset] == ':') {
							// ignore namespaces
							offset++;
							sourceStart = offset;
						}

					} while(chars[offset] != '='); // && !isIndentationWhitespace(chars[offset]));
					
					if(pathItem.matchAttribute(chars, sourceStart, findEndOfAttributeName(chars, sourceStart, offset))) {
						filter.add(scanToStartOfAttributeValue(chars, offset), offset = scanToEndOfAttributeValue(chars, offset, length), FILTER_ANON);
					} else {
						offset = scanToEndOfAttributeValue(chars, offset, length);
					}

				}
			} else {
				offset++;
			}
		}
		return offset;
	}
}
