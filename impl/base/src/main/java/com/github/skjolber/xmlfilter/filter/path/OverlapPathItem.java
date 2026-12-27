package com.github.skjolber.xmlfilter.filter.path;

import java.util.List;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter;
import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

/**
 * Path item for overlapping star expressions which would take too much memory if all combinations were 
 * created up front. It rather keeps all the expression nodes which match so far, and creates the next item 
 * when there is a match. So memory use is limited by the number of expressions and the depth of the document.
 */

public class OverlapPathItem extends PathItem {

	private static final class Node {
		private final boolean star;
		private final String name;
		private final char[] nameChars;
		private final FilterType filterType;
		private final String[] attributes;
		private final char[][] attributeChars;
		private final Node[] children;

		private Node(ExpressionNode node) {
			this.star = AbstractXPathFilter.STAR.equals(node.getPath());
			this.name = node.getPath();
			this.nameChars = name != null ? name.toCharArray() : null;
			this.filterType = node.getFilterType();
			
			List<String> attributes = node.getAttributes();
			this.attributes = new String[attributes.size()];
			this.attributeChars = new char[attributes.size()][];
			for(int i = 0; i < this.attributes.length; i++) {
				this.attributes[i] = AbstractXPathFilter.intern(attributes.get(i));
				this.attributeChars[i] = AbstractXPathFilter.intern(attributes.get(i).toCharArray());
			}
			
			List<ExpressionNode> children = node.getChildren();
			this.children = new Node[children.size()];
			for(int i = 0; i < this.children.length; i++) {
				this.children[i] = new Node(children.get(i));
			}
		}
	}

	/** candidates for the current level */
	private final Node[] nodes;

	public OverlapPathItem(int level, PathItem parent, ExpressionNode node) {
		this(level, parent, new Node(node).children);
	}

	private OverlapPathItem(int level, PathItem parent, Node[] nodes) {
		super(level, parent);
		this.nodes = nodes;
	}

	@Override
	public PathItem matchPath(int level, String localName) {
		if(level != this.level) {
			return this;
		}
		Node[] matches = new Node[nodes.length];
		int count = 0;
		for(Node node : nodes) {
			if(node.star || AbstractXPathFilter.matchXPath(localName, node.name)) {
				matches[count++] = node;
			}
		}
		return next(matches, count);
	}

	@Override
	public PathItem matchPath(int level, char[] source, int start, int end) {
		if(level != this.level) {
			return this;
		}
		Node[] matches = new Node[nodes.length];
		int count = 0;
		for(Node node : nodes) {
			if(node.star || AbstractXPathFilter.matchXPath(source, start, end, node.nameChars)) {
				matches[count++] = node;
			}
		}
		return next(matches, count);
	}

	private PathItem next(Node[] matches, int count) {
		if(count == 0) {
			return this;
		}
		FilterType filterType = null;
		int attributeCount = 0;
		int childCount = 0;
		for(int i = 0; i < count; i++) {
			filterType = FilterType.strongest(filterType, matches[i].filterType);
			attributeCount += matches[i].attributes.length;
			childCount += matches[i].children.length;
		}
		
		PathItem next;
		if(childCount == 0 || filterType == FilterType.PRUNE) {
			// everything below pruned elements is skipped
			next = new EndPathItem(level + 1, this, filterType);
		} else {
			Node[] children = new Node[childCount];
			int offset = 0;
			for(int i = 0; i < count; i++) {
				System.arraycopy(matches[i].children, 0, children, offset, matches[i].children.length);
				offset += matches[i].children.length;
			}
			next = new OverlapPathItem(level + 1, this, children);
			next.filterType = filterType;
		}
		
		if(attributeCount > 0) {
			next.attributes = new String[attributeCount];
			next.attributeChars = new char[attributeCount][];
			int offset = 0;
			for(int i = 0; i < count; i++) {
				int length = matches[i].attributes.length;
				System.arraycopy(matches[i].attributes, 0, next.attributes, offset, length);
				System.arraycopy(matches[i].attributeChars, 0, next.attributeChars, offset, length);
				offset += length;
			}
		}
		return next;
	}

}
