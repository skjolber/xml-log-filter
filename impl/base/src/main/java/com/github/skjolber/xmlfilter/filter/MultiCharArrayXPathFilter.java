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

public abstract class MultiCharArrayXPathFilter extends AbstractMultiXPathFilter {

	public MultiCharArrayXPathFilter(boolean declaration, int maxTextNodeLength, int maxCDATANodeLength, String[] anonymizes, String[] prunes, Indent indent) {
		super(declaration, maxTextNodeLength, maxCDATANodeLength, anonymizes, prunes, indent);
	}

	protected int filterAttributes(final char[] chars, int offset, int length, final StringBuilder buffer, int sourceStart, final PathItem pathItem) {
		int attributeSourceStart = sourceStart;
		while(offset < length && chars[offset] != '>') {

			// some attributes use ', others " as delimiters

			if(isIndentationWhitespace(chars[offset])) {

				// skip across whitespace (accept some whitespace)
				do {
					offset++;
				} while(isIndentationWhitespace(chars[offset]));

				if(chars[offset] == '/') {
					offset++;
					
					continue;
				} else if(chars[offset] == '>') {
					break;
				}
				// start of attribute?
				int attributeNameStart = offset;
				do {
					offset++;

					if(chars[offset] == ':') {
						// ignore namespaces
						offset++;
						attributeNameStart = offset;
					}

				} while(chars[offset] != '='); // && !isIndentationWhitespace(chars[offset]));

				buffer.append(chars, attributeSourceStart, offset - attributeSourceStart);
				attributeSourceStart = offset;

				offset = scanToEndOfAttributeValue(chars, offset, length);

				// check attribute name, length
				int attributeNameEnd = findEndOfAttributeName(chars, attributeNameStart, attributeSourceStart);
				if(pathItem.matchAttribute(chars, attributeNameStart, attributeNameEnd)) {
					buffer.append(chars, attributeSourceStart, scanToStartOfAttributeValue(chars, attributeSourceStart) - attributeSourceStart); // =" or ='
					buffer.append(CharArrayFilter.FILTER_ANONYMIZE_MESSAGE_CHARS);
					attributeSourceStart = offset;
				}

				// flush remainer
				if(attributeSourceStart < offset) {
					buffer.append(chars, attributeSourceStart, offset - attributeSourceStart);
					attributeSourceStart = offset;
				}
			}	
			offset++;
		}
		offset++;
		
		// complete start tag
		if(attributeSourceStart < offset) {
			buffer.append(chars, attributeSourceStart, offset - attributeSourceStart);
		}

		return offset;
	}

	protected int matchAttributeFilter(final char[] chars, int offset, int length, final PathItem pathItem, CharArrayFilter filter) {
		while(offset < length && chars[offset] != '>') {

			// some attributes use ', others " as delimiters

			if(isIndentationWhitespace(chars[offset])) {

				// skip across whitespace (accept some whitespace)
				do {
					offset++;
				} while(isIndentationWhitespace(chars[offset]));

				if(chars[offset] == '/') {
					offset++;
					
					continue;
				} else if(chars[offset] == '>') {
					break;
				}
				// start of attribute?
				int attributeNameStart = offset;
				do {
					offset++;

					if(chars[offset] == ':') {
						// ignore namespaces
						offset++;
						attributeNameStart = offset;
					}

				} while(chars[offset] != '='); // && !isIndentationWhitespace(chars[offset]));

				if(pathItem.matchAttribute(chars, attributeNameStart, findEndOfAttributeName(chars, attributeNameStart, offset))) {
					filter.add(scanToStartOfAttributeValue(chars, offset), offset = scanToEndOfAttributeValue(chars, offset, length), FILTER_ANON);
				} else {
					offset = scanToEndOfAttributeValue(chars, offset, length);
				}
			}	
			offset++;
		}
		offset++;
		
		// complete start tag
		return offset;
	}
	
	
}
