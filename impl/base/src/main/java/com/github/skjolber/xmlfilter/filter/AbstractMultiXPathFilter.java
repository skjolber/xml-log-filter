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

import java.util.ArrayList;
import java.util.List;

import com.github.skjolber.indent.Indent;
import com.github.skjolber.xmlfilter.filter.path.PathItem;
import com.github.skjolber.xmlfilter.filter.path.any.AnyPathFilter;
import com.github.skjolber.xmlfilter.filter.path.any.AnyPathFilters;

public abstract class AbstractMultiXPathFilter extends AbstractXPathFilter {

	/** absolute path expressions */
	protected final PathItem pathItem;

	/** any path expression - //element */
	protected final AnyPathFilters anyPathFilters;

	public AbstractMultiXPathFilter(boolean declaration, int maxTextNodeLength, int maxCDATANodeLength, String[] anonymizes, String[] prunes, Indent indent) {
		super(declaration, indent, maxTextNodeLength, maxCDATANodeLength, anonymizes, prunes);
		
		List<String> expressions = new ArrayList<>();
		List<FilterType> types = new ArrayList<>();
		List<AnyPathFilter> any = new ArrayList<>();

		add(this.prunes, FilterType.PRUNE, expressions, types, any);
		add(this.anonymizes, FilterType.ANON, expressions, types, any);
		
		this.pathItem = createPathItem(expressions, types);
		this.anyPathFilters = any.isEmpty() ? null : AnyPathFilters.create(any);
	}

	private static void add(String[] filters, FilterType type, List<String> expressions, List<FilterType> types, List<AnyPathFilter> any) {
		for(String filter : filters) {
			if(filter.startsWith(ANY_PREFIX)) {
				any.add(new AnyPathFilter(filter.substring(2), type));
			} else {
				expressions.add(filter);
				types.add(type);
			}
		}
	}
	
}
