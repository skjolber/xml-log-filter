package com.github.skjolber.xmlfilter.filter.path;

public class StarPathItem extends PathItem {

	private PathItem next;

	public StarPathItem(int level, PathItem parent) {
		super(level, parent);
	}
	
	public void setNext(PathItem next) {
		this.next = next;
	}

	@Override
	public PathItem matchPath(int level, String localName) {
		if(level != this.level) {
			return this;
		}
		return next;
	}

	@Override
	public PathItem matchPath(int level, char[] source, int start, int end) {
		if(level != this.level) {
			return this;
		}
		return next;
	}

}
