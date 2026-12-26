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

import com.github.skjolber.indent.Indent;

/**
 * 
 * XML indentation filter with support for multiple anonymize and prune XPath-like expressions.
 * 
 * Equivalent to {@linkplain MultiXPathMaxNodeLengthXmlIndentationFilter} without max lengths.
 * 
 * @author Thomas Rorvik Skjolberg
 *
 */

@SuppressWarnings("java:S110") // inheritance depth: preferred over duplicating the parent implementation
public class MultiXPathXmlIndentationFilter extends MultiXPathMaxNodeLengthXmlIndentationFilter {

	public MultiXPathXmlIndentationFilter(boolean declaration, String[] anonymizes, String[] prunes, Indent indent) {
		super(declaration, -1, -1, anonymizes, prunes, indent);
	}

}
