package com.github.skjolber.xmlfilter.filter.path.any;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public class AnyPathFilter {
	
	public final String pathString;
	public final char[] pathChars;
	
	public final FilterType filterType;
	
	public AnyPathFilter(String pathString, FilterType filterType) {
		this.pathString = pathString;
		this.pathChars = pathString.toCharArray();
		this.filterType = filterType;
	}

	public FilterType getFilterType() {
		return filterType;
	}
	
	@Override
	public String toString() {
		return pathString + "[" + filterType + "]";
	}
}
