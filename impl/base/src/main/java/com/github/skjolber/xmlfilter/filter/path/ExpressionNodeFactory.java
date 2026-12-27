package com.github.skjolber.xmlfilter.filter.path;

import java.util.ArrayList;
import java.util.List;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter;
import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public class ExpressionNodeFactory {

	/** 
	 * Default limit for the number of nodes added by merging star nodes into their siblings. Larger trees are 
	 * faster as long as they are in the CPU caches, but much slower when they are not. 
	 */
	public static final int MAX_STAR_COPIES = 1024;

	private final int maxStarCopies;

	public ExpressionNodeFactory() {
		this(MAX_STAR_COPIES);
	}

	public ExpressionNodeFactory(int maxStarCopies) {
		this.maxStarCopies = maxStarCopies;
	}

	// /one/two/three/five
	// /one/two/*/three1
	// /one/two/@four

	public ExpressionNode toExpressionNode(String[] expressions, FilterType[] types) {
		ExpressionNode root = new ExpressionNode();
		
		// note: a filtered element does not cover expressions below it; 
		// attributes and child elements within anonymized elements can be filtered too 
		for(int i = 0; i < expressions.length; i++) {
			String[] paths = expressions[i].substring(1).split("/");
			
			ExpressionNode current = root;
			for(int k = 0; k < paths.length; k++) {
				if(paths[k].charAt(0) == '@') {
					// always last
					current.addAttribute(paths[k].substring(1));
				} else {
					ExpressionNode next = current.find(paths[k]);
					if(next == null) {
						next = new ExpressionNode();
						next.setIndex(k);
						next.setPath(paths[k]);
	
						current.add(next);
					}
					current = next;
					
					if(k + 1 == paths.length) {
						// if the same path is both pruned and anonymized, prune takes precedence
						current.addFilterType(types[i]);
					}
				}
			}
		}
		
		// /one/two/three/five
		// /one/two/*/three1
		//
		// is logically the same as
		//
		// /one/two/three/five
		// /one/two/three/three1
		// /one/two/*/three1
		//
		// so add star children, filter type and attributes to non-star siblings.
		//
		// The number of nodes can double for each level with a star, so there is a limit. If all the nodes 
		// below an overlap do not fit, none of them are merged, and the overlap is resolved when filtering. 
		// A partially merged tree would be slower, as it both takes more memory and must resolve overlaps.
		
		int copies = 0;
		List<ExpressionNode> nodes = new ArrayList<>();
		nodes.add(root);
		while(!nodes.isEmpty()) {
			List<ExpressionNode> nextNodes = new ArrayList<>();
			for(ExpressionNode current : nodes) {
				List<ExpressionNode> currentChildren = current.getChildren();
				if(currentChildren.size() == 1 || current.find(AbstractXPathFilter.STAR) == null) {
					nextNodes.addAll(currentChildren);
					continue;
				}
				
				ExpressionNode merged = current.copy();
				int count = mergeStars(merged, maxStarCopies - copies);
				if(count == -1) {
					current.setOverlap(true);
				} else {
					copies += count;
					currentChildren.clear();
					currentChildren.addAll(merged.getChildren());
				}
			}
			nodes = nextNodes;
		}
		return root;
	}

	/**
	 * Merge star nodes into their siblings, for all levels below a node.
	 *
	 * @param node top node
	 * @param maxCopies maximum number of nodes to add
	 * @return (upper bound of) the number of nodes added, or -1 if above the limit, in which case the node is partially merged
	 */

	private static int mergeStars(ExpressionNode node, int maxCopies) {
		int copies = 0;
		List<ExpressionNode> nodes = new ArrayList<>();
		nodes.add(node);
		while(!nodes.isEmpty()) {
			List<ExpressionNode> nextNodes = new ArrayList<>();
			for(ExpressionNode current : nodes) {
				List<ExpressionNode> currentChildren = current.getChildren();
				
				ExpressionNode starNode = current.find(AbstractXPathFilter.STAR);
				if(starNode != null) {
					long count = (long)starNode.size() * (currentChildren.size() - 1);
					if(copies + count > maxCopies) {
						return -1;
					}
					copies += count;
					
					for(ExpressionNode targetNode : currentChildren) {
						if(starNode != targetNode) {
							targetNode.merge(starNode);
						}
					}
				}
				nextNodes.addAll(currentChildren);
			}
			nodes = nextNodes;
		}
		return copies;
	}

	public ExpressionNode toExpressionNode(List<String> pathsList, List<FilterType> typesList) {
		return toExpressionNode(pathsList.toArray(new String[pathsList.size()]), typesList.toArray(new FilterType[typesList.size()]));
	}
}
