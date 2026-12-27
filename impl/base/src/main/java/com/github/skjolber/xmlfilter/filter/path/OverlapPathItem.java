package com.github.skjolber.xmlfilter.filter.path;

import java.util.ArrayList;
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
		
		/** Lookup tables take about 1 KB, and are not worth it for a few names */
		private static final int MAX_NAMES_WITHOUT_TABLE = 4;

		private final FilterType filterType;
		private final String[] attributes;
		private final char[][] attributeChars;

		private final String[] names;
		private final char[][] nameChars;
		/** see {@linkplain PathNames}, null if there are only a few names */
		private final int[][] charDispatch;

		/** nodes for the names */
		private final Node[] next;
		/** node for any name, or null */
		private final Node star;

		private Node(ExpressionNode node) {
			this.filterType = node.getFilterType();
			
			List<String> attributes = node.getAttributes();
			this.attributes = new String[attributes.size()];
			this.attributeChars = new char[attributes.size()][];
			for(int i = 0; i < this.attributes.length; i++) {
				this.attributes[i] = AbstractXPathFilter.intern(attributes.get(i));
				this.attributeChars[i] = AbstractXPathFilter.intern(attributes.get(i).toCharArray());
			}
			
			ExpressionNode starNode = node.find(AbstractXPathFilter.STAR);
			this.star = starNode != null ? new Node(starNode) : null;
			
			List<ExpressionNode> children = new ArrayList<>(node.getChildren());
			children.remove(starNode);
			
			List<String> names = new ArrayList<>(children.size());
			this.next = new Node[children.size()];
			for(int i = 0; i < next.length; i++) {
				names.add(children.get(i).getPath());
				next[i] = new Node(children.get(i));
			}
			
			if(next.length > MAX_NAMES_WITHOUT_TABLE) {
				PathNames pathNames = PathItemFactory.toPathNames(node, names);
				this.names = pathNames.names;
				this.nameChars = pathNames.nameChars;
				this.charDispatch = pathNames.charDispatch;
			} else {
				this.names = names.toArray(new String[0]);
				this.nameChars = toChars(this.names);
				this.charDispatch = null;
			}
		}

		private Node find(String localName) {
			for(int i = 0; i < next.length; i++) {
				if(AbstractXPathFilter.matchXPath(localName, names[i])) {
					return next[i];
				}
			}
			return null;
		}

		private Node find(char[] source, int start, int end) {
			if(charDispatch != null && start < end) {
				int[] candidates = charDispatch[source[start] & 0xFF];
				if(candidates != null) {
					for(int i : candidates) {
						if(AbstractXPathFilter.matchXPath(source, start, end, nameChars[i])) {
							return next[i];
						}
					}
				}
				return null;
			}
			for(int i = 0; i < next.length; i++) {
				if(AbstractXPathFilter.matchXPath(source, start, end, nameChars[i])) {
					return next[i];
				}
			}
			return null;
		}
		
		private boolean hasNext() {
			return next.length > 0 || star != null;
		}
	}

	/** nodes which match so far */
	private final Node[] nodes;
	private final int count;

	public OverlapPathItem(int level, PathItem parent, ExpressionNode node) {
		this(level, parent, new Node[] {new Node(node)}, 1);
	}

	private OverlapPathItem(int level, PathItem parent, Node[] nodes, int count) {
		super(level, parent);
		this.nodes = nodes;
		this.count = count;
	}

	@Override
	public PathItem matchPath(int level, String localName) {
		if(level != this.level) {
			return this;
		}
		Node[] matches = null;
		int matchCount = 0;
		for(int i = 0; i < count; i++) {
			Node node = nodes[i];
			Node match = node.find(localName);
			if(match != null || node.star != null) {
				if(matches == null) {
					matches = new Node[2 * (count - i)];
				}
				if(match != null) {
					matches[matchCount++] = match;
				}
				if(node.star != null) {
					matches[matchCount++] = node.star;
				}
			}
		}
		return next(matches, matchCount);
	}

	@Override
	public PathItem matchPath(int level, char[] source, int start, int end) {
		if(level != this.level) {
			return this;
		}
		Node[] matches = null;
		int matchCount = 0;
		for(int i = 0; i < count; i++) {
			Node node = nodes[i];
			Node match = node.find(source, start, end);
			if(match != null || node.star != null) {
				if(matches == null) {
					matches = new Node[2 * (count - i)];
				}
				if(match != null) {
					matches[matchCount++] = match;
				}
				if(node.star != null) {
					matches[matchCount++] = node.star;
				}
			}
		}
		return next(matches, matchCount);
	}

	private PathItem next(Node[] matches, int matchCount) {
		if(matchCount == 0) {
			return this;
		}
		FilterType filterType = null;
		int attributeCount = 0;
		boolean hasNext = false;
		for(int i = 0; i < matchCount; i++) {
			filterType = FilterType.strongest(filterType, matches[i].filterType);
			attributeCount += matches[i].attributes.length;
			hasNext |= matches[i].hasNext();
		}
		
		PathItem item;
		if(!hasNext || filterType == FilterType.PRUNE) {
			// everything below pruned elements is skipped
			item = new EndPathItem(level + 1, this, filterType);
		} else {
			item = new OverlapPathItem(level + 1, this, matches, matchCount);
			item.filterType = filterType;
		}
		
		if(attributeCount > 0) {
			item.attributes = new String[attributeCount];
			item.attributeChars = new char[attributeCount][];
			int offset = 0;
			for(int i = 0; i < matchCount; i++) {
				int length = matches[i].attributes.length;
				System.arraycopy(matches[i].attributes, 0, item.attributes, offset, length);
				System.arraycopy(matches[i].attributeChars, 0, item.attributeChars, offset, length);
				offset += length;
			}
		}
		return item;
	}

}
