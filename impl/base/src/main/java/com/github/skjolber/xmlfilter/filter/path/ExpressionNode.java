package com.github.skjolber.xmlfilter.filter.path;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public class ExpressionNode {
	
	private static final int MAX_CHILDREN_WITHOUT_MAP = 8;

	private String path;
	private int index;
	private boolean overlap;
	private FilterType filterType;
	/** names of the children, shared with other nodes; or null */
	private PathNames pathNames;
	private Set<String> attributes = new LinkedHashSet<>();
	private List<ExpressionNode> children = new ArrayList<>();
	/** children by path, or null if there are only a few */
	private Map<String, ExpressionNode> childrenByPath;
	
	public ExpressionNode find(String path) {
		if(childrenByPath != null) {
			return childrenByPath.get(path);
		}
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
			add(node.copy());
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

	/**
	 * Count the nodes which {@linkplain #merge(ExpressionNode)} would add.
	 *
	 * @param node node to merge
	 * @return number of nodes
	 */

	public int countMerge(ExpressionNode node) {
		int count = 0;
		for (ExpressionNode child : node.children) {
			ExpressionNode preexisting = find(child.path);
			if(preexisting == null) {
				count += child.size();
			} else {
				count += preexisting.countMerge(child);
			}
		}
		return count;
	}

	public ExpressionNode copy() {
		// not recursive, so that long paths do not overflow the stack
		ExpressionNode root = copyWithoutChildren();

		Deque<ExpressionNode> sources = new ArrayDeque<>();
		Deque<ExpressionNode> targets = new ArrayDeque<>();
		sources.add(this);
		targets.add(root);
		while(!sources.isEmpty()) {
			ExpressionNode source = sources.removeLast();
			ExpressionNode target = targets.removeLast();
			for (ExpressionNode child : source.children) {
				ExpressionNode childCopy = child.copyWithoutChildren();
				target.add(childCopy);

				sources.add(child);
				targets.add(childCopy);
			}
		}
		return root;
	}

	private ExpressionNode copyWithoutChildren() {
		ExpressionNode copy = new ExpressionNode();
		copy.path = path;
		copy.index = index;
		copy.overlap = overlap;
		copy.filterType = filterType;
		copy.attributes.addAll(attributes);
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
		// not recursive, so that long paths do not overflow the stack
		int size = 0;
		Deque<ExpressionNode> nodes = new ArrayDeque<>();
		nodes.add(this);
		while(!nodes.isEmpty()) {
			ExpressionNode node = nodes.removeLast();
			size++;
			nodes.addAll(node.children);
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
		if(childrenByPath != null) {
			childrenByPath.putIfAbsent(node.path, node);
		} else if(children.size() > MAX_CHILDREN_WITHOUT_MAP) {
			childrenByPath = new HashMap<>();
			for (ExpressionNode child : children) {
				childrenByPath.putIfAbsent(child.path, child);
			}
		}
	}

	public void addFilterType(FilterType filterType) {
		this.filterType = FilterType.strongest(this.filterType, filterType);
	}

	public void addAttribute(String attribute) {
		attributes.add(attribute);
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
		return new ArrayList<>(attributes);
	}

	/**
	 * Get the children, use {@linkplain #add(ExpressionNode)} to add more.
	 *
	 * @return unmodifiable list
	 */

	public List<ExpressionNode> getChildren() {
		return Collections.unmodifiableList(children);
	}

	/**
	 * Replace the children of this node with those of another node.
	 */

	void setChildren(ExpressionNode node) {
		this.children = node.children;
		this.childrenByPath = node.childrenByPath;
	}

	PathNames getPathNames() {
		return pathNames;
	}

	void setPathNames(PathNames pathNames) {
		this.pathNames = pathNames;
	}

}
