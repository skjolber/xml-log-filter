package com.github.skjolber.xmlfilter.filter.path;

import java.util.List;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter;

public class StarMultiPathItem extends PathItem {
	
	private final String[] names;
	private final char[][] nameChars;

	private final PathItem[] next;
	private PathItem any;

	/** {@code charDispatch[c]} lists the indices {@code i} where {@code nameChars[i][0] & 0xFF == c}. */
	private final int[][] charDispatch;

	public StarMultiPathItem(List<String> names, int level, PathItem parent) {
		this(new PathNames(names), level, parent);
	}
	
	public StarMultiPathItem(String[] names, int level, PathItem parent) {
		this(new PathNames(names), level, parent);
	}

	public StarMultiPathItem(PathNames names, int level, PathItem parent) {
		super(level, parent);
		
		this.names = names.names;
		this.nameChars = names.nameChars;
		this.next = new PathItem[names.size()];
		this.charDispatch = names.charDispatch;
	}

	public void setNext(PathItem next, int i) {
		this.next[i] = next;
	}

	public void setAny(PathItem any) {
		this.any = any;
	}
	
	@Override
	public PathItem matchPath(int level, char[] source, int start, int end) {
		if(level != this.level) {
			return this;
		}
		if(start >= end) {
			return any;
		}
		// dispatch by first char, then check only the sub-bucket
		int[] candidates = charDispatch[source[start] & 0xFF];
		if(candidates != null) {
			for(int i : candidates) {
				if(AbstractXPathFilter.matchXPath(source, start, end, nameChars[i])) {
					return next[i];
				}
			}
		}
		return any;
	}

	@Override
	public PathItem matchPath(int level, String localName) {
		if(level != this.level) {
			return this;
		}
		for(int i = 0; i < names.length; i++) {
			if(AbstractXPathFilter.matchXPath(localName, names[i])) {
				return next[i];
			}
		}
		return any;
	}

}
