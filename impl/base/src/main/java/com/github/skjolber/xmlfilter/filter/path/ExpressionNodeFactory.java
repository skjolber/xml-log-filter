package com.github.skjolber.xmlfilter.filter.path;

import java.util.ArrayList;
import java.util.List;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter;
import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public class ExpressionNodeFactory {

	/** Default limit for the number of nodes added by merging star nodes into their siblings */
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
		// The number of nodes can double for each level with a star, so there is a limit. Beyond
		// the limit, nodes are left as is, and the overlap is resolved when filtering.
		
		int copies = 0;
		List<ExpressionNode> nodes = new ArrayList<>();
		nodes.add(root);
		while(!nodes.isEmpty()) {
			List<ExpressionNode> nextNodes = new ArrayList<>();
			for(ExpressionNode current : nodes) {
				List<ExpressionNode> currentChildren = current.getChildren();
				
				ExpressionNode starNode = current.find(AbstractXPathFilter.STAR);
				if(starNode != null && currentChildren.size() > 1) {
					long count = (long)starNode.size() * (currentChildren.size() - 1);
					if(copies + count > maxStarCopies) {
						current.setOverlap(true);
						continue;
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
		return root;
	}

	public ExpressionNode toExpressionNode(List<String> pathsList, List<FilterType> typesList) {
		return toExpressionNode(pathsList.toArray(new String[pathsList.size()]), typesList.toArray(new FilterType[typesList.size()]));
	}
}
