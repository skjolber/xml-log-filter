package com.github.skjolber.xmlfilter.filter.path;

import java.util.ArrayList;
import java.util.List;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public class ExpressionNode {
	
	private String path;
	private int index;
	private boolean overlap;
	private FilterType filterType;
	private List<String> attributes = new ArrayList<>();
	private List<ExpressionNode> children = new ArrayList<>();
	
	public ExpressionNode find(String path) {
		for (ExpressionNode expressionNode : children) {
			if(expressionNode.path.equals(path)) {
				return expressionNode;
			}
		}
		return null;
	}

	/**
	 * Merge a node into the children of this node.
	 *
	 * @param node node to merge, it is copied and not modified
	 */

	public void append(ExpressionNode node) {
		ExpressionNode preexisting = find(node.path);
		if(preexisting == null) {
			children.add(node.copy());
		} else {
			preexisting.merge(node);
		}
	}

	/**
	 * Add everything which applies to another node to this node. If both have a filter type, the strongest type wins. 
	 *
	 * @param node node to merge, it is copied and not modified
	 */

	public void merge(ExpressionNode node) {
		addFilterType(node.filterType);
		for (String attribute : node.attributes) {
			addAttribute(attribute);
		}
		for (ExpressionNode child : node.children) {
			append(child);
		}
	}

	public ExpressionNode copy() {
		ExpressionNode copy = new ExpressionNode();
		copy.path = path;
		copy.index = index;
		copy.overlap = overlap;
		copy.filterType = filterType;
		copy.attributes.addAll(attributes);
		for (ExpressionNode child : children) {
			copy.children.add(child.copy());
		}
		return copy;
	}
	
	public String print() {
		StringBuilder builder = new StringBuilder();
		
		print(builder);
		
		return builder.toString().trim();
	}
	
	public void print(StringBuilder builder) {
		for(int i = 0; i < index; i++) {
			builder.append(" ");
		}
		if(path != null) {
			builder.append(path);
		}
		for (String attribute : attributes) {
			builder.append(" @");
			builder.append(attribute);
		}
		if(filterType != null) {
			builder.append(" (");
			builder.append(filterType.toString());
			builder.append(")");
		}
		builder.append("\n");
		
		for (ExpressionNode expressionNode : children) {
			expressionNode.print(builder);
		}
	}

	/**
	 * Count this node and all nodes below it.
	 *
	 * @return number of nodes
	 */

	public int size() {
		int size = 1;
		for (ExpressionNode child : children) {
			size += child.size();
		}
		return size;
	}

	/**
	 * Check whether an element can match both a star child and another child of this node, 
	 * i.e. the star child was not merged into its siblings.
	 *
	 * @return true if so
	 */

	public boolean isOverlap() {
		return overlap;
	}

	public void setOverlap(boolean overlap) {
		this.overlap = overlap;
	}

	public boolean hasFilterType() {
		return filterType != null;
	}

	public void add(ExpressionNode node) {
		children.add(node);
	}

	public void addFilterType(FilterType filterType) {
		this.filterType = FilterType.strongest(this.filterType, filterType);
	}

	public void addAttribute(String attribute) {
		if(!attributes.contains(attribute)) {
			attributes.add(attribute);
		}
	}

	public String getPath() {
		return path;
	}

	public void setPath(String path) {
		this.path = path;
	}

	public int getIndex() {
		return index;
	}

	public void setIndex(int index) {
		this.index = index;
	}

	public FilterType getFilterType() {
		return filterType;
	}

	public List<String> getAttributes() {
		return attributes;
	}

	public List<ExpressionNode> getChildren() {
		return children;
	}

}
