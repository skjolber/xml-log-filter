package com.github.skjolber.xmlfilter.filter.path;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public final class EndPathItem extends PathItem {

	public EndPathItem(int level, PathItem parent, FilterType filterType) {
		super(level, parent);
		this.filterType = filterType;
	}

	@Override
	public PathItem matchPath(int level, char[] source, int start, int end) {
		return this;
	}

	@Override
	public PathItem matchPath(int level, String localName) {
		return this;
	}

}
