package com.github.skjolber.xmlfilter.filter.path;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter;

public class SinglePathItem extends PathItem {

	private final String name;
	private final char[] nameChars;

	private PathItem next;

	public SinglePathItem(int level, String name, PathItem parent) {
		super(level, parent);
		this.name = name;
		this.nameChars = name.toCharArray();
	}
	
	public void setNext(PathItem next) {
		this.next = next;
	}

	@Override
	public PathItem matchPath(int level, String localName) {
		if(level == this.level && AbstractXPathFilter.matchXPath(localName, name)) {
			return next;
		}
		return this;
	}

	@Override
	public PathItem matchPath(int level, char[] source, int start, int end) {
		if(level == this.level && AbstractXPathFilter.matchXPath(source, start, end, nameChars)) {
			return next;
		}
		return this;
	}

}
