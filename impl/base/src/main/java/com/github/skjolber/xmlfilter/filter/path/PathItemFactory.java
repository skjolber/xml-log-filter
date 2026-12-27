package com.github.skjolber.xmlfilter.filter.path;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter;
import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public class PathItemFactory {

	public PathItem create(ExpressionNode root) {
		// index 1 ... n so that easier to use in filters
		sharePathNames(root);
		return create(null, root, 1);
	}

	/**
	 * Merged star nodes give many nodes with the same names below, so share the lookup tables.
	 */

	private static void sharePathNames(ExpressionNode root) {
		Map<List<String>, PathNames> pathNames = new HashMap<>();
		
		Deque<ExpressionNode> nodes = new ArrayDeque<>();
		Deque<ExpressionNode> overlapNodes = new ArrayDeque<>(); // overlaps, and all nodes below them
		nodes.add(root);
		while(!nodes.isEmpty() || !overlapNodes.isEmpty()) {
			boolean overlap = nodes.isEmpty();
			ExpressionNode node = overlap ? overlapNodes.removeLast() : nodes.removeLast();
			if(node.isOverlap()) {
				overlap = true;
			}
			(overlap ? overlapNodes : nodes).addAll(node.getChildren());
			
			if(node.getChildren().size() > 1) {
				List<String> names = new ArrayList<>();
				for(ExpressionNode child : node.getChildren()) {
					if(!child.getPath().equals(AbstractXPathFilter.STAR)) {
						names.add(child.getPath());
					}
				}
				// there are no lookup tables for a few names below an overlap
				if(!overlap || names.size() > OverlappingStarPathItem.MAX_NAMES_WITHOUT_TABLE) {
					node.setPathNames(pathNames.computeIfAbsent(names, PathNames::new));
				}
			}
		}
	}

	/**
	 * Get the names below a node.
	 *
	 * @param node node
	 * @param names names of the children, except star
	 * @return shared names if possible, otherwise new
	 */

	static PathNames toPathNames(ExpressionNode node, List<String> names) {
		PathNames pathNames = node.getPathNames();
		if(pathNames != null && pathNames.isNames(names)) {
			return pathNames;
		}
		return new PathNames(names);
	}
	
	protected PathItem create(PathItem parent, ExpressionNode node, int level) {
		PathItem pathItem = createItem(parent, node, level);
		pathItem.setFilterType(node.getFilterType());
		pathItem.setAttributes(node.getAttributes());
		return pathItem;
	}

	private PathItem createItem(PathItem parent, ExpressionNode node, int level) {
		List<ExpressionNode> children = new ArrayList<>(node.getChildren());
		if(children.isEmpty() || node.getFilterType() == FilterType.PRUNE) {
			// everything below pruned elements is skipped
			return new EndPathItem(level, parent, node.getFilterType());
		}
		if(node.isOverlap()) {
			return new OverlappingStarPathItem(level, parent, node);
		}
		
		ExpressionNode star = node.find(AbstractXPathFilter.STAR);
		if(children.size() == 1) {
			ExpressionNode child = children.get(0);
			
			if(star != null) {
				StarPathItem starPathItem = new StarPathItem(level, parent);
				starPathItem.setNext(create(starPathItem, child, level + 1));
				return starPathItem;
			}
			SinglePathItem singlePathItem = new SinglePathItem(level, child.getPath(), parent);
			singlePathItem.setNext(create(singlePathItem, child, level + 1));
			return singlePathItem;
		}
		
		children.remove(star);
		
		List<String> names = new ArrayList<>();
		for(ExpressionNode child : children) {
			names.add(child.getPath());
		}
		PathNames pathNames = toPathNames(node, names);

		if(star != null) {
			StarMultiPathItem starMultiPathItem = new StarMultiPathItem(pathNames, level, parent);
			for(int k = 0; k < children.size(); k++) {
				starMultiPathItem.setNext(create(starMultiPathItem, children.get(k), level + 1), k);
			}
			starMultiPathItem.setAny(create(starMultiPathItem, star, level + 1));
			return starMultiPathItem;
		}
		
		MultiPathItem multiPathItem = new MultiPathItem(pathNames, level, parent);
		for(int k = 0; k < children.size(); k++) {
			multiPathItem.setNext(create(multiPathItem, children.get(k), level + 1), k);
		}
		return multiPathItem;
	}
	
}
