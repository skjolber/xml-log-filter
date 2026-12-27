package com.github.skjolber.xmlfilter.filter.path;

import java.util.List;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter;
import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

/**
 * Current position within a tree of path expressions. An item matches element names at a single level.
 * If there is a match, the next item is returned, which then is at the level of the child elements. 
 * <br>
 * The filter type and attributes of an item apply to the element which was matched to get there. 
 */

public abstract class PathItem {

	// from one and upwards
	protected final int level;
	protected final PathItem parent;
	
	protected FilterType filterType;
	protected String[] attributes;
	protected char[][] attributeChars;
	
	public PathItem(int level, PathItem parent) {
		this.level = level;
		this.parent = parent;
	}
	
	public abstract PathItem matchPath(int level, String localName);
	public abstract PathItem matchPath(int level, final char[] source, int start, int end);
	
	public void setFilterType(FilterType filterType) {
		this.filterType = filterType;
	}
	
	public void setAttributes(List<String> attributes) {
		if(attributes.isEmpty()) {
			this.attributes = null;
			this.attributeChars = null;
			return;
		}
		this.attributes = new String[attributes.size()];
		this.attributeChars = new char[attributes.size()][];
		for(int i = 0; i < this.attributes.length; i++) {
			this.attributes[i] = AbstractXPathFilter.intern(attributes.get(i));
			this.attributeChars[i] = AbstractXPathFilter.intern(attributes.get(i).toCharArray());
		}
	}
	
	public FilterType getType() {
		return filterType;
	}

	public boolean hasType() {
		return filterType != null;
	}
	
	/**
	 * Check whether this is the end of the path, i.e. there are no expressions for child elements. 
	 * 
	 * @return true if so
	 */
	
	public boolean isEnd() {
		return this instanceof EndPathItem;
	}

	public boolean hasAttributes() {
		return attributeChars != null;
	}

	public boolean matchAttribute(final char[] source, int start, int end) {
		final char[][] attributeChars = this.attributeChars;
		if(AbstractXPathFilter.matchXPath(source, start, end, attributeChars[0])) {
			return true;
		}
		for(int i = 1; i < attributeChars.length; i++) {
			if(AbstractXPathFilter.matchXPath(source, start, end, attributeChars[i])) {
				return true;
			}
		}
		return false;
	}

	public boolean matchAttribute(String localName) {
		for(String attribute : attributes) {
			if(AbstractXPathFilter.matchXPath(localName, attribute)) {
				return true;
			}
		}
		return false;
	}

	public PathItem constrain(int level) {
		PathItem item = this;
		while(item.level > level) {
			item = item.parent;
		}
		return item;
	}

	public int getLevel() {
		return level;
	}

	protected static char[][] toChars(String[] names) {
		char[][] chars = new char[names.length][];
		for(int i = 0; i < names.length; i++) {
			chars[i] = names[i].toCharArray();
		}
		return chars;
	}

	protected static int[][] buildCharDispatch(char[][] names) {
		int[] count = new int[256];
		for(char[] name : names) {
			count[name[0] & 0xFF]++;
		}
		int[][] dispatch = new int[256][];
		for(int b = 0; b < 256; b++) {
			if(count[b] > 0) {
				dispatch[b] = new int[count[b]];
			}
		}
		int[] pos = new int[256];
		for(int i = 0; i < names.length; i++) {
			int b = names[i][0] & 0xFF;
			dispatch[b][pos[b]++] = i;
		}
		return dispatch;
	}

}
